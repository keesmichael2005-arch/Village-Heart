package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * What every item is worth in emeralds (caravans #91, step 1). Raw items come from {@link RawValues}. A made item is worth its cheapest
 * recipe: the cheapest accepted item in each slot, summed, plus {@link Balance#CARAVAN_CRAFT_BONUS} for crafting (none for packing 2x2 or
 * 3x3 of one item), plus a share of fuel for smelting, divided by the count made. Repeated relaxation, at most
 * {@link Balance#CARAVAN_VALUE_PASSES} passes, values only go down: a recipe loop ends, and a loop with no valued way in gives no value. An
 * item no recipe and no table reaches, or an excluded one, has no value. Immutable.
 */
public final class ItemValues {
	private final Map<String, Double> values;

	private ItemValues(Map<String, Double> values) { this.values = Collections.unmodifiableMap(values); }

	/** The raw table and aliases only (no recipes known yet). */
	public static final ItemValues RAW_ONLY = compute(List.of());

	public static ItemValues compute(List<ValueRecipe> recipes) {
		Map<String, Double> v = new HashMap<>();
		RawValues.all().forEach((id, value) -> {
			if (!ValueExclusions.excluded(id)) v.put(id, value);
		});
		double fuel = RawValues.raw("minecraft:coal").orElse(0.1) / Balance.CARAVAN_SMELTS_PER_COAL;
		for (int pass = 0; pass < Balance.CARAVAN_VALUE_PASSES; pass++) {
			boolean changed = false;
			for (ValueRecipe r : recipes) {
				String out = r.output();
				if (RawValues.raw(out).isPresent() || ValueExclusions.excluded(out)) continue;
				double total = 0;
				boolean known = true;
				for (List<String> slot : r.slots()) {
					double best = Double.POSITIVE_INFINITY;
					for (String option : slot) {
						Double o = v.get(option);
						if (o != null && o < best) best = o;
					}
					if (best == Double.POSITIVE_INFINITY) {
						known = false;
						break;
					}
					total += best;
				}
				if (!known || r.slots().isEmpty()) continue;
				double each = switch (r.kind()) {
					case CRAFT -> total * (r.packing() ? 1.0 : 1.0 + Balance.CARAVAN_CRAFT_BONUS) / r.count();
					case SMELT -> (total + fuel) / r.count();
					case CUT -> total / r.count();
				};
				changed |= lower(v, out, each);
			}
			for (var e : RawValues.aliases().entrySet()) {
				if (ValueExclusions.excluded(e.getKey())) continue;
				Double base = v.get(e.getValue().base());
				if (base != null) changed |= lower(v, e.getKey(), base * e.getValue().factor());
			}
			if (!changed) break;
		}
		return new ItemValues(v);
	}

	private static boolean lower(Map<String, Double> v, String id, double value) {
		if (!(value > 0) || Double.isInfinite(value)) return false;
		Double now = v.get(id);
		if (now != null && value >= now - 1e-12) return false;
		v.put(id, value);
		return true;
	}

	/** Emeralds per item; empty when the item has no value. */
	public OptionalDouble value(String id) {
		Double d = values.get(id);
		return d == null ? OptionalDouble.empty() : OptionalDouble.of(d);
	}

	public boolean has(String id) { return values.containsKey(id); }

	public Map<String, Double> all() { return values; }
}
