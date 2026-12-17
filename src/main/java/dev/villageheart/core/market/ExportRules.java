package dev.villageheart.core.market;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.Function;

/**
 * The player's export rules, one per item, and the prep-day surplus (caravans #91, step 4). An item without a rule of its own: tools,
 * weapons and armour are never sold; food keeps the village's food days (shared by all food); everything else keeps the item reserve (the
 * old M22 reserves on the claim, 3 days and 64 by default). Only plain stacks with a value move, and never what builds and cooks have
 * claimed. When the surplus is bigger than the chest, the most valuable goods per slot go first. Immutable.
 */
public record ExportRules(Map<String, ExportRule> byItem) {
	public static final ExportRules EMPTY = new ExportRules(Map.of());

	public ExportRules {
		byItem = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(byItem));
	}

	/** {@code rule} null resets the item to its default. */
	public ExportRules with(String id, ExportRule rule) {
		Map<String, ExportRule> next = new LinkedHashMap<>(byItem);
		if (rule == null) next.remove(id);
		else next.put(id, rule);
		return new ExportRules(next);
	}

	/** The rule that applies to an item: its own, else the default for its kind. */
	public ExportRule ruleFor(String id, boolean gear, boolean food, Reserves defaults) {
		ExportRule own = byItem.get(id);
		if (own != null) return own;
		if (gear) return ExportRule.NEVER;
		if (food) return ExportRule.foodDays(defaults.foodDays());
		return ExportRule.keep(defaults.itemReserve());
	}

	public static <K> List<ChestLoad<K>> surplus(List<StockGood<K>> stock, ExportRules rules, Reserves defaults, long demand,
			Function<String, OptionalDouble> value, int freeSlots) {
		// the shared food reserve: nutrition of all food that follows the food-days default
		long pool = 0;
		for (StockGood<K> s : stock) {
			if (s.nutritionEach() <= 0) continue;
			if (rules.ruleFor(s.id(), s.gear(), true, defaults).kind() != ExportRule.Kind.FOOD_DAYS) continue;
			pool = sat(pool + sat(s.free() * (long) s.nutritionEach()));
		}
		long spare = Math.max(0, pool - (demand <= 0 ? 0 : sat((long) defaults.foodDays() * demand)));

		record Candidate<K>(StockGood<K> good, ExportRule rule, double value) {}
		List<Candidate<K>> candidates = new ArrayList<>();
		for (StockGood<K> s : stock) {
			if (!s.plain()) continue;
			OptionalDouble v = value.apply(s.id());
			if (v.isEmpty() || !(v.getAsDouble() > 0)) continue;
			ExportRule rule = rules.ruleFor(s.id(), s.gear(), s.nutritionEach() > 0, defaults);
			if (rule.kind() == ExportRule.Kind.NEVER) continue;
			candidates.add(new Candidate<>(s, rule, v.getAsDouble()));
		}
		candidates.sort(Comparator.<Candidate<K>>comparingDouble(c -> -c.value() * c.good().maxStack()).thenComparing(c -> c.good().id()));
		List<ChestLoad<K>> out = new ArrayList<>();
		int slots = Math.max(0, freeSlots);
		for (Candidate<K> c : candidates) {
			if (slots <= 0) break;
			StockGood<K> s = c.good();
			long n;
			if (c.rule().kind() == ExportRule.Kind.FOOD_DAYS) {
				n = Math.min(s.free(), spare / s.nutritionEach());
			} else {
				n = Math.max(0, s.free() - c.rule().keep());
			}
			n = Math.min(n, (long) slots * s.maxStack());
			if (n <= 0) continue;
			if (c.rule().kind() == ExportRule.Kind.FOOD_DAYS) spare -= n * s.nutritionEach();
			ChestLoad<K> load = new ChestLoad<>(s.key(), s.id(), n, s.maxStack());
			slots -= load.slots();
			out.add(load);
		}
		return out;
	}

	public static <K> int slotsUsed(List<ChestLoad<K>> loads) {
		int n = 0;
		for (ChestLoad<K> l : loads) n += l.slots();
		return n;
	}

	private static long sat(long v) { return v < 0 ? Long.MAX_VALUE : v; }
}
