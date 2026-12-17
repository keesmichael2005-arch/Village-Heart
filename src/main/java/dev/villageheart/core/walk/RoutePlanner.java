package dev.villageheart.core.walk;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;

/**
 * The route planner: the cheapest way over the 3D {@link WalkMap} from the cell a walker stands in to the target (A*). Each move pays the
 * price of the cell it lands in ({@link WalkCosts}) and a little for each block it climbs, so a road that connects always wins over
 * ground, however much longer, and water is swum only when there is no dry way. On a road or bridge two or more wide a level step pays a
 * little more the farther it is from the walker's own line across the way ({@link WalkCosts#offLine}), so walkers spread over the width. The moves are {@link MoveRules}: steps of at most one block
 * up, drops of less than two, doors and gates walked through, ladders climbed.
 *
 * <p>The route ends at the target itself when the target is a cell (never on top of the target block, nor on a floor inside it: a
 * workstation, a chest or a bed is reached beside it, and stood on only when nothing beside it is free); else at a cell beside it at its
 * height (beside a bed or a workstation),
 * else at the nearest cell within {@link Balance#WALK_END_RADIUS} across (a goal below the map: the mine). The few blocks between such an end and the target are priced at
 * {@link #OFF_ROUTE} times the ground price a block. A target on a deck ends on the deck, never under it. A target in the water ends on
 * the shore beside it when there is one.
 *
 * <p>A dry way on the surface is searched first: no move from a dry cell into water or a cave ({@link Ground#dear}). Only when there is
 * none is everything searched at its price (water dear, a cave dearer still), so a walker swims only when there is no dry way and never
 * takes a short cut through a cave (Kees). A walker that starts in the water may swim on through water to get out, and one that starts
 * in a cave may walk on through the cave; neither goes from one into the other on the dry way.
 *
 * <p>Planned coarse first: the cells connected within each chunk and priced alike (road, ground, water) form regions. When the regions do
 * not connect the two ends at all, there is no route and no detailed search is made. For a long route the cheapest way over the regions
 * (a road region is cheap, a water region dear) picks a corridor of chunks, the chunks it crosses and those around them; the detailed
 * search keeps to it, and searches the whole box only when the corridor has no way.
 *
 * <p>One planner reuses its buffers; it is not thread-safe. {@link #shared()} is one per thread.
 */
public final class RoutePlanner {
	public enum Status { FOUND, NO_ROUTE, UNDERGROUND }

	/** One cell of a route: its feet block. */
	public record Step(int x, int y, int z) {}

	/**
	 * A plan: the cells from the start to the end (empty unless {@link Status#FOUND}).
	 *
	 * @param surface the route is the dry way on the surface (it enters no water and no cave); false when there was none in the box
	 */
	public record Plan(Status status, List<Step> steps, boolean surface) {
		public Plan(Status status, List<Step> steps) { this(status, steps, false); }

		public boolean found() { return status == Status.FOUND; }
	}

	/** The blocks between a goal off the map and the route's end cost this many times the ground price each. */
	static final int OFF_ROUTE = 2;
	/** Two ends farther apart than this (on either axis) are a long route: its detailed search keeps to a corridor. */
	static final int LONG_ROUTE = 96;
	private static final Ground[] KINDS = Ground.values();
	private static final ThreadLocal<RoutePlanner> SHARED = ThreadLocal.withInitial(RoutePlanner::new);

	public static RoutePlanner shared() { return SHARED.get(); }

	// detailed search buffers (by global cell index)
	private int[] g = new int[0];
	private int[] parent = new int[0];
	private int[] stamp = new int[0];
	private int[] closed = new int[0];
	private int[] goalStamp = new int[0];
	private int[] goalExtra = new int[0];
	private long[] heap = new long[1024];
	private int heapSize;
	private int gen;
	/** Cells looked at by the last plan (tests read it). */
	private int lastExpanded;
	/** Whether a detailed search of the last plan stopped at {@link Balance#WALK_PLAN_MAX_NODES}. */
	private boolean lastCapped;

	public int lastExpanded() { return lastExpanded; }

	/** True when a detailed search of the last plan stopped at the node limit (the walk log reports it). */
	public boolean lastCapped() { return lastCapped; }

	/**
	 * @param from    where the walker stands (feet block)
	 * @param to      where it is going (feet block)
	 * @param blocked cells to go round (packed with {@link WalkMap#cell}); the start cell never counts as blocked
	 */
	public Plan plan(WalkMap map, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked) {
		return plan(map, fx, fy, fz, tx, ty, tz, costs, blocked, false);
	}

	/**
	 * Same, searched in the widest box ({@link Balance#WALK_PLAN_MAX_SIDE} a side round the two ends): the way round a wall or a lake
	 * that goes farther off than {@link Balance#WALK_PLAN_MARGIN}. A walk plans this when {@link #plan} found no route.
	 */
	public Plan planWide(WalkMap map, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked) {
		return plan(map, fx, fy, fz, tx, ty, tz, costs, blocked, true);
	}

	/** Two ends farther apart than {@link Balance#WALK_PLAN_MAX_SPAN} on either axis: no route is planned between them. */
	public static boolean tooFar(int fx, int fz, int tx, int tz) {
		return Math.abs((long) tx - fx) > Balance.WALK_PLAN_MAX_SPAN || Math.abs((long) tz - fz) > Balance.WALK_PLAN_MAX_SPAN;
	}

	/** The margin round the box of a route's two ends, {@code span} apart on one axis, that it is searched in. */
	public static int margin(int span, boolean wide) {
		int room = (Balance.WALK_PLAN_MAX_SIDE - span) / 2;
		return Math.max(8, wide ? Math.max(Balance.WALK_PLAN_MARGIN, room) : Math.min(Balance.WALK_PLAN_MARGIN, room));
	}

	// ---- the box of pieces a plan searches

	private static final class Box implements MoveRules.Pieces {
		int pcx0, pcz0, pw, pd;
		WalkPiece[] pieces;
		int[] base;
		int total;

		@Override
		public WalkPiece at(int cx, int cz) {
			int i = cx - pcx0, j = cz - pcz0;
			if (i < 0 || j < 0 || i >= pw || j >= pd) return null;
			return pieces[j * pw + i];
		}

		int slot(int cx, int cz) {
			int i = cx - pcx0, j = cz - pcz0;
			return i < 0 || j < 0 || i >= pw || j >= pd ? -1 : j * pw + i;
		}

		/** The slot whose cells hold global index {@code gi}. */
		int slotOf(int gi) {
			int lo = 0, hi = pieces.length - 1;
			while (lo < hi) {
				int mid = (lo + hi + 1) >>> 1;
				if (base[mid] <= gi) lo = mid;
				else hi = mid - 1;
			}
			// several empty slots share a base: the one holding cells is the last of them with base <= gi
			while (lo + 1 < pieces.length && base[lo + 1] <= gi) lo++;
			return lo;
		}
	}

	private Plan plan(WalkMap map, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked, boolean wide) {
		lastExpanded = 0;
		lastCapped = false;
		if (tooFar(fx, fz, tx, tz)) return new Plan(Status.NO_ROUTE, List.of()); // never a box of millions of chunks
		long start = map.standCell(fx, fy, fz);
		if (start == WalkMap.NONE) return new Plan(Status.UNDERGROUND, List.of());
		int sx = Trail.unpackX(start), sy = Trail.unpackY(start), sz = Trail.unpackZ(start);
		// ---- goal cells: x, y, z, extra
		List<int[]> goals = goals(map, tx, ty, tz, costs, blocked);
		if (goals.isEmpty()) return new Plan(Status.NO_ROUTE, List.of());
		int goalRadius = 0;
		for (int[] t : goals) goalRadius = Math.max(goalRadius, Math.max(Math.abs(t[0] - tx), Math.abs(t[2] - tz)));
		// ---- search box
		int minX = sx, maxX = sx, minZ = sz, maxZ = sz;
		for (int[] t : goals) {
			minX = Math.min(minX, t[0]);
			maxX = Math.max(maxX, t[0]);
			minZ = Math.min(minZ, t[2]);
			maxZ = Math.max(maxZ, t[2]);
		}
		int marginX = margin(maxX - minX, wide), marginZ = margin(maxZ - minZ, wide);
		minX -= marginX;
		maxX += marginX;
		minZ -= marginZ;
		maxZ += marginZ;
		Box box = box(map, minX >> 4, minZ >> 4, maxX >> 4, maxZ >> 4);
		if (box.total >= (1 << 24)) return new Plan(Status.NO_ROUTE, List.of()); // the heap packs a cell index in 24 bits
		// ---- coarse: regions
		boolean longRoute = Math.max(Math.abs(tx - sx), Math.abs(tz - sz)) > LONG_ROUTE;
		// a dry way on the surface first: no move from a dry cell into water or a cave; only when there is none, everything at its price
		Plan dry = search(box, sx, sy, sz, tx, tz, goals, goalRadius, costs, blocked, longRoute, true, minX, minZ, maxX, maxZ);
		if (dry.found()) return dry;
		return search(box, sx, sy, sz, tx, tz, goals, goalRadius, costs, blocked, longRoute, false, minX, minZ, maxX, maxZ);
	}

	/** The coarse corridor, then the detailed search (in the whole box when the corridor has no way). */
	private Plan search(Box box, int sx, int sy, int sz, int tx, int tz, List<int[]> goals, int goalRadius, WalkCosts costs, LongPredicate blocked,
			boolean longRoute, boolean surface, int minX, int minZ, int maxX, int maxZ) {
		boolean[] corridor = corridor(box, sx, sy, sz, goals, costs, longRoute, surface);
		if (corridor == null) return new Plan(Status.NO_ROUTE, List.of());
		Plan p = detail(box, sx, sy, sz, tx, tz, goals, goalRadius, costs, blocked, corridor, surface, minX, minZ, maxX, maxZ);
		if (p.found()) return p;
		boolean all = true;
		for (boolean b : corridor) all &= b;
		if (all) return p;
		Arrays.fill(corridor, true);
		return detail(box, sx, sy, sz, tx, tz, goals, goalRadius, costs, blocked, corridor, surface, minX, minZ, maxX, maxZ);
	}

	/**
	 * The cells a route to (tx, ty, tz) may end in, each with the price of the blocks left to the target. A target in the water also ends
	 * on dry cells beside it (the shore), which win: the walk is not sent into the water for the last block.
	 */
	static List<int[]> goals(WalkMap map, int tx, int ty, int tz, WalkCosts costs, LongPredicate blocked) {
		List<int[]> goals = new ArrayList<>();
		int[] onTheBlock = null;
		for (int dy : new int[] {0, 1, -1}) {
			if (!map.isCell(tx, ty + dy, tz) || blocked.test(WalkMap.cell(tx, ty + dy, tz))) continue;
			if (dy == 1 || (dy == 0 && map.floor(tx, ty, tz) > 0)) {
				// the target is a block to stand beside, not on (a workstation, a chest, a bed): on it only when nothing beside is free
				if (onTheBlock == null) onTheBlock = new int[] {tx, ty + dy, tz, 10 * costs.ground() * OFF_ROUTE * 4};
				continue;
			}
			goals.add(new int[] {tx, ty + dy, tz, 0});
			if (map.kind(tx, ty + dy, tz) != Ground.WATER) return goals;
			break;
		}
		// beside the target at its height (a bed, a workstation, a chest)
		for (int dz = -2; dz <= 2; dz++) for (int dx = -2; dx <= 2; dx++) {
			if (dx * dx + dz * dz > 6) continue;
			for (int y : map.cellsAt(tx + dx, tz + dz)) {
				int dy = y - ty;
				if (Math.abs(dy) > 1 || (dx == 0 && dz == 0) || blocked.test(WalkMap.cell(tx + dx, y, tz + dz))) continue;
				goals.add(new int[] {tx + dx, y, tz + dz, offRoute(dx, dy, dz, costs)});
			}
		}
		if (!goals.isEmpty()) return goals;
		if (onTheBlock != null) {
			goals.add(onTheBlock);
			return goals;
		}
		// off the map (in a block, below the map's band): the nearest cells, nearest in height first
		int r = Balance.WALK_END_RADIUS;
		for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
			if (dx * dx + dz * dz > r * r) continue;
			for (int y : map.cellsAt(tx + dx, tz + dz)) {
				int dy = y - ty;
				if (blocked.test(WalkMap.cell(tx + dx, y, tz + dz))) continue;
				goals.add(new int[] {tx + dx, y, tz + dz, offRoute(dx, 0, dz, costs) + Math.abs(dy) * 10 * costs.ground()});
			}
		}
		return goals;
	}

	private static int offRoute(int dx, int dy, int dz, WalkCosts costs) {
		return (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz) * 10 * costs.ground() * OFF_ROUTE);
	}

	private static Box box(WalkMap map, int pcx0, int pcz0, int pcx1, int pcz1) {
		Box b = new Box();
		b.pcx0 = pcx0;
		b.pcz0 = pcz0;
		b.pw = pcx1 - pcx0 + 1;
		b.pd = pcz1 - pcz0 + 1;
		b.pieces = new WalkPiece[b.pw * b.pd];
		b.base = new int[b.pieces.length];
		int total = 0;
		for (int j = 0; j < b.pd; j++) for (int i = 0; i < b.pw; i++) {
			int s = j * b.pw + i;
			b.pieces[s] = map.at(pcx0 + i, pcz0 + j);
			b.base[s] = total;
			if (b.pieces[s] != null) total += b.pieces[s].cellCount();
		}
		b.total = total;
		return b;
	}

	// ---- coarse level

	/**
	 * The chunks (box slots) the detailed search keeps to: for a long route, those of the regions on the cheapest way over the regions and
	 * the chunks around them; for a short one, all. Null when the regions do not connect the start to any goal.
	 */
	private static boolean[] corridor(Box box, int sx, int sy, int sz, List<int[]> goals, WalkCosts costs, boolean longRoute, boolean surface) {
		int n = box.pieces.length;
		int[] rbase = new int[n + 1];
		for (int s = 0; s < n; s++) rbase[s + 1] = rbase[s] + (box.pieces[s] == null ? 0 : box.pieces[s].regionCount);
		int regions = rbase[n];
		// edges, both ways
		int[] ef = new int[64], et = new int[64];
		int edges = 0;
		for (int s = 0; s < n; s++) {
			WalkPiece p = box.pieces[s];
			if (p == null) continue;
			for (int i = 0; i < p.innerLinks.length; i += 2) {
				if (edges + 2 > ef.length) {
					ef = Arrays.copyOf(ef, ef.length * 2);
					et = Arrays.copyOf(et, et.length * 2);
				}
				int a = rbase[s] + p.innerLinks[i], b = rbase[s] + p.innerLinks[i + 1];
				ef[edges] = a;
				et[edges++] = b;
				ef[edges] = b;
				et[edges++] = a;
			}
			int[] links = links(box, p);
			for (int i = 0; i < links.length; i += 3) {
				WalkPiece q = neighbour(box, p, links[i]);
				if (q == null) continue;
				int qs = box.slot(q.cx, q.cz);
				int a = rbase[s] + links[i + 1], b = rbase[qs] + links[i + 2];
				if (edges + 2 > ef.length) {
					ef = Arrays.copyOf(ef, ef.length * 2);
					et = Arrays.copyOf(et, et.length * 2);
				}
				ef[edges] = a;
				et[edges++] = b;
				ef[edges] = b;
				et[edges++] = a;
			}
		}
		int[] off = new int[regions + 1];
		for (int e = 0; e < edges; e++) off[ef[e] + 1]++;
		for (int r = 0; r < regions; r++) off[r + 1] += off[r];
		int[] adj = new int[edges];
		int[] fill = Arrays.copyOf(off, regions);
		for (int e = 0; e < edges; e++) adj[fill[ef[e]]++] = et[e];
		// region of each end
		int startRegion = regionOf(box, rbase, sx, sy, sz);
		if (startRegion < 0) return null;
		boolean[] goal = new boolean[regions];
		boolean any = false;
		for (int[] t : goals) {
			int r = regionOf(box, rbase, t[0], t[1], t[2]);
			if (r >= 0) {
				goal[r] = true;
				any = true;
			}
		}
		if (!any) return null;
		// price of entering each region: a chunk of road, ground, water or cave
		int[] price = new int[regions];
		boolean[] dear = new boolean[regions];
		byte[] cls = new byte[regions];
		for (int sl = 0; sl < n; sl++) {
			WalkPiece p = box.pieces[sl];
			if (p == null) continue;
			for (int r = 0; r < p.regionCount; r++) {
				int unit = switch (p.regionClass[r]) {
					case 0 -> costs.road();
					case 1 -> costs.ground();
					case 2 -> costs.water();
					default -> costs.cave();
				};
				price[rbase[sl] + r] = 16 * 10 * unit;
				dear[rbase[sl] + r] = WalkMap.dearClass(p.regionClass[r]);
				cls[rbase[sl] + r] = p.regionClass[r];
			}
		}
		// the cheapest way over the regions
		long[] dist = new long[regions];
		int[] from = new int[regions];
		Arrays.fill(dist, Long.MAX_VALUE);
		dist[startRegion] = 0;
		from[startRegion] = -1;
		java.util.PriorityQueue<long[]> q = new java.util.PriorityQueue<>((x, y) -> Long.compare(x[0], y[0]));
		q.add(new long[] {0, startRegion});
		int found = -1;
		while (!q.isEmpty()) {
			long[] top = q.poll();
			int r = (int) top[1];
			if (top[0] > dist[r]) continue;
			if (goal[r]) {
				found = r;
				break;
			}
			for (int e = off[r]; e < off[r + 1]; e++) {
				int t = adj[e];
				if (surface && dear[t] && cls[t] != cls[r]) continue; // the dry way never goes into water or a cave, only on through it
				long nd = dist[r] + price[t];
				if (nd < dist[t]) {
					dist[t] = nd;
					from[t] = r;
					q.add(new long[] {nd, t});
				}
			}
		}
		if (found < 0) return null;
		boolean[] keep = new boolean[n];
		if (!longRoute) {
			Arrays.fill(keep, true);
			return keep;
		}
		for (int r = found; r >= 0; r = from[r]) {
			int sl = slotOfRegion(rbase, r);
			int i = sl % box.pw, j = sl / box.pw;
			for (int dj = -1; dj <= 1; dj++) for (int di = -1; di <= 1; di++) {
				int ii = i + di, jj = j + dj;
				if (ii >= 0 && jj >= 0 && ii < box.pw && jj < box.pd) keep[jj * box.pw + ii] = true;
			}
		}
		return keep;
	}

	private static int slotOfRegion(int[] rbase, int r) {
		int lo = 0, hi = rbase.length - 2;
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			if (rbase[mid] <= r) lo = mid;
			else hi = mid - 1;
		}
		while (lo + 1 < rbase.length - 1 && rbase[lo + 1] <= r) lo++;
		return lo;
	}

	private static int regionOf(Box box, int[] rbase, int x, int y, int z) {
		int s = box.slot(x >> 4, z >> 4);
		if (s < 0 || box.pieces[s] == null) return -1;
		int k = box.pieces[s].find(x, y, z);
		return k < 0 ? -1 : rbase[s] + box.pieces[s].region[k];
	}

	/** Direction codes of a piece's links: east, south, south-east, south-west. */
	private static final int[] LDX = {1, 0, 1, -1}, LDZ = {0, 1, 1, 1};

	private static WalkPiece neighbour(MoveRules.Pieces pieces, WalkPiece p, int dir) { return pieces.at(p.cx + LDX[dir], p.cz + LDZ[dir]); }

	/** The links (dir, own region, neighbour's region) from a piece to its east, south, south-east and south-west neighbours, cached. */
	private static int[] links(MoveRules.Pieces pieces, WalkPiece p) {
		long stamp = p.version;
		for (int d = 0; d < 4; d++) {
			WalkPiece q = neighbour(pieces, p, d);
			stamp = Math.max(stamp, q == null ? 0 : q.version);
		}
		if (p.links != null && p.linksStamp == stamp) return p.links;
		Set<Long> seen = new HashSet<>();
		int[] out = new int[0];
		int n = 0;
		int x0 = p.cx * 16, z0 = p.cz * 16;
		for (int d = 0; d < 4; d++) {
			WalkPiece q = neighbour(pieces, p, d);
			if (q == null) continue;
			for (int i = 0; i < 16; i++) {
				int ax, az;
				if (d == 0) {
					ax = x0 + 15;
					az = z0 + i;
				} else if (d == 1) {
					ax = x0 + i;
					az = z0 + 15;
				} else if (d == 2) {
					if (i > 0) break;
					ax = x0 + 15;
					az = z0 + 15;
				} else {
					if (i > 0) break;
					ax = x0;
					az = z0 + 15;
				}
				for (int off = -1; off <= 1; off++) {
					int bx, bz;
					if (d == 0) {
						bx = ax + 1;
						bz = az + off;
					} else if (d == 1) {
						bx = ax + off;
						bz = az + 1;
					} else {
						if (off != 0) continue;
						bx = ax + LDX[d];
						bz = az + 1;
					}
					if ((bx >> 4) != q.cx || (bz >> 4) != q.cz) continue;
					int ca = WalkPiece.column(ax, az), cb = WalkPiece.column(bx, bz);
					for (int ka = p.colStart[ca]; ka < p.colStart[ca + 1]; ka++) {
						for (int kb = q.colStart[cb]; kb < q.colStart[cb + 1]; kb++) {
							if (Math.abs(p.y[ka] - q.y[kb]) > 2) continue;
							if (!MoveRules.step(pieces, p, ka, ax, az, q, kb, bx, bz) && !MoveRules.step(pieces, q, kb, bx, bz, p, ka, ax, az)) continue;
							long key = ((long) d << 40) | ((long) p.region[ka] << 20) | q.region[kb];
							if (!seen.add(key)) continue;
							if (n + 3 > out.length) out = Arrays.copyOf(out, Math.max(12, out.length * 2));
							out[n++] = d;
							out[n++] = p.region[ka];
							out[n++] = q.region[kb];
						}
					}
				}
			}
		}
		p.links = Arrays.copyOf(out, n);
		p.linksStamp = stamp;
		return p.links;
	}

	// ---- detailed level

	/**
	 * @param surface the dry way on the surface: no move into water or a cave from anything else (a walker already in the water, or in a
	 *                cave, may move on through more of the same, to get out)
	 */
	private Plan detail(Box box, int sx, int sy, int sz, int tx, int tz, List<int[]> goals, int goalRadius, WalkCosts costs, LongPredicate blocked,
			boolean[] corridor, boolean surface, int minX, int minZ, int maxX, int maxZ) {
		ensure(box.total);
		gen++;
		if (gen == Integer.MAX_VALUE) {
			Arrays.fill(stamp, 0);
			Arrays.fill(closed, 0);
			Arrays.fill(goalStamp, 0);
			gen = 1;
		}
		heapSize = 0;
		for (int[] t : goals) {
			int gi = index(box, t[0], t[1], t[2]);
			if (gi < 0) continue;
			if (goalStamp[gi] == gen && goalExtra[gi] <= t[3]) continue;
			goalStamp[gi] = gen;
			goalExtra[gi] = t[3];
		}
		int si = index(box, sx, sy, sz);
		if (si < 0) return new Plan(Status.NO_ROUTE, List.of());
		stamp[si] = gen;
		g[si] = 0;
		parent[si] = -1;
		push(heuristic(sx, sz, tx, tz, goalRadius, costs), si);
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
			if (++expanded > Balance.WALK_PLAN_MAX_NODES) {
				lastCapped = true;
				break;
			}
			if (goalStamp[i] == gen) {
				long c = (long) g[i] + goalExtra[i];
				if (c < bestCost) {
					bestCost = c;
					best = i;
				}
				if (goalExtra[i] == 0) continue;
			}
			int slot = box.slotOf(i);
			WalkPiece pa = box.pieces[slot];
			int ka = i - box.base[slot];
			int ca = WalkMap.colOf(pa, ka);
			int ax = pa.cx * 16 + (ca & 15), az = pa.cz * 16 + (ca >> 4);
			int ay = pa.y[ka];
			Ground ak = KINDS[pa.kind[ka]];
			for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
				int bx = ax + dx, bz = az + dz;
				if (bx < minX || bx > maxX || bz < minZ || bz > maxZ) continue;
				boolean climb = dx == 0 && dz == 0;
				int bs = climb ? slot : box.slot(bx >> 4, bz >> 4);
				if (bs < 0 || !corridor[bs]) continue;
				WalkPiece pb = box.pieces[bs];
				if (pb == null) continue;
				int cb = WalkPiece.column(bx, bz);
				for (int kb = pb.colStart[cb]; kb < pb.colStart[cb + 1]; kb++) {
					int by = pb.y[kb];
					int dy = by - ay;
					if (dy < -2 || dy > 1) continue;
					int ni = box.base[bs] + kb;
					if (closed[ni] == gen) continue;
					if (climb ? !MoveRules.climb(pa, ka, kb) : !MoveRules.step(box, pa, ka, ax, az, pb, kb, bx, bz)) continue;
					Ground bk = KINDS[pb.kind[kb]];
					// the dry way: into water or a cave only on from more of the same (a walker that starts in it gets out)
					if (surface && bk.dear() && bk != ak) continue;
					if (blocked.test(WalkMap.cell(bx, by, bz))) continue;
					int rise = pb.stand(kb) - pa.stand(ka);
					int unit = costs.price(bk);
					int price = unit * (climb ? 10 : dx != 0 && dz != 0 ? 14 : 10) + (rise > 0 ? (rise * costs.climb() * 10 + 15) / 16 : 0);
					if (!climb && bk.isRoad()) {
						price += costs.preference(bx, bz);
						if (costs.lane() > 0 && rise == 0) {
							// the walker's own line across a way two or more wide: x east, z south, the right of a step (dx, dz) is (-dz, dx)
							int left = across(box, pb, kb, bx, bz, dz, -dx), right = across(box, pb, kb, bx, bz, -dz, dx);
							if (left + right > 0) price += costs.offLine(left, right, bx, bz);
						}
					}
					int ng = g[i] + price;
					if (stamp[ni] == gen && g[ni] <= ng) continue;
					stamp[ni] = gen;
					g[ni] = ng;
					parent[ni] = i;
					push(ng + heuristic(bx, bz, tx, tz, goalRadius, costs), ni);
				}
			}
		}
		lastExpanded += expanded;
		if (best < 0) return new Plan(Status.NO_ROUTE, List.of());
		List<Step> steps = new ArrayList<>();
		for (int i = best; i >= 0; i = parent[i]) {
			int slot = box.slotOf(i);
			WalkPiece p = box.pieces[slot];
			int k = i - box.base[slot];
			int c = WalkMap.colOf(p, k);
			steps.add(new Step(p.cx * 16 + (c & 15), p.y[k], p.cz * 16 + (c >> 4)));
		}
		Collections.reverse(steps);
		return new Plan(Status.FOUND, steps, surface);
	}

	/**
	 * How many cells of the way lie beside the cell {@code kb} of {@code pb} at (bx, bz) in direction (sx, sz), up to
	 * {@link WalkCosts#LINE_CAP}: cells of the same kind (road or bridge) at the same stand height, each stepped to from the one before. A
	 * cell of another kind or height (the grass beside a road, a raised strip, water) ends the way.
	 */
	private static int across(Box box, WalkPiece pb, int kb, int bx, int bz, int sx, int sz) {
		int n = 0;
		WalkPiece p = pb;
		int k = kb, x = bx, z = bz;
		int y = pb.y[kb], stand = pb.stand(kb);
		byte kind = pb.kind[kb];
		while (n < WalkCosts.LINE_CAP) {
			int nx = x + sx, nz = z + sz;
			WalkPiece q = (nx >> 4) == p.cx && (nz >> 4) == p.cz ? p : box.at(nx >> 4, nz >> 4);
			if (q == null) break;
			int kq = q.find(nx, y, nz);
			if (kq < 0 || q.kind[kq] != kind || q.stand(kq) != stand || !MoveRules.step(box, p, k, x, z, q, kq, nx, nz)) break;
			p = q;
			k = kq;
			x = nx;
			z = nz;
			n++;
		}
		return n;
	}

	private static int index(Box box, int x, int y, int z) {
		int s = box.slot(x >> 4, z >> 4);
		if (s < 0 || box.pieces[s] == null) return -1;
		int k = box.pieces[s].find(x, y, z);
		return k < 0 ? -1 : box.base[s] + k;
	}

	/**
	 * The points a route is walked to, one about every {@code hopBlocks} steps, and always its last step.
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
		return k == n ? out : Arrays.copyOf(out, k);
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
		gen = 0;
	}

	private void push(long f, int i) {
		if (heapSize == heap.length) heap = Arrays.copyOf(heap, heap.length * 2);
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
