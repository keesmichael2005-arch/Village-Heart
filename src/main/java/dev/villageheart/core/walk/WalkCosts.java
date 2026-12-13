package dev.villageheart.core.walk;

import dev.villageheart.core.Balance;

/**
 * The price of one straight step onto each kind of ground, and of each block climbed. A diagonal step costs 1.4 times as much.
 *
 * @param road   road, path, stairs and bridge, a doorway, a gate and a ladder
 * @param ground natural terrain (and unknown columns)
 * @param water  a column of water
 * @param climb  extra for each block a step goes up
 * @param cave   a cave cell (natural ground under a natural roof)
 */
public record WalkCosts(int road, int ground, int water, int climb, int cave) {
	public WalkCosts {
		if (road < 1 || ground < 1 || water < 1 || climb < 0 || cave < 1) throw new IllegalArgumentException("prices must be positive");
	}

	/** Same, with a cave priced {@link Balance#WALK_CAVE_COST} times this ground's share of the hired ground price. */
	public WalkCosts(int road, int ground, int water, int climb) {
		this(road, ground, water, climb, Math.max(water + 1, Balance.WALK_CAVE_COST * ground / Math.max(1, Balance.WALK_GROUND_COST)));
	}

	/** A hired walk: a road that connects always wins over ground, water only when nothing dry exists. */
	public static WalkCosts hired() {
		return new WalkCosts(1, Balance.WALK_GROUND_COST, Balance.WALK_WATER_COST, Balance.WALK_CLIMB_COST, Balance.WALK_CAVE_COST);
	}

	/** A guard on patrol or answering the alarm: the shortest dry way, ground costs the same as road, water still dear. */
	public static WalkCosts guard() {
		int share = Math.max(1, Balance.WALK_GROUND_COST);
		return new WalkCosts(1, 1, Balance.WALK_WATER_COST / share, Balance.WALK_CLIMB_COST, Balance.WALK_CAVE_COST / share);
	}

	/** Same prices with another ground price (tests turn it down). */
	public WalkCosts withGround(int newGround) { return new WalkCosts(road, newGround, water, climb, cave); }

	int price(Ground kind) {
		return switch (kind) {
			case ROAD, BRIDGE, DOOR, GATE, LADDER -> road;
			case WATER -> water;
			case CAVE -> cave;
			default -> ground;
		};
	}

	int cheapest() { return Math.min(road, Math.min(ground, water)); }
}
