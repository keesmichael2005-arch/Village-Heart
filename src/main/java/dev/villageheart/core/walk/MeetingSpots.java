package dev.villageheart.core.walk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where each villager stands at the bell meeting (#79 phase 3): its own cell round the bell, so the villagers of the meeting do not all walk
 * to one cell beside it and push each other about the whole meeting. The spots are the dry, open cells of the walk map from
 * {@link #MIN_RADIUS} to {@link #MAX_RADIUS} blocks from the bell at about its height, every other cell first (no two of those side by
 * side), nearest first, then round the bell; the {@code index}-th villager takes the {@code index}-th spot.
 */
public final class MeetingSpots {
	/** The spots are at least this far (flat, from the bell's centre to the cell's centre) from the bell: not beside it, in the way. */
	public static final double MIN_RADIUS = 1.9;
	/** And at most this far. */
	public static final double MAX_RADIUS = 5.0;

	private MeetingSpots() {}

	/** The spots round the bell at (bx, by, bz), in the order they are given out, packed with {@link WalkMap#cell}. */
	public static List<Long> spots(WalkMap map, int bx, int by, int bz) {
		record Spot(long cell, int parity, double dist, double angle) {}
		List<Spot> out = new ArrayList<>();
		int r = (int) Math.ceil(MAX_RADIUS);
		for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
			double d = Math.hypot(dx, dz);
			if (d < MIN_RADIUS || d > MAX_RADIUS) continue;
			int x = bx + dx, z = bz + dz;
			for (int y : map.cellsAt(x, z)) {
				if (Math.abs(y - by) > 1) continue;
				Ground k = map.kind(x, y, z);
				if (k != Ground.ROAD && k != Ground.BRIDGE && k != Ground.GROUND) continue;
				out.add(new Spot(WalkMap.cell(x, y, z), Math.floorMod(dx + dz, 2), Math.round(d * 2) / 2.0, Math.atan2(dz, dx)));
			}
		}
		out.sort(Comparator.comparingInt(Spot::parity).thenComparingDouble(Spot::dist).thenComparingDouble(Spot::angle));
		List<Long> cells = new ArrayList<>(out.size());
		for (Spot s : out) cells.add(s.cell());
		return cells;
	}

	/** The spot of the {@code index}-th villager of the meeting; {@link WalkMap#NONE} when the map has none round the bell. */
	public static long spot(WalkMap map, int bx, int by, int bz, int index) {
		List<Long> s = spots(map, bx, by, bz);
		return s.isEmpty() ? WalkMap.NONE : s.get(Math.floorMod(index, s.size()));
	}
}
