package dev.villageheart.core.walk;

import java.util.List;
import java.util.function.LongPredicate;

/**
 * Passing walkers that come the other way (#79 phase 3). While a walker follows its route it looks a couple of blocks ahead along its next
 * route cells. A walker heading the opposite way on those cells is passed by stepping to a free cell beside the route for a moment
 * ({@link Action#ASIDE}), then the route goes on. Where there is no room beside the way (a bridge or a path one wide over water, a doorway,
 * a gate, a ladder: a narrow stretch) one of the two waits just before it until the other is through ({@link Action#WAIT}): the one already
 * on the stretch goes on, and of two that are not on it yet the one with the lower id goes first. A walker going the same way just ahead in
 * the same lane is not walked into: the one behind holds back until there is a gap ({@link Action#FOLLOW}). Pure rules: the glue ({@code WalkTo})
 * gives it the walkers around and does what it says; the jam rules stay the fallback.
 */
public final class Passing {
	/** How far ahead (flat, from the walker) along its route cells an oncoming walker is looked for. */
	public static final double LOOK = 2.5;
	/** A walker this close (flat) to a route cell is on it. */
	public static final double ON_ROUTE = 0.75;
	/** A narrow stretch that starts within this many route cells ahead is waited before. */
	public static final int NARROW_AHEAD = 3;
	/** A narrow stretch is followed along the route at most this many cells (the glue looks for walkers at least this far round). */
	public static final int NARROW_MAX = 24;
	/** A cell beside the way with a villager this close (flat) to its centre is taken. */
	public static final double TAKEN = 0.7;
	/** A walker going the same way less than this far ahead (along the heading, blocks) and in the same lane is not walked into. */
	public static final double FOLLOW_GAP = 1.2;
	/** Two headings with a dot product below this are opposite ways. */
	private static final double OPPOSITE = -0.3;

	private Passing() {}

	/**
	 * A villager near the walker: its id (the lower goes first), where it is, and which way it is heading along its own route (0, 0 when it
	 * walks no route of ours: it only takes up room).
	 */
	public record Other(int id, double x, double y, double z, double hx, double hz) {
		public boolean walking() { return hx != 0 || hz != 0; }
	}

	public enum Action {
		/** Walk on along the route. */
		GO,
		/** Step to the cell given beside the route and stay there until the other walker has passed. */
		ASIDE,
		/** Wait for the other walker to come through a narrow stretch: at the cell given beside the way, or where the walker stands. */
		WAIT,
		/** Hold back where the walker stands: another walker going the same way is less than {@link #FOLLOW_GAP} ahead of it. */
		FOLLOW
	}

	/**
	 * What to do now.
	 *
	 * @param spot  the cell to stand in (packed with {@link WalkMap#cell}); {@link WalkMap#NONE} to stay where the walker stands
	 * @param other the id of the walker that is passed or waited for
	 */
	public record Decision(Action action, long spot, int other) {
		public static final Decision GO = new Decision(Action.GO, WalkMap.NONE, -1);

		public boolean hasSpot() { return spot != WalkMap.NONE; }
	}

	/**
	 * @param route    the walker's route
	 * @param progress the farthest route cell it has come to
	 * @param me       the walker's id
	 * @param x        where it is (y, z likewise)
	 * @param others   the villagers around it (itself left out)
	 * @param blocked  cells to keep off
	 */
	public static Decision decide(WalkMap map, List<RoutePlanner.Step> route, int progress, int me, double x, double y, double z, List<Other> others,
			LongPredicate blocked) {
		if (route.isEmpty() || others.isEmpty()) return Decision.GO;
		int n = route.size();
		progress = Math.max(0, Math.min(progress, n - 1));
		double[] h = heading(route, progress);
		if (h == null) return Decision.GO;
		// ---- a narrow stretch just ahead (or under the walker)
		int ns = -1;
		for (int i = progress; i < n && i <= progress + NARROW_AHEAD; i++) {
			if (narrow(map, route, i, blocked)) {
				ns = i;
				break;
			}
		}
		if (ns >= 0) {
			// the stretch may begin behind the progress cell (progress runs up to 1.5 blocks ahead of the walker)
			while (ns > 0 && ns > progress - NARROW_AHEAD && narrow(map, route, ns - 1, blocked)) ns--;
			int ne = ns;
			while (ne + 1 < n && ne + 1 <= ns + NARROW_MAX && narrow(map, route, ne + 1, blocked)) ne++;
			boolean meOnIt = onStretch(route, ns, ne, x, y, z);
			Other first = null, wait = null;
			for (Other o : others) {
				if (!oncoming(o, h, y)) continue;
				boolean oOnIt = onStretch(route, ns, ne, o.x(), o.y(), o.z());
				// through it already, on this side, and not past this walker yet: it is about to walk by
				boolean through = !oOnIt && flat(o.x(), o.z(), route.get(Math.max(0, ns - 1))) <= LOOK && (o.x() - x) * h[0] + (o.z() - z) * h[1] > 0;
				boolean coming = oOnIt || through || (ne + 1 < n && flat(o.x(), o.z(), route.get(ne + 1)) <= LOOK);
				if (!coming) continue;
				if (first == null) first = o;
				if (wait == null && (oOnIt || through || o.id() < me)) wait = o;
			}
			// already on it: through, the other waits; neither on it yet and this one has the lowest id: it goes first
			if (first != null) {
				if (!meOnIt && wait != null) return new Decision(Action.WAIT, waitSpot(map, route, progress, ns, h, others, blocked), wait.id());
				return Decision.GO;
			}
		}
		// ---- an oncoming walker on the next cells
		Other met = null;
		for (int j = progress; j < n && j <= progress + 6 && met == null; j++) {
			RoutePlanner.Step s = route.get(j);
			if (j > progress && flat(x, z, s) > LOOK) break;
			for (Other o : others) {
				if (!oncoming(o, h, y)) continue;
				if (flat(o.x(), o.z(), s) <= ON_ROUTE && Math.abs(o.y() - s.y()) <= 1.5) {
					met = o;
					break;
				}
			}
		}
		if (met == null) return follow(h, x, y, z, others);
		long side = WalkMap.NONE;
		for (int j = progress; j <= Math.min(n - 1, progress + 1) && side == WalkMap.NONE; j++) side = sideCell(map, route, j, h, others, blocked);
		if (side != WalkMap.NONE) return new Decision(Action.ASIDE, side, met.id());
		// no room beside the way here: the lower id goes on, the other waits where it is
		return met.id() < me ? new Decision(Action.WAIT, WalkMap.NONE, met.id()) : Decision.GO;
	}

	/** {@link Action#FOLLOW} when a walker going the same way is just ahead in the same lane, else GO. */
	private static Decision follow(double[] h, double x, double y, double z, List<Other> others) {
		for (Other o : others) {
			if (!o.walking() || o.hx() * h[0] + o.hz() * h[1] < 0.5 || Math.abs(o.y() - y) > 1.5) continue;
			double dx = o.x() - x, dz = o.z() - z;
			double along = dx * h[0] + dz * h[1], across = Math.abs(dz * h[0] - dx * h[1]);
			if (along > 0.2 && along < FOLLOW_GAP && across < 0.7) return new Decision(Action.FOLLOW, WalkMap.NONE, o.id());
		}
		return Decision.GO;
	}

	/** True when {@code o} has gone past a walker at (x, z) heading (hx, hz): behind it, or more than {@link #LOOK} and a bit away. */
	public static boolean passed(double x, double z, double hx, double hz, Other o) {
		double dx = o.x() - x, dz = o.z() - z;
		if (dx * dx + dz * dz > (LOOK + 1.5) * (LOOK + 1.5)) return true;
		return dx * hx + dz * hz < -0.5;
	}

	/** The way the route goes from cell {@code i} (towards the cell two on), as a unit vector; null at its last cell. */
	public static double[] heading(List<RoutePlanner.Step> route, int i) {
		int n = route.size();
		if (i >= n - 1) return null;
		RoutePlanner.Step a = route.get(i), b = route.get(Math.min(n - 1, i + 2));
		double dx = b.x() - a.x(), dz = b.z() - a.z();
		double len = Math.hypot(dx, dz);
		if (len == 0) {
			b = route.get(i + 1);
			dx = b.x() - a.x();
			dz = b.z() - a.z();
			len = Math.hypot(dx, dz);
		}
		return len == 0 ? null : new double[] {dx / len, dz / len};
	}

	/**
	 * True when route cell {@code i} has no room beside it: a door, a gate or a ladder, or a cell with no cell to step to on either side of
	 * the way that is dry, open and not blocked (a bridge or a path one wide over water or between walls).
	 */
	public static boolean narrow(WalkMap map, List<RoutePlanner.Step> route, int i, LongPredicate blocked) {
		RoutePlanner.Step s = route.get(i);
		Ground k = map.kind(s.x(), s.y(), s.z());
		if (k == Ground.DOOR || k == Ground.GATE || k == Ground.LADDER) return true;
		if (k == Ground.WATER) return false; // swimming: there is room
		int[] d = direction(route, i);
		if (d == null) return false;
		for (int side : new int[] {1, -1}) {
			if (besideCell(map, s, -d[1] * side, d[0] * side, blocked) != WalkMap.NONE) return false;
		}
		return true;
	}

	// ---- helpers

	private static boolean oncoming(Other o, double[] h, double y) {
		return o.walking() && o.hx() * h[0] + o.hz() * h[1] < OPPOSITE && Math.abs(o.y() - y) <= 1.5;
	}

	private static double flat(double x, double z, RoutePlanner.Step s) { return Math.hypot(x - (s.x() + 0.5), z - (s.z() + 0.5)); }

	private static boolean onStretch(List<RoutePlanner.Step> route, int ns, int ne, double x, double y, double z) {
		for (int i = ns; i <= ne; i++) {
			RoutePlanner.Step s = route.get(i);
			if (flat(x, z, s) <= ON_ROUTE && Math.abs(y - s.y()) <= 1.5) return true;
		}
		return false;
	}

	/** The step from route cell i-1 to i+1 (each -1, 0 or 1), or null where the route stands still there. */
	private static int[] direction(List<RoutePlanner.Step> route, int i) {
		int n = route.size();
		RoutePlanner.Step a = route.get(Math.max(0, i - 1)), b = route.get(Math.min(n - 1, i + 1));
		int dx = Integer.signum(b.x() - a.x()), dz = Integer.signum(b.z() - a.z());
		return dx == 0 && dz == 0 ? null : new int[] {dx, dz};
	}

	/** A dry, open cell beside route cell {@code s} at offset (ox, oz), stepped to from it, at its height or one up or down; else NONE. */
	private static long besideCell(WalkMap map, RoutePlanner.Step s, int ox, int oz, LongPredicate blocked) {
		int x = s.x() + ox, z = s.z() + oz;
		for (int dy : new int[] {0, 1, -1}) {
			int y = s.y() + dy;
			if (!map.isCell(x, y, z)) continue;
			Ground k = map.kind(x, y, z);
			if (k == Ground.WATER || k == Ground.CAVE || k == Ground.DOOR || k == Ground.GATE || k == Ground.LADDER) continue;
			long c = WalkMap.cell(x, y, z);
			if (blocked.test(c) || !map.canMove(s.x(), s.y(), s.z(), x, y, z)) continue;
			return c;
		}
		return WalkMap.NONE;
	}

	/**
	 * A free cell beside route cell {@code j} to step aside into: on the right of the heading first, then the left. Never a cell of the route
	 * itself near {@code j}, nor one another villager stands in.
	 */
	private static long sideCell(WalkMap map, List<RoutePlanner.Step> route, int j, double[] h, List<Other> others, LongPredicate blocked) {
		RoutePlanner.Step s = route.get(j);
		// the right of the heading (x east, z south: the right of east is south), as the nearest of the 8 directions
		int rx = (int) Math.round(-h[1]), rz = (int) Math.round(h[0]);
		for (int side : new int[] {1, -1}) {
			long c = besideCell(map, s, rx * side, rz * side, blocked);
			if (c == WalkMap.NONE || onRouteNear(route, j, c) || taken(c, others)) continue;
			return c;
		}
		return WalkMap.NONE;
	}

	/** The cell to wait in before a narrow stretch starting at route cell {@code ns}: beside the last cell before it; NONE to stay put. */
	private static long waitSpot(WalkMap map, List<RoutePlanner.Step> route, int progress, int ns, double[] h, List<Other> others, LongPredicate blocked) {
		int before = Math.max(progress, ns - 1);
		if (before >= ns) return WalkMap.NONE; // already at its start: stay put
		return sideCell(map, route, before, h, others, blocked);
	}

	private static boolean onRouteNear(List<RoutePlanner.Step> route, int j, long c) {
		for (int i = Math.max(0, j - 3); i < Math.min(route.size(), j + 4); i++) {
			RoutePlanner.Step s = route.get(i);
			if (WalkMap.cell(s.x(), s.y(), s.z()) == c) return true;
		}
		return false;
	}

	private static boolean taken(long c, List<Other> others) {
		double cx = Trail.unpackX(c) + 0.5, cz = Trail.unpackZ(c) + 0.5;
		int cy = Trail.unpackY(c);
		for (Other o : others) if (Math.hypot(o.x() - cx, o.z() - cz) <= TAKEN && Math.abs(o.y() - cy) <= 1.5) return true;
		return false;
	}
}
