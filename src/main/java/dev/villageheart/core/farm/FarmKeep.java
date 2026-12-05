package dev.villageheart.core.farm;

import dev.villageheart.core.Balance;

/**
 * What a farmer never hands in to Storage: {@link Balance#SEED_RESERVE} (16) of each seed, carrot and potato to replant with, and bone meal
 * (Kees, 2026-12-05; M10 kept a stack of each seed). Everything else is handed in.
 */
public final class FarmKeep {
	private FarmKeep() {}

	public static int keep(String itemId, int have) {
		return switch (itemId) {
			case "minecraft:wheat_seeds", "minecraft:beetroot_seeds", "minecraft:carrot", "minecraft:potato" -> Math.min(have, Balance.SEED_RESERVE);
			case "minecraft:bone_meal" -> Math.min(have, 64);
			default -> 0;
		};
	}

	/** True for the two seeds the farmer composts. */
	public static boolean isCompostSeed(String itemId) { return itemId.equals("minecraft:wheat_seeds") || itemId.equals("minecraft:beetroot_seeds"); }

	/** Seeds above the reserve: what the farmer composts. */
	public static int surplus(int have) { return Math.max(0, have - Balance.SEED_RESERVE); }

	/**
	 * True when the farmer should start a Storage trip during work: they have at least {@link Balance#FARM_STORAGE_MIN} of some item
	 * they will actually hand in (not only the replant keep).
	 */
	public static boolean hasStorageBatch(java.util.Map<String, Integer> have) {
		for (var e : have.entrySet()) {
			int n = e.getValue() == null ? 0 : e.getValue();
			if (n >= Balance.FARM_STORAGE_MIN && keep(e.getKey(), n) < n) return true;
		}
		return false;
	}
}
