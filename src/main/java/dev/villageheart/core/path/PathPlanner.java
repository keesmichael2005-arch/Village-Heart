package dev.villageheart.core.path;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Plans a hired villager's route over a grid of ground columns. A road, stairs or bridge column costs almost nothing, open ground
 * {@link Balance#ROUTE_COST_GROUND} (a thousand times as much), water {@link Balance#ROUTE_COST_WATER}. So any road within reach is taken, however
 * much longer it is than the straight line, a lake is crossed by a bridge when there is one, and with no road the route is the shortest distance
 * over the ground: a hill is climbed, not walked round. Nothing here is a hard rule except what cannot be walked at all: a blocked column, a step
 * up of more than one block, and a step down of more than {@link Balance#PATH_MAX_DROP}.
 * <p>
 * The vanilla pathfinder cannot do this: it searches at most 48 blocks around the walker and its cost has no sense of "a road". The route is
 * cut into legs ({@link Route#waypoints}) and the glue lets vanilla walk each short leg, on the surface, so a leg never goes down a cave.
 */
public final class PathPlanner {
	private PathPlanner() {}

	/** The columns of a route, start to goal, as (x, top block y, z). */
	public record Route(List<Pos> cells, int roadCells, double deviation) {
		/** A route is only worth the legs when it is not the straight line: it runs a stretch on a road, or bends away from it. */
		public boolean worthFollowing() {
			return roadCells >= Balance.ROUTE_MIN_ROAD || deviation >= Balance.ROUTE_DETOUR;
		}

		/** The columns between the two ends, about every {@code spacing} cells, none within half a spacing of the end. */
		public List<Pos> waypoints(int spacing) {
			List<Pos> out = new ArrayList<>();
			for (int i = spacing; i < cells.size() - 1 - spacing / 2; i += spacing) out.add(cells.get(i));
			return out;
		}
	}

	private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
	private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

	/**
	 * @param start where the walker stands: x, the y of the top block it stands on, z
	 * @param goal  where it is going, same convention (the ground by the target block)
	 * @return the cheapest route, or null when there is none: an end that no usable column is near, a box that is too big, or no way
	 *         through
	 */
	public static Route plan(RouteView view, Pos start, Pos goal) {
		int[] s = snap(view, start);
		int[] g = snap(view, goal);
		if (s == null || g == null) return null;
		int margin = Balance.ROUTE_MARGIN;
		int minX = Math.min(s[0], g[0]) - margin, maxX = Math.max(s[0], g[0]) + margin;
		int minZ = Math.min(s[1], g[1]) - margin, maxZ = Math.max(s[1], g[1]) + margin;
		int w = maxX - minX + 1, d = maxZ - minZ + 1;
		if (w > Balance.ROUTE_MAX_SIDE || d > Balance.ROUTE_MAX_SIDE) return null;
		Grid grid = new Grid(view, minX, minZ, w, d);
		int si = grid.index(s[0], s[1]), gi = grid.index(g[0], g[1]);
		if (si == gi) return null;
		int n = w * d;
		int[] cost = new int[n];
		Arrays.fill(cost, Integer.MAX_VALUE);
		int[] from = new int[n];
		Arrays.fill(from, -1);
		boolean[] closed = new boolean[n];
		PriorityQueue<Long> open = new PriorityQueue<>();
		cost[si] = 0;
		open.add(key(heuristic(si, gi, w), si));
		while (!open.isEmpty()) {
			int i = (int) (open.poll() & 0xFFFFFF);
			if (closed[i]) continue;
			closed[i] = true;
			if (i == gi) break;
			int x = minX + i % w, z = minZ + i / w;
			Terrain t = grid.terrain(i);
			int h = grid.height(i);
			for (int dir = 0; dir < 8; dir++) {
				int nx = x + DX[dir], nz = z + DZ[dir];
				if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) continue;
				int ni = grid.index(nx, nz);
				if (closed[ni]) continue;
				Terrain nt = grid.terrain(ni);
				if (nt == Terrain.BLOCKED) continue;
				int nh = grid.height(ni);
				if (!canStep(t, h, nt, nh)) continue;
				boolean diagonal = dir >= 4;
				if (diagonal && (!sideOpen(grid, t, h, grid.index(nx, z)) || !sideOpen(grid, t, h, grid.index(x, nz)))) continue;
				int base = nt == Terrain.ROAD ? Balance.ROUTE_COST_ROAD : nt == Terrain.WATER ? Balance.ROUTE_COST_WATER : Balance.ROUTE_COST_GROUND;
				int step = base * (diagonal ? 14 : 10);
				int next = cost[i] + step;
				if (next < cost[ni]) {
					cost[ni] = next;
					from[ni] = i;
					open.add(key(next + heuristic(ni, gi, w), ni));
				}
			}
		}
		if (cost[gi] == Integer.MAX_VALUE) return null;
		List<Pos> cells = new ArrayList<>();
		int road = 0;
		for (int c = gi; c != -1; c = from[c]) {
			cells.add(new Pos(minX + c % w, grid.height(c), minZ + c / w));
			if (grid.terrain(c) == Terrain.ROAD) road++;
		}
		Collections.reverse(cells);
		return new Route(cells, road, deviation(cells));
	}

	private static boolean sideOpen(Grid grid, Terrain t, int h, int i) {
		Terrain st = grid.terrain(i);
		return st != Terrain.BLOCKED && canStep(t, h, st, grid.height(i));
	}

	/** A step between two neighbouring columns. Water can be entered from anywhere that is not a long fall, and left by a short step up. */
	static boolean canStep(Terrain from, int fromH, Terrain to, int toH) {
		if (to == Terrain.WATER) return from == Terrain.WATER || toH - fromH >= -3;
		if (from == Terrain.WATER) return toH - fromH <= 2;
		int dh = toH - fromH;
		return dh <= 1 && dh >= -Balance.PATH_MAX_DROP;
	}

	/** The nearest column within the snap radius, on the same floor as {@code at}, that a route can use; null when there is none. */
	private static int[] snap(RouteView view, Pos at) {
		for (int r = 0; r <= Balance.ROUTE_SNAP_RADIUS; r++) {
			int[] best = null;
			long bestD = Long.MAX_VALUE;
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
				if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
				int x = at.x() + dx, z = at.z() + dz;
				if (view.terrain(x, z) == Terrain.BLOCKED) continue;
				if (Math.abs(view.height(x, z) - at.y()) > Balance.ROUTE_SNAP_DY) continue;
				long dist = (long) dx * dx + (long) dz * dz;
				if (dist < bestD) {
					bestD = dist;
					best = new int[] {x, z};
				}
			}
			if (best != null) return best;
		}
		return null;
	}

	/** Octile distance at the cheapest column cost: never more than the real cost, so the first route found is the cheapest. */
	private static int heuristic(int i, int gi, int w) {
		int dx = Math.abs(i % w - gi % w), dz = Math.abs(i / w - gi / w);
		return Balance.ROUTE_COST_ROAD * (10 * Math.max(dx, dz) + 4 * Math.min(dx, dz));
	}

	private static long key(int f, int index) { return ((long) f << 24) | index; }

	/** The most any cell lies from the straight line between the first and the last, in blocks. */
	private static double deviation(List<Pos> cells) {
		Pos a = cells.get(0), b = cells.get(cells.size() - 1);
		double len = Math.hypot(b.x() - a.x(), b.z() - a.z());
		if (len == 0) return 0;
		double max = 0;
		for (Pos p : cells) {
			double off = Math.abs((double) (p.x() - a.x()) * (b.z() - a.z()) - (double) (p.z() - a.z()) * (b.x() - a.x())) / len;
			if (off > max) max = off;
		}
		return max;
	}

	/** The box of columns, read from the view once each, when first asked. */
	private static final class Grid {
		private final RouteView view;
		private final int minX, minZ, w;
		private final Terrain[] terrain;
		private final int[] height;

		Grid(RouteView view, int minX, int minZ, int w, int d) {
			this.view = view;
			this.minX = minX;
			this.minZ = minZ;
			this.w = w;
			this.terrain = new Terrain[w * d];
			this.height = new int[w * d];
		}

		int index(int x, int z) { return (z - minZ) * w + (x - minX); }

		Terrain terrain(int i) {
			Terrain t = terrain[i];
			if (t == null) {
				int x = minX + i % w, z = minZ + i / w;
				t = view.terrain(x, z);
				terrain[i] = t;
				height[i] = t == Terrain.BLOCKED ? 0 : view.height(x, z);
			}
			return t;
		}

		int height(int i) {
			terrain(i);
			return height[i];
		}
	}
}
