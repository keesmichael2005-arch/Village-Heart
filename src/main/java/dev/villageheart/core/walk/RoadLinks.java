package dev.villageheart.core.walk;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether a road links buildings: a road or bridge cell within {@code reach} of one building connects, move by move over road, bridge, doors
 * and gates, to a road cell within {@code reach} of another. The Guide's "lay a path" step reads it.
 */
public final class RoadLinks {
	private RoadLinks() {}

	/**
	 * @param buildings the (x, y, z) of each building
	 * @param maxCells  at most this many road cells are followed from one building
	 * @return true when any two of them are linked by road
	 */
	public static boolean anyLinked(WalkMap map, List<int[]> buildings, int reach, int maxCells) {
		for (int a = 0; a < buildings.size(); a++) {
			int[] ba = buildings.get(a);
			Set<Long> road = roadFrom(map, ba[0], ba[1], ba[2], reach, maxCells);
			if (road.isEmpty()) continue;
			for (int b = 0; b < buildings.size(); b++) {
				if (b == a) continue;
				int[] bb = buildings.get(b);
				for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
					for (int y : map.cellsAt(bb[0] + dx, bb[2] + dz)) {
						if (Math.abs(y - bb[1]) <= reach && road.contains(WalkMap.cell(bb[0] + dx, y, bb[2] + dz))) return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean roadLike(Ground g) { return g.isRoad() || g == Ground.DOOR || g == Ground.GATE; }

	/** The road cells connected to the road cells within {@code reach} of (x, y, z). */
	static Set<Long> roadFrom(WalkMap map, int x0, int y0, int z0, int reach, int maxCells) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<Long> queue = new ArrayDeque<>();
		for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
			int x = x0 + dx, z = z0 + dz;
			for (int y : map.cellsAt(x, z)) {
				if (Math.abs(y - y0) > reach || !map.kind(x, y, z).isRoad()) continue;
				long c = WalkMap.cell(x, y, z);
				if (seen.add(c)) queue.add(c);
			}
		}
		while (!queue.isEmpty() && seen.size() < maxCells) {
			long c = queue.poll();
			map.moves(Trail.unpackX(c), Trail.unpackY(c), Trail.unpackZ(c), n -> {
				if (seen.contains(n) || !roadLike(map.kind(Trail.unpackX(n), Trail.unpackY(n), Trail.unpackZ(n)))) return;
				seen.add(n);
				queue.add(n);
			});
		}
		return seen;
	}
}
