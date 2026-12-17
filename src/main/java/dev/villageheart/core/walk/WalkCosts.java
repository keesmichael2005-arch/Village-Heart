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
 * @param lane   the walker's own line (#93): at most this much extra, in tenths of a road step, for a level step onto a road or bridge cell
 *               of a way two or more wide that is off the walker's line across it ({@link #offLine}); 0 for no line
 * @param vary   the walker's own small preference: up to this much extra, in tenths of a road step, on the road and bridge cells of each
 *               8 x 8 block square, fixed by {@code seed}, so walkers spread over parallel roads of about the same length; 0 for none
 * @param seed   the walker the preference belongs to ({@link #forWalker})
 */
public record WalkCosts(int road, int ground, int water, int climb, int cave, int lane, int vary, long seed) {
	public WalkCosts {
		if (road < 1 || ground < 1 || water < 1 || climb < 0 || cave < 1 || lane < 0 || vary < 0) throw new IllegalArgumentException("prices must be positive");
	}

	/** No lanes and no walker's preference. */
	public WalkCosts(int road, int ground, int water, int climb, int cave) { this(road, ground, water, climb, cave, 0, 0, 0); }

	/** Same, with a cave priced {@link Balance#WALK_CAVE_COST} times this ground's share of the hired ground price. */
	public WalkCosts(int road, int ground, int water, int climb) {
		this(road, ground, water, climb, Math.max(water + 1, Balance.WALK_CAVE_COST * ground / Math.max(1, Balance.WALK_GROUND_COST)));
	}

	/**
	 * A hired walk: a road that connects always wins over ground, water only when nothing dry exists. On a road two or more wide it keeps
	 * to its own line across it ({@link Balance#WALK_LANE_COST}, {@link #offLine}).
	 */
	public static WalkCosts hired() {
		return new WalkCosts(1, Balance.WALK_GROUND_COST, Balance.WALK_WATER_COST, Balance.WALK_CLIMB_COST, Balance.WALK_CAVE_COST, Balance.WALK_LANE_COST,
				0, 0);
	}

	/** A guard on patrol or answering the alarm: the shortest dry way, ground costs the same as road, water still dear. */
	public static WalkCosts guard() {
		int share = Math.max(1, Balance.WALK_GROUND_COST);
		return new WalkCosts(1, 1, Balance.WALK_WATER_COST / share, Balance.WALK_CLIMB_COST, Balance.WALK_CAVE_COST / share);
	}

	/** Same prices with another ground price (tests turn it down). */
	public WalkCosts withGround(int newGround) { return new WalkCosts(road, newGround, water, climb, cave, lane, vary, seed); }

	/** Same prices with another price for being off the walker's line (0: no line). */
	public WalkCosts withLane(int newLane) { return new WalkCosts(road, ground, water, climb, cave, newLane, vary, seed); }

	/** Same prices with this walker's own small preference among roads ({@link Balance#WALK_VARY_COST}), fixed by its id. */
	public WalkCosts forWalker(long walkerSeed) { return new WalkCosts(road, ground, water, climb, cave, lane, Balance.WALK_VARY_COST, walkerSeed); }

	/** A walker's seed from its id (a villager's UUID). */
	public static long seedOf(java.util.UUID id) { return id.getMostSignificantBits() * 31 + id.getLeastSignificantBits(); }

	/** The walker's extra on a road cell at (x, z), in tenths of a road step: the same for every cell of an 8 x 8 square. */
	int preference(int x, int z) {
		if (vary == 0) return 0;
		long h = seed ^ ((long) (x >> 3) * 0x9E3779B97F4A7C15L) ^ ((long) (z >> 3) * 0xC2B2AE3D27D4EB4FL);
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return (int) Long.remainderUnsigned(h, vary + 1L);
	}

	/** Cells of the way counted on each side of a cell, at most: a way wider than {@code 2 * LINE_CAP + 1} is as wide as that. */
	public static final int LINE_CAP = 4;
	/** A walker's line moves at most this much (thousandths of the way's width) from its own place, square by square. */
	public static final int LINE_DRIFT = 150;

	/**
	 * The walker's line across a way at (x, z), in thousandths of its width from the left of the direction of travel (0 the far left, 1000
	 * the far right): the walker's own place across, fixed by its seed, moved by up to {@link #LINE_DRIFT} for each 16 x 16 square, so the
	 * line drifts gently along a long road. Seen from the direction of travel, so a walker on the right going one way is on the right
	 * coming back too.
	 */
	public int line(int x, int z) {
		int own = (int) Long.remainderUnsigned(mix(seed ^ 0x5DEECE66DL), 1001);
		long h = mix(seed ^ ((long) (x >> 4) * 0x9E3779B97F4A7C15L) ^ ((long) (z >> 4) * 0xC2B2AE3D27D4EB4FL) ^ 0x2545F4914F6CDD1DL);
		int drift = (int) Long.remainderUnsigned(h, 2L * LINE_DRIFT + 1) - LINE_DRIFT;
		return Math.max(0, Math.min(1000, own + drift));
	}

	/**
	 * The extra, in tenths of a road step, for a level step onto a road or bridge cell at (x, z) that has {@code left} cells of the way to
	 * its left and {@code right} to its right (counted up to {@link #LINE_CAP}): {@link #lane} times how far the cell is from the walker's
	 * line, as a share of the way's width. 0 on a way one wide (one position across it), and for a walk with no line.
	 */
	public int offLine(int left, int right, int x, int z) {
		if (lane == 0 || left + right == 0) return 0;
		int at = 1000 * left / (left + right);
		return (lane * Math.abs(at - line(x, z)) + 500) / 1000;
	}

	private static long mix(long h) {
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return h;
	}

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
