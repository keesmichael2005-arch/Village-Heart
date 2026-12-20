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
				if (b != a && near(map, road, buildings.get(b), reach)) return true;
			}
		}
		return false;
	}

	private static boolean roadLike(Ground g) { return g.isRoad() || g == Ground.DOOR || g == Ground.GATE; }

	/** True when a road cell in {@code road} is within {@code reach} of (x, y, z). */
	private static boolean near(WalkMap map, Set<Long> road, int[] b, int reach) {
		for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
			for (int y : map.cellsAt(b[0] + dx, b[2] + dz)) {
				if (Math.abs(y - b[1]) <= reach && road.contains(WalkMap.cell(b[0] + dx, y, b[2] + dz))) return true;
			}
		}
		return false;
	}

	/**
	 * How many of the buildings are linked by road to at least one other (#134: the roads part of the village's appeal), by the same rule
	 * as {@link #anyLinked}, worked out a few road cells at a time: each {@link #step} follows at most its budget of road cells.
	 */
	public static final class Count {
		private final WalkMap map;
		private final List<int[]> buildings;
		private final int reach, maxCells;
		private int index, linked;
		private Set<Long> seen;
		private ArrayDeque<Long> queue;

		public Count(WalkMap map, List<int[]> buildings, int reach, int maxCells) {
			this.map = map;
			this.buildings = List.copyOf(buildings);
			this.reach = reach;
			this.maxCells = maxCells;
		}

		/** Follows at most {@code budget} road cells (the start of a building's search counts as one). Returns true when every building is done. */
		public boolean step(int budget) {
			while (budget > 0 && index < buildings.size()) {
				int[] b = buildings.get(index);
				if (seen == null) {
					seen = new HashSet<>();
					queue = new ArrayDeque<>();
					seed(map, b[0], b[1], b[2], reach, seen, queue);
					budget--;
				}
				while (budget > 0 && !queue.isEmpty() && seen.size() < maxCells) {
					expand(map, queue.poll(), seen, queue);
					budget--;
				}
				if (queue.isEmpty() || seen.size() >= maxCells) {
					if (!seen.isEmpty()) {
						for (int o = 0; o < buildings.size(); o++) {
							if (o != index && near(map, seen, buildings.get(o), reach)) {
								linked++;
								break;
							}
						}
					}
					seen = null;
					queue = null;
					index++;
				}
			}
			return done();
		}

		public boolean done() { return index >= buildings.size(); }

		/** Buildings linked to another so far (all of them once {@link #done}). */
		public int linked() { return linked; }

		public int buildings() { return buildings.size(); }
	}

	private static void seed(WalkMap map, int x0, int y0, int z0, int reach, Set<Long> seen, ArrayDeque<Long> queue) {
		for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
			int x = x0 + dx, z = z0 + dz;
			for (int y : map.cellsAt(x, z)) {
				if (Math.abs(y - y0) > reach || !map.kind(x, y, z).isRoad()) continue;
				long c = WalkMap.cell(x, y, z);
				if (seen.add(c)) queue.add(c);
			}
		}
	}

	private static void expand(WalkMap map, long c, Set<Long> seen, ArrayDeque<Long> queue) {
		map.moves(Trail.unpackX(c), Trail.unpackY(c), Trail.unpackZ(c), n -> {
			if (seen.contains(n) || !roadLike(map.kind(Trail.unpackX(n), Trail.unpackY(n), Trail.unpackZ(n)))) return;
			seen.add(n);
			queue.add(n);
		});
	}

	/** The road cells connected to the road cells within {@code reach} of (x, y, z). */
	static Set<Long> roadFrom(WalkMap map, int x0, int y0, int z0, int reach, int maxCells) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<Long> queue = new ArrayDeque<>();
		seed(map, x0, y0, z0, reach, seen, queue);
		while (!queue.isEmpty() && seen.size() < maxCells) expand(map, queue.poll(), seen, queue);
		return seen;
	}
}
