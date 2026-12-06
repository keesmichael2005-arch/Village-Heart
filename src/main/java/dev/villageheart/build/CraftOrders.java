package dev.villageheart.build;

import dev.villageheart.core.Balance;
import dev.villageheart.core.blueprint.BuildJob;
import dev.villageheart.core.blueprint.CraftChain;
import dev.villageheart.core.blueprint.Material;
import dev.villageheart.core.cook.BatchMath;
import dev.villageheart.core.cook.FuelTable;
import dev.villageheart.core.stock.Reservations;
import dev.villageheart.stock.StackKey;
import dev.villageheart.worker.cook.CookCatalog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/**
 * A build's crafting order (docs/plans/blueprint-book-only.md): when the next material of a build is not in Storage but can be made out of raw
 * materials that are (and that no other build holds), the build system works out the chain, and reserves the raw items and the fuel for the
 * build. The builder then fetches them, makes the material at the hut's crafting table and furnace and carries it for the build.
 *
 * <p>One order at a time per build: the first missing material in step order, a stack at most.
 */
public final class CraftOrders {
	private CraftOrders() {}

	/**
	 * @param material the material it makes (the build's shortfall)
	 * @param chain    what to craft and smelt, in order
	 * @param raw      the stock keys reserved for the order, with the amounts: the chain's raw items and the fuel
	 * @param fuel     fuel item id to the items reserved (part of {@code raw})
	 * @param made     how many of {@code chain.item()} the chain makes
	 * @param covers   how much of the build's shortfall of the material it takes care of
	 */
	public static final class Order {
		public final UUID build;
		public final Material material;
		public final CraftChain.Result chain;
		public final Map<StackKey, Integer> raw;
		public final Map<String, Integer> fuel;
		public final int made;
		public final int covers;
		/** The builder that took the order up (its raw items are in its hands then); null before. */
		@Nullable
		public UUID owner;
		public boolean started;

		Order(UUID build, Material material, CraftChain.Result chain, Map<StackKey, Integer> raw, Map<String, Integer> fuel, int made, int covers) {
			this.build = build;
			this.material = material;
			this.chain = chain;
			this.raw = raw;
			this.fuel = fuel;
			this.made = made;
			this.covers = covers;
		}

		/** The item the chain makes, by id. */
		public String item() { return chain.item(); }

		/** True when the order has this item in its raw items, fuel or any step: what the builder must not hand in while it works. */
		public boolean involves(String itemId) {
			if (chain.consumed().containsKey(itemId) || fuel.containsKey(itemId) || chain.item().equals(itemId)) return true;
			for (CraftChain.Step s : chain.steps()) {
				if (s.recipe().output().equals(itemId)) return true;
				for (CraftChain.Ingredient i : s.recipe().ingredients()) if (i.options().contains(itemId)) return true;
			}
			return false;
		}
	}

	/** Slots the items take in an inventory. */
	static int slots(Map<String, Integer> items) {
		int n = 0;
		for (Map.Entry<String, Integer> e : items.entrySet()) {
			Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(e.getKey())).orElse(null);
			int stack = item == null ? 64 : Math.max(1, item.getDefaultMaxStackSize());
			n += (e.getValue() + stack - 1) / stack;
		}
		return n;
	}

	/**
	 * Plans the order for {@code material} (the first thing the build is short of), at most a stack of it; fewer when the stock or the slots
	 * of a villager do not allow a full one. Reserves the raw items and the fuel under the build and takes them out of {@code left}.
	 *
	 * @param left what builds may still reserve (stock keys without components), changed here
	 * @return null when it cannot be made: no recipe chain, not enough raw material, no fuel for the furnace
	 */
	@Nullable
	public static Order plan(ServerLevel level, BuildJob job, Material material, int missing, Map<StackKey, Integer> left,
			Reservations<StackKey> res) {
		if (missing < 1) return null;
		CraftChain.Book book = CraftBook.of(level);
		List<String> targets = CraftBook.targets(material);
		if (targets.isEmpty()) return null;
		Map<String, StackKey> keys = new HashMap<>();
		Map<String, Integer> stock = new TreeMap<>();
		for (Map.Entry<StackKey, Integer> e : left.entrySet()) {
			if (e.getValue() <= 0 || !e.getKey().patch().isEmpty()) continue;
			String id = BuiltInRegistries.ITEM.getKey(e.getKey().item()).toString();
			keys.put(id, e.getKey());
			stock.merge(id, e.getValue(), Integer::sum);
		}
		for (int n = Math.min(missing, Balance.BUILD_CRAFT_MAX_ITEMS); n >= 1; n = n > 1 ? n / 2 : 0) {
			Optional<CraftChain.Result> found = CraftChain.resolve(targets, n, stock, book);
			if (found.isEmpty()) continue;
			CraftChain.Result chain = found.get();
			if (chain.steps().isEmpty()) continue;
			// the fuel comes out of what the chain leaves
			Map<String, Integer> fuel = new LinkedHashMap<>();
			if (chain.needsFurnace() && !pickFuel(chain, stock, fuel)) continue;
			Map<String, Integer> rawIds = new TreeMap<>(chain.consumed());
			fuel.forEach((id, k) -> rawIds.merge(id, k, Integer::sum));
			if (slots(rawIds) > Balance.BUILD_CRAFT_SLOTS) continue;
			Map<StackKey, Integer> raw = new LinkedHashMap<>();
			for (Map.Entry<String, Integer> e : rawIds.entrySet()) {
				StackKey key = keys.get(e.getKey());
				if (key == null) continue;
				raw.put(key, e.getValue());
			}
			for (Map.Entry<StackKey, Integer> e : raw.entrySet()) {
				res.set(job.id(), e.getKey(), res.reservedBy(job.id(), e.getKey()) + e.getValue());
				left.merge(e.getKey(), -e.getValue(), Integer::sum);
			}
			CraftChain.Step last = chain.steps().get(chain.steps().size() - 1);
			int made = last.runs() * last.recipe().outputCount();
			return new Order(job.id(), material, chain, raw, fuel, made, Math.min(missing, made));
		}
		return null;
	}

	/** True when {@code missing} of the material could be made (ignoring slots and fuel): what the screens may promise. */
	public static boolean canMake(ServerLevel level, Material material, int missing, Map<StackKey, Integer> left) {
		Map<String, Integer> stock = new TreeMap<>();
		for (Map.Entry<StackKey, Integer> e : left.entrySet()) {
			if (e.getValue() > 0 && e.getKey().patch().isEmpty()) {
				stock.merge(BuiltInRegistries.ITEM.getKey(e.getKey().item()).toString(), e.getValue(), Integer::sum);
			}
		}
		return CraftChain.resolve(CraftBook.targets(material), missing, stock, CraftBook.of(level)).isPresent();
	}

	/** Chooses the fuel for the chain's smelts out of the stock the chain leaves; false when it does not cover them. */
	private static boolean pickFuel(CraftChain.Result chain, Map<String, Integer> stock, Map<String, Integer> fuel) {
		Map<String, Integer> left = new TreeMap<>(stock);
		chain.consumed().forEach((id, n) -> left.merge(id, -n, Integer::sum));
		Map<String, Integer> heat = new HashMap<>();
		Map<String, Integer> count = new HashMap<>();
		for (Map.Entry<String, Integer> e : left.entrySet()) {
			if (e.getValue() <= 0) continue;
			Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(e.getKey())).orElse(null);
			if (item == null) continue;
			var h = CookCatalog.heat(item);
			if (h.isEmpty()) continue;
			heat.put(e.getKey(), h.getAsInt());
			count.put(e.getKey(), e.getValue());
		}
		int need = chain.smelts() * FuelTable.HEAT_PER_ITEM;
		BatchMath.FuelPick pick = BatchMath.pickFuel(need, heat, BatchMath.fuelOrder(heat.keySet()), count);
		if (pick.totalHeat() < need || pick.items() < 1) return false;
		fuel.put(pick.id(), pick.items());
		return true;
	}

	/** The first material in {@code order} that {@code missing} lists, or null. */
	@Nullable
	public static String firstMissing(Iterable<String> order, Map<String, Integer> missing) {
		for (String m : order) if (missing.containsKey(m)) return m;
		return null;
	}

	/** Item ids of the raw items of an order, for logging. */
	static List<String> rawIds(Order o) {
		List<String> out = new ArrayList<>();
		for (Map.Entry<StackKey, Integer> e : o.raw.entrySet()) out.add(BuiltInRegistries.ITEM.getKey(e.getKey().item()) + " x" + e.getValue());
		return out;
	}
}
