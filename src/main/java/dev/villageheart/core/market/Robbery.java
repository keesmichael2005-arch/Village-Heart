package dev.villageheart.core.market;

import dev.villageheart.core.Balance;

/**
 * Whether a trip is robbed (caravans #91, step 4): never with a guard; otherwise {@link Balance#CARAVAN_ROB_CHANCE}, rolled from the world
 * seed and the trip number so a restart cannot re-roll it.
 */
public final class Robbery {
	private static final long SALT = 0x2088_E2B1L;

	private Robbery() {}

	public static boolean robbed(long worldSeed, long trip, int guards) {
		if (guards > 0) return false;
		return TownNames.rng(worldSeed, trip, SALT).nextDouble() < Balance.CARAVAN_ROB_CHANCE;
	}
}
