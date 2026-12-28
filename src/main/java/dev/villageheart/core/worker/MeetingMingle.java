package dev.villageheart.core.worker;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.Ground;
import dev.villageheart.core.walk.MeetingSpots;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The bell meeting (#92): villagers arrive on the route planner at their own spot round the bell ({@link MeetingSpots}), then mill about
 * with Minecraft's own meeting behaviour while they stay within {@link Balance#MEET_RADIUS} of the bell. One farther off is walked back.
 * Their strolls stay near the bell: {@link #strollCells} are the open, dry cells within the radius that are connected to the bell's
 * surroundings without leaving it (never a pond, a doorway or a room walled off).
 */
public final class MeetingMingle {
	/** Cells this close (across, from the bell's centre to the cell's centre) are the bell's own and beside it: never strolled to. */
	public static final double BESIDE_BELL = 1.5;
	/** A stroll goes at least this far (across) from where the villager stands: a real stroll, not a shuffle on the spot. */
	public static final double STROLL_MIN = 4.0;
	/** Within this many blocks up or down of the bell counts as at the meeting (not a cellar under it, nor a roof over it). */
	public static final int MEET_HEIGHT = 4;
	/** A stroll cut short nearer than this (across) to where it began never got going. */
	public static final double STROLL_BEGUN = 1.5;
	/** Ticks until a stroll that never got going (no path, stopped at once, blocked) is tried again: at most one path search each. */
	public static final int STROLL_RETRY_TICKS = 40;
	/** Stroll cells are at most this many blocks above or below the bell. */
	private static final int STROLL_HEIGHT = 2;

	private MeetingMingle() {}

	/**
	 * Close enough to mill about: within {@link Balance#MEET_RADIUS} across and {@link #MEET_HEIGHT} up or down of the bell. The offsets are
	 * from the bell block's centre (bottom centre for {@code dy}).
	 */
	public static boolean near(double dx, double dy, double dz) {
		return dx * dx + dz * dz <= (double) Balance.MEET_RADIUS * Balance.MEET_RADIUS && Math.abs(dy) <= MEET_HEIGHT;
	}

	/** Too far from the bell to mill about: the villager is walked back to its spot on the route planner. */
	public static boolean tooFar(double dx, double dy, double dz) { return !near(dx, dy, dz); }

	/**
	 * The cells a villager at the meeting round the bell at (bx, by, bz) may stroll to, packed with {@link WalkMap#cell}: road, bridge or
	 * ground cells within {@link Balance#MEET_RADIUS} (centre to centre) and {@link #STROLL_HEIGHT} up or down, not beside the bell, reached
	 * from the cells right round the bell by moves that never leave the radius (or from the meeting spots when the bell has no open cell
	 * beside it). Empty when the map has nothing round the bell yet.
	 */
	public static List<Long> strollCells(WalkMap map, int bx, int by, int bz) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<Long> open = new ArrayDeque<>();
		// from the cells right round the bell (where its meeting is), else from the meeting spots
		for (int dz = -2; dz <= 2; dz++) for (int dx = -2; dx <= 2; dx++) {
			for (int y : map.cellsAt(bx + dx, bz + dz)) {
				if (Math.abs(y - by) <= 1 && walkable(map, bx, by, bz, bx + dx, y, bz + dz) && seen.add(WalkMap.cell(bx + dx, y, bz + dz))) {
					open.add(WalkMap.cell(bx + dx, y, bz + dz));
				}
			}
		}
		if (open.isEmpty()) for (long c : MeetingSpots.spots(map, bx, by, bz)) if (seen.add(c)) open.add(c);
		List<Long> out = new ArrayList<>();
		while (!open.isEmpty()) {
			long c = open.poll();
			int x = Trail.unpackX(c), y = Trail.unpackY(c), z = Trail.unpackZ(c);
			int dx = x - bx, dz = z - bz;
			if (dx * dx + dz * dz >= BESIDE_BELL * BESIDE_BELL) out.add(c);
			map.moves(x, y, z, n -> {
				if (seen.contains(n) || !walkable(map, bx, by, bz, Trail.unpackX(n), Trail.unpackY(n), Trail.unpackZ(n))) return;
				seen.add(n);
				open.add(n);
			});
		}
		out.sort(null);
		return out;
	}

	/** A cell a stroll may cross: road, bridge or ground within the radius and the stroll height, never the bell's own column. */
	private static boolean walkable(WalkMap map, int bx, int by, int bz, int x, int y, int z) {
		int dx = x - bx, dz = z - bz;
		long d2 = (long) dx * dx + (long) dz * dz;
		if (d2 == 0 || d2 > (long) Balance.MEET_RADIUS * Balance.MEET_RADIUS || Math.abs(y - by) > STROLL_HEIGHT) return false;
		Ground k = map.kind(x, y, z);
		return k == Ground.ROAD || k == Ground.BRIDGE || k == Ground.GROUND;
	}

	/**
	 * Where a villager standing at (x, z) strolls next: one of {@code cells} at least {@link #STROLL_MIN} away, chosen by {@code roll} in
	 * [0, 1). {@link WalkMap#NONE} when there is none.
	 */
	public static long pickStroll(List<Long> cells, double x, double z, double roll) {
		List<Long> far = new ArrayList<>(cells.size());
		for (long c : cells) {
			double dx = Trail.unpackX(c) + 0.5 - x, dz = Trail.unpackZ(c) + 0.5 - z;
			if (dx * dx + dz * dz >= STROLL_MIN * STROLL_MIN) far.add(c);
		}
		if (far.isEmpty()) return WalkMap.NONE;
		int i = (int) Math.floor(Math.max(0, Math.min(0.999999, roll)) * far.size());
		return far.get(i);
	}

	/**
	 * When the next stroll is due, once one has ended at {@code now}: the full {@code wait} from its start when it was walked ({@code went}
	 * blocks across from where it began, or to within {@link #STROLL_BEGUN} of its cell, {@code left} blocks away), else
	 * {@link #STROLL_RETRY_TICKS} from now. A stroll that never got going must not cost the villager the whole wait (#123).
	 */
	public static long nextStrollAt(long startedAt, int wait, long now, double went, double left) {
		return went >= STROLL_BEGUN || left < STROLL_BEGUN ? startedAt + wait : now + STROLL_RETRY_TICKS;
	}

	/**
	 * The stroll cell nearest to a friend standing at (fx, fz) but not on it (at least 1 block across): friends drift together at the meeting
	 * (#132). {@link WalkMap#NONE} when there is no such cell.
	 */
	public static long nearestTo(List<Long> cells, double fx, double fz) {
		long best = WalkMap.NONE;
		double bestD = Double.MAX_VALUE;
		for (long c : cells) {
			double dx = dev.villageheart.core.walk.Trail.unpackX(c) + 0.5 - fx, dz = dev.villageheart.core.walk.Trail.unpackZ(c) + 0.5 - fz;
			double d = dx * dx + dz * dz;
			if (d >= 1.0 && d < bestD) {
				bestD = d;
				best = c;
			}
		}
		return best;
	}
}
