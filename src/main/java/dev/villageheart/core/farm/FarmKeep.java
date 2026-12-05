package dev.villageheart.core.farm;

import dev.villageheart.core.Balance;

/**
 * What a farmer never hands in to Storage: {@link Balance#SEED_RESERVE} (16) of each seed, carrot and potato to replant with, and bone meal
 * (Kees, 2026-12-05; M10 kept a stack of each seed). Surplus seeds of a full stack go in the Farmhouse chest. Crops go to Storage.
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

	public static boolean isSeed(String itemId) {
		return itemId.equals("minecraft:wheat_seeds") || itemId.equals("minecraft:beetroot_seeds");
	}

	/** True for the two seeds the farmer composts. */
	public static boolean isCompostSeed(String itemId) { return isSeed(itemId); }

	/** Seeds above the reserve: what the farmer composts (when not stashing a stack in the Farmhouse chest). */
	public static int surplus(int have) { return Math.max(0, have - Balance.SEED_RESERVE); }

	/** How many of this seed to put in the Farmhouse chest, keeping the replant reserve. Zero until they hold a full stack. */
	public static int stashAmount(String itemId, int have) {
		if (!isSeed(itemId) || have < Balance.FARM_STACK) return 0;
		return Math.max(0, have - Balance.SEED_RESERVE);
	}

	public static boolean hasSeedStash(java.util.Map<String, Integer> have) {
		for (var e : have.entrySet()) {
			int n = e.getValue() == null ? 0 : e.getValue();
			if (stashAmount(e.getKey(), n) > 0) return true;
		}
		return false;
	}

	/**
	 * During work, Storage only when every dumpable crop they are carrying is at least {@link Balance#FARM_STORAGE_MIN},
	 * or one of those crops is a full {@link Balance#FARM_STACK}. Seeds never start a Storage trip.
	 */
	public static boolean hasStorageBatch(java.util.Map<String, Integer> have) {
		int dumpKinds = 0;
		int ready = 0;
		boolean oneFull = false;
		for (var e : have.entrySet()) {
			int n = e.getValue() == null ? 0 : e.getValue();
			if (isSeed(e.getKey())) continue;
			if (keep(e.getKey(), n) >= n) continue;
			dumpKinds++;
			if (n >= Balance.FARM_STACK) oneFull = true;
			if (n >= Balance.FARM_STORAGE_MIN) ready++;
		}
		if (dumpKinds == 0) return false;
		return oneFull || ready == dumpKinds;
	}
}
