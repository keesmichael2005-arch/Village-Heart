package dev.villageheart.core.siege;

import dev.villageheart.core.Balance;

/** When zombies walk to the village (docs/plans/M25.md 3.11). Lamps do not count. Peaceful never lures. */
public final class Lure {
	private Lure() {}

	public static boolean active(int dayTime, int seenWallOrGateCells, boolean peaceful, boolean siegeRunning) {
		if (peaceful || seenWallOrGateCells < Balance.LURE_MIN_WALL_CELLS) return false;
		if (siegeRunning) return true;
		return dayTime >= Balance.LURE_NIGHT_START && dayTime < Balance.LURE_NIGHT_END;
	}

	/**
	 * Whether a mob stands at the end of its path: within 1.5 blocks of the last node. The offsets are the mob's position minus
	 * the node's bottom centre. The breach goal breaks a wall only from here, so the lure walks a blocked path all the way here
	 * before it hands over ({@link #handOff}).
	 */
	public static boolean atPathEnd(double dx, double dy, double dz) {
		return dx * dx + dy * dy + dz * dz <= 2.25;
	}

	/**
	 * Whether the lure stops walking and leaves the zombie to the breach goal: its path cannot reach the village, it stands
	 * beside a defence cell, and it is at the end of that path. Beside a wall but short of the path's end (a corner of the
	 * ring, or the wall it passes on the way to the face nearest the villager) it keeps walking. Stopping there left a zombie
	 * that neither goal moved, until a random stroll happened to take it to the end.
	 */
	public static boolean handOff(boolean pathReaches, boolean besideDefence, boolean atPathEnd) {
		return !pathReaches && besideDefence && atPathEnd;
	}
}
