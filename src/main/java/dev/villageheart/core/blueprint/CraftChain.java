package dev.villageheart.core.blueprint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * What a builder has to craft and smelt to get a block it is short of (docs/plans/blueprint-book-only.md, step 1). Pure: the recipes come
 * from the glue layer (the game's vanilla crafting and smelting recipes, as {@link Recipe}s), the stock is a map of item id to amount.
 *
 * <p>{@link #resolve} walks the recipes backwards from the wanted item: stock first, then the recipes that make it, their ingredients in
 * turn. The result is the cheapest chain (fewest craft and smelt steps, then fewest items used), in an order where every step's inputs are
 * made by the steps before it. A chain never runs through an item it is already making (iron ingots to an iron block to ingots), is at most
 * {@link #MAX_DEPTH} recipes deep and never uses more of an item than the stock holds.
 */
public final class CraftChain {
	private CraftChain() {}

	public static final int MAX_DEPTH = 6;
	/** Recipe expansions one resolve may try: a bound so a huge recipe table cannot stall the server thread. */
	public static final int MAX_EXPANSIONS = 6000;

	public enum Kind { CRAFT, SMELT }

	/** {@code count} of any one of {@code options} (item ids; for a tag such as planks, every member). */
	public record Ingredient(List<String> options, int count) {
		public Ingredient {
			if (options.isEmpty()) throw new IllegalArgumentException("an ingredient needs an option");
			if (count < 1) throw new IllegalArgumentException("count must be >= 1: " + count);
			options = List.copyOf(options);
		}

		public static Ingredient of(String id, int count) { return new Ingredient(List.of(id), count); }
	}

	/** One run of a recipe makes {@code outputCount} of {@code output} out of the ingredients. A SMELT run makes one item. */
	public record Recipe(String id, Kind kind, List<Ingredient> ingredients, String output, int outputCount) {
		public Recipe {
			if (outputCount < 1) throw new IllegalArgumentException("outputCount must be >= 1: " + outputCount);
			ingredients = List.copyOf(ingredients);
		}
	}

	/** Recipes by the item they make. */
	public static final class Book {
		private final Map<String, List<Recipe>> byOutput = new HashMap<>();

		public Book(Collection<Recipe> recipes) {
			List<Recipe> sorted = new ArrayList<>(recipes);
			sorted.sort(Comparator.comparing(Recipe::id));
			for (Recipe r : sorted) byOutput.computeIfAbsent(r.output(), k -> new ArrayList<>()).add(r);
		}

		public List<Recipe> producing(String item) { return byOutput.getOrDefault(item, List.of()); }

		public int size() {
			int n = 0;
			for (List<Recipe> l : byOutput.values()) n += l.size();
			return n;
		}
	}

	/**
	 * The builder's strip steps (Kees, #79): for every item {@code ns:stripped_X} (a stripped log, wood, stem, hyphae or bamboo block) whose
	 * unstripped {@code ns:X} is an item too, one {@code X} makes one stripped {@code X}. A craft at the crafting table (its work units, no
	 * axe needed).
	 *
	 * @param items every item id there is
	 */
	public static List<Recipe> strips(Collection<String> items) {
		Set<String> all = new HashSet<>(items);
		List<Recipe> out = new ArrayList<>();
		for (String id : new java.util.TreeSet<>(items)) {
			int colon = id.indexOf(':');
			String ns = id.substring(0, colon + 1), path = id.substring(colon + 1);
			if (!path.startsWith(STRIPPED)) continue;
			String from = ns + path.substring(STRIPPED.length());
			if (!all.contains(from)) continue;
			out.add(new Recipe("strip/" + from, Kind.CRAFT, List.of(Ingredient.of(from, 1)), id, 1));
		}
		return out;
	}

	private static final String STRIPPED = "stripped_";

	/** {@code runs} runs of one recipe. */
	public record Step(Recipe recipe, int runs) {}

	/**
	 * @param steps    in order: each step's inputs are in the stock or made by an earlier step
	 * @param consumed item id to the amount taken from the stock (what the chain uses up)
	 * @param produced the item that was wanted, and how many the chain leaves in total (stock it used plus what it made)
	 */
	public record Result(List<Step> steps, Map<String, Integer> consumed, String item, int made) {
		public Result {
			steps = List.copyOf(steps);
			consumed = java.util.Collections.unmodifiableMap(new TreeMap<>(consumed));
		}

		/** Smelt runs in the chain: each is one item through the furnace. */
		public int smelts() {
			int n = 0;
			for (Step s : steps) if (s.recipe().kind() == Kind.SMELT) n += s.runs();
			return n;
		}

		public boolean needsFurnace() { return smelts() > 0; }

		public boolean needsCraftingTable() {
			for (Step s : steps) if (s.recipe().kind() == Kind.CRAFT) return true;
			return false;
		}

		public int consumedTotal() {
			int n = 0;
			for (int v : consumed.values()) n += v;
			return n;
		}
	}

	/**
	 * The cheapest chain that makes {@code need} of any of {@code targets} (the items that can serve the shortfall, e.g. every planks) out of
	 * {@code stock}. The stock of the targets themselves is not touched: the caller has handed those out already. Empty when there is none.
	 *
	 * @param stock item id to the amount that may be used up
	 */
	public static Optional<Result> resolve(Collection<String> targets, int need, Map<String, Integer> stock, Book book) {
		if (need < 1) return Optional.empty();
		Search s = new Search(book);
		Plan start = new Plan(new TreeMap<>(stock), new TreeMap<>(), List.of(), new TreeMap<>());
		Plan best = null;
		String bestTarget = null;
		for (String t : new java.util.TreeSet<>(targets)) {
			Plan p = s.obtain(start, t, need, new HashSet<>(), 0);
			if (p != null && (best == null || p.cheaperThan(best))) {
				best = p;
				bestTarget = t;
			}
		}
		if (best == null) return Optional.empty();
		return Optional.of(new Result(best.steps, best.consumed, bestTarget, need));
	}

	/** One search state. Immutable: every change copies, so a failed branch leaves nothing behind. */
	private record Plan(TreeMap<String, Integer> stock, TreeMap<String, Integer> spare, List<Step> steps, TreeMap<String, Integer> consumed) {
		/** What can be taken now: the real stock plus what earlier steps made beyond their own need. */
		int avail(String item) { return stock.getOrDefault(item, 0) + spare.getOrDefault(item, 0); }

		/** Takes {@code n} of {@code item}: earlier steps' surplus first (it costs nothing from Storage), then the stock (counted as consumed). */
		Plan take(String item, int n) {
			if (n <= 0) return this;
			int fromSpare = Math.min(spare.getOrDefault(item, 0), n);
			int fromStock = n - fromSpare;
			TreeMap<String, Integer> sp = new TreeMap<>(spare);
			if (fromSpare > 0) sp.merge(item, -fromSpare, Integer::sum);
			TreeMap<String, Integer> s = stock, c = consumed;
			if (fromStock > 0) {
				s = new TreeMap<>(stock);
				s.merge(item, -fromStock, Integer::sum);
				c = new TreeMap<>(consumed);
				c.merge(item, fromStock, Integer::sum);
			}
			return new Plan(s, sp, steps, c);
		}

		Plan add(Step step, String output, int surplus) {
			List<Step> st = new ArrayList<>(steps);
			st.add(step);
			TreeMap<String, Integer> sp = new TreeMap<>(spare);
			if (surplus > 0) sp.merge(output, surplus, Integer::sum);
			return new Plan(stock, sp, st, consumed);
		}

		int used() {
			int n = 0;
			for (int v : consumed.values()) n += v;
			return n;
		}

		boolean cheaperThan(Plan o) {
			if (steps.size() != o.steps.size()) return steps.size() < o.steps.size();
			return used() < o.used();
		}
	}

	private static final class Search {
		private final Book book;
		private int budget = MAX_EXPANSIONS;

		Search(Book book) { this.book = book; }

		/** {@code p} with {@code n} of {@code item} taken from the stock or made; null when that cannot be done. */
		Plan obtain(Plan p, String item, int n, Set<String> path, int depth) {
			if (n <= 0) return p;
			Plan q = p.take(item, Math.min(p.avail(item), n));
			int rest = n - Math.min(p.avail(item), n);
			if (rest == 0) return q;
			if (depth >= MAX_DEPTH || path.contains(item)) return null;
			path.add(item);
			Plan best = null;
			for (Recipe r : book.producing(item)) {
				if (--budget < 0) break;
				int runs = (rest + r.outputCount() - 1) / r.outputCount();
				Plan cur = q;
				for (Ingredient ing : r.ingredients()) {
					cur = obtainAny(cur, ing.options(), ing.count() * runs, path, depth + 1);
					if (cur == null) break;
				}
				if (cur == null) continue;
				cur = cur.add(new Step(r, runs), item, runs * r.outputCount() - rest);
				if (best == null || cur.cheaperThan(best)) best = cur;
			}
			path.remove(item);
			return best;
		}

		/** {@code n} of any of {@code options}: stock first (the biggest stock first), then the cheapest way to make the rest. */
		Plan obtainAny(Plan p, List<String> options, int n, Set<String> path, int depth) {
			List<String> byStock = new ArrayList<>(options);
			Plan q = p;
			byStock.sort(Comparator.comparingInt((String o) -> -p.avail(o)).thenComparing(Comparator.naturalOrder()));
			int rest = n;
			for (String o : byStock) {
				int t = Math.min(q.avail(o), rest);
				if (t <= 0) continue;
				q = q.take(o, t);
				rest -= t;
				if (rest == 0) return q;
			}
			Plan best = null;
			List<String> sorted = new ArrayList<>(options);
			sorted.sort(Comparator.naturalOrder());
			for (String o : sorted) {
				if (budget < 0) break;
				Plan r = obtain(q, o, rest, path, depth);
				if (r != null && (best == null || r.cheaperThan(best))) best = r;
			}
			return best;
		}
	}
}
