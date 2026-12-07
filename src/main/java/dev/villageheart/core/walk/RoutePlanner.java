package dev.villageheart.core.walk;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongPredicate;

/**
 * The route planner: the cheapest way over the {@link WalkGrid} from where a walker stands to where it is going (A*). Each step pays the
 * price of the ground it lands on ({@link WalkCosts}) and a little for each block it climbs, so a road that connects always wins over
 * ground, however much longer, and water is walked only when there is no dry way. A step goes up or down at most one block (a drop of two
 * or more is never a step), and a diagonal step needs both sides open. The route stays on the map's surface, so it never goes through a
 * cave.
 *
 * <p>A start that is not on the surface (inside a building) starts from the open surface columns within {@link Balance#WALK_END_RADIUS}
 * at about its height; with none the walker is underground ({@link Status#UNDERGROUND}). A goal inside a building or below the surface
 * ends on the surface columns nearest it: the route ends just outside, and Minecraft's own walker does the last few blocks. Those few
 * blocks off the route are priced at {@link #OFF_ROUTE} times the ground price a block, dearer than walking there on the map, so the route
 * goes as near to the goal (to the door) as the map lets it, and leaves a building by the opening nearest the walker.
 *
 * <p>One planner reuses its buffers; it is not thread-safe. {@link #shared()} is one per thread.
 */
public final class RoutePlanner {
	public enum Status { FOUND, NO_ROUTE, UNDERGROUND }

	/** One column of a route: x, z and the walk height (feet y). */
	public record Step(int x, int y, int z) {}

	/** A plan: the steps from the start column to the end column (empty unless {@link Status#FOUND}). */
	public record Plan(Status status, List<Step> steps) {
		public boolean found() { return status == Status.FOUND; }
	}

	private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
	private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};
	/** The blocks between a goal (or start) off the surface and the route's end (or start) cost this many times the ground price each. */
	static final int OFF_ROUTE = 2;
	private static final ThreadLocal<RoutePlanner> SHARED = ThreadLocal.withInitial(RoutePlanner::new);

	public static RoutePlanner shared() { return SHARED.get(); }

	private int[] g = new int[0];
	private int[] parent = new int[0];
	private int[] stamp = new int[0];
	private int[] closed = new int[0];
	private int[] goalStamp = new int[0];
	private int[] goalExtra = new int[0];
	private short[] height = new short[0];
	private long[] heap = new long[1024];
	private int heapSize;
	private int gen;

	/**
	 * @param from    where the walker stands (feet block)
	 * @param to      where it is going (feet block)
	 * @param blocked columns to go round (packed with {@link BlockedSpots#column}); the start column never counts as blocked
	 */
	public Plan plan(WalkGrid grid, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked) {
		return plan(grid, fx, fy, fz, tx, ty, tz, costs, blocked, false);
	}

	/**
	 * Same, searched in the widest box ({@link Balance#WALK_PLAN_MAX_SIDE} a side round the two ends): the way round a wall or a lake
	 * that goes farther off than {@link Balance#WALK_PLAN_MARGIN}. A walk plans this when {@link #plan} found no route.
	 */
	public Plan planWide(WalkGrid grid, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked) {
		return plan(grid, fx, fy, fz, tx, ty, tz, costs, blocked, true);
	}

	/** The margin round the box of a route's two ends, {@code span} apart on one axis, that it is searched in. */
	public static int margin(int span, boolean wide) {
		int room = (Balance.WALK_PLAN_MAX_SIDE - span) / 2;
		return Math.max(8, wide ? Math.max(Balance.WALK_PLAN_MARGIN, room) : Math.min(Balance.WALK_PLAN_MARGIN, room));
	}

	private Plan plan(WalkGrid grid, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked, boolean wide) {
		int r = Balance.WALK_END_RADIUS;
		// ---- start seeds
		List<int[]> seeds = new ArrayList<>(); // x, z, y, cost
		Ground own = grid.kind(fx, fz);
		int ownY = grid.y(fx, fz);
		if (own.passable() && (ownY == WalkGrid.UNKNOWN_Y || Math.abs(ownY - fy) <= 1)) {
			seeds.add(new int[] {fx, fz, ownY == WalkGrid.UNKNOWN_Y ? fy : ownY, 0});
		} else {
			for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
				int x = fx + dx, z = fz + dz;
				if (dx * dx + dz * dz > r * r || !grid.kind(x, z).passable() || blocked.test(BlockedSpots.column(x, z))) continue;
				int y = grid.y(x, z);
				if (y == WalkGrid.UNKNOWN_Y || Math.abs(y - fy) > 2) continue;
				seeds.add(new int[] {x, z, y, offRoute(dx, dz, costs)});
			}
			if (seeds.isEmpty()) return new Plan(Status.UNDERGROUND, List.of());
		}
		// ---- goal columns
		List<int[]> goals = new ArrayList<>(); // x, z, extra
		Ground goalKind = grid.kind(tx, tz);
		int goalY = grid.y(tx, tz);
		if (goalKind.passable() && !blocked.test(BlockedSpots.column(tx, tz)) && (goalY == WalkGrid.UNKNOWN_Y || Math.abs(goalY - ty) <= 1)) {
			goals.add(new int[] {tx, tz, 0});
		} else {
			// first the open columns at about the goal's height (outside the building it is in), else any open surface column (below the surface)
			for (int pass = 0; pass < 2 && goals.isEmpty(); pass++) {
				for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
					int x = tx + dx, z = tz + dz;
					if (dx * dx + dz * dz > r * r || !grid.kind(x, z).passable() || blocked.test(BlockedSpots.column(x, z))) continue;
					int y = grid.y(x, z);
					if (pass == 0 && (y == WalkGrid.UNKNOWN_Y || Math.abs(y - ty) > 2)) continue;
					goals.add(new int[] {x, z, offRoute(dx, dz, costs)});
				}
			}
			if (goals.isEmpty()) return new Plan(Status.NO_ROUTE, List.of());
		}
		int goalRadius = goals.size() == 1 && goals.get(0)[2] == 0 ? 0 : r;
		// ---- search box
		int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (int[] s : seeds) {
			minX = Math.min(minX, s[0]); maxX = Math.max(maxX, s[0]);
			minZ = Math.min(minZ, s[1]); maxZ = Math.max(maxZ, s[1]);
		}
		for (int[] t : goals) {
			minX = Math.min(minX, t[0]); maxX = Math.max(maxX, t[0]);
			minZ = Math.min(minZ, t[1]); maxZ = Math.max(maxZ, t[1]);
		}
		int marginX = margin(maxX - minX, wide), marginZ = margin(maxZ - minZ, wide);
		minX -= marginX; maxX += marginX;
		minZ -= marginZ; maxZ += marginZ;
		int w = maxX - minX + 1, d = maxZ - minZ + 1;
		if ((long) w * d >= (1L << 24)) return new Plan(Status.NO_ROUTE, List.of()); // the heap packs a box index in 24 bits
		ensure(w * d);
		gen++;
		if (gen == Integer.MAX_VALUE) {
			java.util.Arrays.fill(stamp, 0);
			java.util.Arrays.fill(closed, 0);
			java.util.Arrays.fill(goalStamp, 0);
			gen = 1;
		}
		heapSize = 0;
		for (int[] t : goals) {
			int i = (t[1] - minZ) * w + (t[0] - minX);
			goalStamp[i] = gen;
			goalExtra[i] = t[2];
		}
		for (int[] s : seeds) {
			int i = (s[1] - minZ) * w + (s[0] - minX);
			if (stamp[i] == gen && g[i] <= s[3]) continue;
			stamp[i] = gen;
			g[i] = s[3];
			parent[i] = -1;
			height[i] = (short) s[2];
			push(s[3] + heuristic(s[0], s[1], tx, tz, goalRadius, costs), i);
		}
		// ---- A*
		int best = -1;
		long bestCost = Long.MAX_VALUE;
		int expanded = 0;
		while (heapSize > 0) {
			long top = pop();
			int i = (int) (top & 0xFFFFFF);
			long f = top >>> 24;
			if (f >= bestCost) break;
			if (closed[i] == gen) continue;
			closed[i] = gen;
			if (++expanded > Balance.WALK_PLAN_MAX_NODES) break;
			int x = minX + i % w, z = minZ + i / w;
			int cy = height[i];
			boolean fromUnknown = grid.y(x, z) == WalkGrid.UNKNOWN_Y;
			if (goalStamp[i] == gen) {
				long c = (long) g[i] + goalExtra[i];
				if (c < bestCost) {
					bestCost = c;
					best = i;
				}
				// the route ends at the goal itself; a column near a goal off the surface may lead on to one nearer it
				if (goalExtra[i] == 0) continue;
			}
			for (int dir = 0; dir < 8; dir++) {
				int nx = x + DX[dir], nz = z + DZ[dir];
				if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) continue;
				int ni = (nz - minZ) * w + (nx - minX);
				if (closed[ni] == gen) continue;
				int ny = stepTo(grid, nx, nz, cy, fromUnknown, blocked);
				if (ny == Integer.MIN_VALUE) continue;
				if (dir >= 4) {
					// no corner cutting: both sides of a diagonal step must be open at a reachable height
					if (stepTo(grid, x + DX[dir], z, cy, fromUnknown, blocked) == Integer.MIN_VALUE) continue;
					if (stepTo(grid, x, z + DZ[dir], cy, fromUnknown, blocked) == Integer.MIN_VALUE) continue;
					// a dry diagonal step never cuts past water: the walker's body clips the corner and falls in (a one-wide bridge)
					if (grid.kind(nx, nz) != Ground.WATER
							&& (grid.kind(x + DX[dir], z) == Ground.WATER || grid.kind(x, z + DZ[dir]) == Ground.WATER)) continue;
				}
				int climb = fromUnknown ? 0 : Math.max(0, ny - cy);
				int price = costs.price(grid.kind(nx, nz)) * (dir >= 4 ? 14 : 10) + climb * costs.climb() * 10;
				int ng = g[i] + price;
				if (stamp[ni] == gen && g[ni] <= ng) continue;
				stamp[ni] = gen;
				g[ni] = ng;
				parent[ni] = i;
				height[ni] = (short) ny;
				push(ng + heuristic(nx, nz, tx, tz, goalRadius, costs), ni);
			}
		}
		if (best < 0) return new Plan(Status.NO_ROUTE, List.of());
		List<Step> steps = new ArrayList<>();
		for (int i = best; i >= 0; i = parent[i]) steps.add(new Step(minX + i % w, height[i], minZ + i / w));
		Collections.reverse(steps);
		return new Plan(Status.FOUND, steps);
	}

	/**
	 * The points a route is walked to, one about every {@code hopBlocks} steps, and always its last step. Each is walked to by Minecraft's
	 * own walker, so its search range never decides the route.
	 */
	public static List<Step> hops(List<Step> route, int hopBlocks) {
		List<Step> out = new ArrayList<>();
		for (int i : hopIndices(route.size(), hopBlocks)) out.add(route.get(i));
		return out;
	}

	/** The indices into a route of {@code size} steps of its hop points ({@link #hops}). */
	public static int[] hopIndices(int size, int hopBlocks) {
		if (size <= 0) return new int[0];
		int step = Math.max(1, hopBlocks);
		int n = (size - 2) / step + 1;
		if (size == 1) n = 1;
		int[] out = new int[n];
		int k = 0;
		for (int i = step; i < size - 1 && k < n - 1; i += step) out[k++] = i;
		out[k++] = size - 1;
		return k == n ? out : java.util.Arrays.copyOf(out, k);
	}

	/**
	 * The walk height after a step onto {@code (x, z)} from height {@code fromY}, or {@link Integer#MIN_VALUE} when it is no step. A step
	 * to or from a column of unknown height ({@code fromUnknown}: its chunk is not loaded) is always allowed.
	 */
	private static int stepTo(WalkGrid grid, int x, int z, int fromY, boolean fromUnknown, LongPredicate blocked) {
		if (!grid.kind(x, z).passable() || blocked.test(BlockedSpots.column(x, z))) return Integer.MIN_VALUE;
		int y = grid.y(x, z);
		if (y == WalkGrid.UNKNOWN_Y) return fromY;
		if (fromUnknown) return y;
		int dy = y - fromY;
		if (dy > 1 || -dy > Balance.PATH_MAX_DROP) return Integer.MIN_VALUE;
		return y;
	}

	/** The price of the blocks walked off the route between a column {@code (dx, dz)} away and the goal (or start) off the surface. */
	private static int offRoute(int dx, int dz, WalkCosts costs) {
		return (int) Math.round(Math.sqrt(dx * dx + dz * dz) * 10 * costs.ground() * OFF_ROUTE);
	}

	private static int heuristic(int x, int z, int tx, int tz, int goalRadius, WalkCosts costs) {
		int dx = Math.abs(x - tx), dz = Math.abs(z - tz);
		int oct = 10 * Math.max(dx, dz) + 4 * Math.min(dx, dz);
		return Math.max(0, oct - 14 * goalRadius) * costs.cheapest();
	}

	private void ensure(int n) {
		if (g.length >= n) return;
		int cap = Math.max(n, g.length * 2);
		g = new int[cap];
		parent = new int[cap];
		stamp = new int[cap];
		closed = new int[cap];
		goalStamp = new int[cap];
		goalExtra = new int[cap];
		height = new short[cap];
	}

	private void push(long f, int i) {
		if (heapSize == heap.length) heap = java.util.Arrays.copyOf(heap, heap.length * 2);
		long v = (f << 24) | i;
		int k = heapSize++;
		while (k > 0) {
			int p = (k - 1) >>> 1;
			if (heap[p] <= v) break;
			heap[k] = heap[p];
			k = p;
		}
		heap[k] = v;
	}

	private long pop() {
		long top = heap[0];
		long last = heap[--heapSize];
		int k = 0;
		while (true) {
			int c = 2 * k + 1;
			if (c >= heapSize) break;
			if (c + 1 < heapSize && heap[c + 1] < heap[c]) c++;
			if (heap[c] >= last) break;
			heap[k] = heap[c];
			k = c;
		}
		if (heapSize > 0) heap[k] = last;
		return top;
	}
}
