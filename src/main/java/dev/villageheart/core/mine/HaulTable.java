package dev.villageheart.core.mine;

import dev.villageheart.core.job.ToolTier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * The haul tables of DESIGN section 5.3, one per {@link DepthBand}. The pickaxe tier changes the pace (elsewhere), gates the diamond (iron
 * or better), and a wooden pickaxe mines only the stone and coal entries (#37, Kees 2026-12-18: no copper, iron, redstone, lapis, gold or
 * diamond). Every chance entry draws exactly one {@code nextDouble()} in table order, whether the tier allows it or not, so the same haul
 * index gives the same results for every pickaxe except for the entries it may not get.
 */
public final class HaulTable {
	private HaulTable() {}

	private static final String COBBLE = "minecraft:cobblestone", DEEPSLATE = "minecraft:cobbled_deepslate", COAL = "minecraft:coal",
			RAW_COPPER = "minecraft:raw_copper", RAW_IRON = "minecraft:raw_iron", REDSTONE = "minecraft:redstone",
			LAPIS = "minecraft:lapis_lazuli", RAW_GOLD = "minecraft:raw_gold", DIAMOND = "minecraft:diamond";

	private static final List<HaulEntry> HIGH = List.of(
			fixed(COBBLE, 24), fixed(COAL, 2), fixed(RAW_COPPER, 1),
			chance(RAW_IRON, 1, 0.30));
	private static final List<HaulEntry> MID = List.of(
			fixed(COBBLE, 18), fixed(COAL, 2), fixed(RAW_COPPER, 2), fixed(RAW_IRON, 2),
			chance(REDSTONE, 4, 0.20), chance(LAPIS, 4, 0.10));
	private static final List<HaulEntry> DEEP = List.of(
			fixed(DEEPSLATE, 18), fixed(COAL, 1), fixed(RAW_IRON, 3),
			chance(REDSTONE, 4, 0.30), chance(LAPIS, 4, 0.20), chance(RAW_GOLD, 1, 0.20),
			new HaulEntry(DIAMOND, 1, 0.02, Optional.of(ToolTier.IRON)));

	private static HaulEntry fixed(String id, int n) { return new HaulEntry(id, n, 1.0, Optional.empty()); }

	private static HaulEntry chance(String id, int n, double p) { return new HaulEntry(id, n, p, Optional.empty()); }

	/** What a wooden pickaxe can mine (#37). */
	private static final java.util.Set<String> WOODEN = java.util.Set.of(COBBLE, DEEPSLATE, COAL);

	/** True when a pickaxe of {@code tier} may get this entry: the entry's own gate, and stone and coal only for wood (#37). */
	public static boolean allows(HaulEntry e, ToolTier tier) {
		return e.allows(tier) && (tier != ToolTier.WOOD || WOODEN.contains(e.itemId()));
	}

	public static List<HaulEntry> entries(DepthBand b) {
		return switch (b) {
			case HIGH -> HIGH;
			case MID -> MID;
			case DEEP -> DEEP;
		};
	}

	/** One haul: item id to count, in table order, zero counts left out. */
	public static Map<String, Integer> roll(DepthBand b, ToolTier tier, RandomGenerator rng) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (HaulEntry e : entries(b)) {
			if (e.fixed()) {
				if (allows(e, tier)) out.merge(e.itemId(), e.count(), Integer::sum);
				continue;
			}
			double d = rng.nextDouble();
			if (allows(e, tier) && d < e.chance()) out.merge(e.itemId(), e.count(), Integer::sum);
		}
		return out;
	}

	/** The mean count per haul of every item (fixed + chance x count; a gated entry counts 0). */
	public static Map<String, Double> expected(DepthBand b, ToolTier tier) {
		Map<String, Double> out = new LinkedHashMap<>();
		for (HaulEntry e : entries(b)) {
			double n = !allows(e, tier) ? 0.0 : e.fixed() ? e.count() : e.chance() * e.count();
			out.merge(e.itemId(), n, Double::sum);
		}
		return out;
	}

	/** Every item id any table can give. */
	public static List<String> allItems() {
		List<String> out = new ArrayList<>();
		for (DepthBand b : DepthBand.values()) for (HaulEntry e : entries(b)) if (!out.contains(e.itemId())) out.add(e.itemId());
		return out;
	}
}
