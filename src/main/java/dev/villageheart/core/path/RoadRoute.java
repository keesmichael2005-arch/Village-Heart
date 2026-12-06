package dev.villageheart.core.path;

import dev.villageheart.core.room.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * The road rule for a hired walk: roads lead where a villager needs to go. If a road, stairs or bridge column is within {@code reach}
 * blocks of where the walker is, and one is within reach of where it is going, and they belong to the same connected road, the walk
 * goes to the near end, follows the road, and leaves it at the far end. The road itself is free, so the shortest way along it wins.
 * Nothing else is looked at: no terrain, no water, no hills. With no such road the walk is left to the vanilla pathfinder.
 * Road columns are the packed (x, z) keys of {@link PathRibbon#pack}.
 */
public final class RoadRoute {
	private RoadRoute() {}

	private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
	private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

	/**
	 * @return the road columns from the one nearest the start to the one nearest the goal (y is 0), or empty when no road is worth taking:
	 *         none within {@code reach} of both ends on one connected road, or the walk off the road at the two ends would be no shorter
	 *         than the straight line
	 */
	public static List<Pos> plan(Set<Long> roads, int sx, int sz, int gx, int gz, int reach) {
		if (roads.isEmpty()) return List.of();
		long reach2 = (long) reach * reach;
		// connected roads, and for each the column nearest the start and the column nearest the goal, within reach
		Map<Long, Integer> comp = new HashMap<>();
		int n = 0;
		ArrayDeque<Long> queue = new ArrayDeque<>();
		for (long cell : roads) {
			if (comp.containsKey(cell)) continue;
			comp.put(cell, n);
			queue.add(cell);
			while (!queue.isEmpty()) {
				Pos p = Pos.unpack(queue.poll());
				for (int d = 0; d < 8; d++) {
					long next = PathRibbon.pack(p.x() + DX[d], p.z() + DZ[d]);
					if (roads.contains(next) && comp.putIfAbsent(next, n) == null) queue.add(next);
				}
			}
			n++;
		}
		long[] nearS = new long[n], nearG = new long[n], cellS = new long[n], cellG = new long[n];
		java.util.Arrays.fill(nearS, Long.MAX_VALUE);
		java.util.Arrays.fill(nearG, Long.MAX_VALUE);
		for (Map.Entry<Long, Integer> e : comp.entrySet()) {
			long key = e.getKey();
			int c = e.getValue();
			Pos p = Pos.unpack(key);
			long ds = sq(p.x() - sx) + sq(p.z() - sz), dg = sq(p.x() - gx) + sq(p.z() - gz);
			if (ds <= reach2 && (ds < nearS[c] || (ds == nearS[c] && key < cellS[c]))) {
				nearS[c] = ds;
				cellS[c] = key;
			}
			if (dg <= reach2 && (dg < nearG[c] || (dg == nearG[c] && key < cellG[c]))) {
				nearG[c] = dg;
				cellG[c] = key;
			}
		}
		int best = -1;
		double bestCost = Double.MAX_VALUE;
		for (int c = 0; c < n; c++) {
			if (nearS[c] == Long.MAX_VALUE || nearG[c] == Long.MAX_VALUE) continue;
			double cost = Math.sqrt(nearS[c]) + Math.sqrt(nearG[c]);
			if (cost < bestCost) {
				bestCost = cost;
				best = c;
			}
		}
		if (best < 0 || bestCost >= Math.hypot(gx - sx, gz - sz)) return List.of();
		return along(roads, cellS[best], cellG[best]);
	}

	/** The cheapest way from one road column to another along the road (a diagonal step costs 14, a straight one 10). */
	private static List<Pos> along(Set<Long> roads, long start, long end) {
		if (start == end) return List.of(Pos.unpack(start));
		Map<Long, Integer> dist = new HashMap<>();
		Map<Long, Long> prev = new HashMap<>();
		PriorityQueue<long[]> open = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
		dist.put(start, 0);
		open.add(new long[] {0, start});
		while (!open.isEmpty()) {
			long[] top = open.poll();
			long cur = top[1];
			int d = (int) top[0];
			if (d > dist.get(cur)) continue;
			if (cur == end) break;
			Pos p = Pos.unpack(cur);
			for (int i = 0; i < 8; i++) {
				long next = PathRibbon.pack(p.x() + DX[i], p.z() + DZ[i]);
				if (!roads.contains(next)) continue;
				int nd = d + (i >= 4 ? 14 : 10);
				Integer old = dist.get(next);
				if (old == null || nd < old) {
					dist.put(next, nd);
					prev.put(next, cur);
					open.add(new long[] {nd, next});
				}
			}
		}
		if (!prev.containsKey(end)) return List.of();
		List<Pos> cells = new ArrayList<>();
		for (Long c = end; c != null; c = prev.get(c)) cells.add(Pos.unpack(c));
		Collections.reverse(cells);
		return cells;
	}

	/** The columns to walk to, in order: where the road is entered, about every {@code spacing} columns along it, and where it is left. */
	public static List<Pos> waypoints(List<Pos> route, int spacing) {
		List<Pos> out = new ArrayList<>();
		if (route.isEmpty()) return out;
		out.add(route.get(0));
		for (int i = spacing; i < route.size() - 1; i += spacing) out.add(route.get(i));
		if (route.size() > 1) out.add(route.get(route.size() - 1));
		return out;
	}

	private static long sq(int v) { return (long) v * v; }
}
