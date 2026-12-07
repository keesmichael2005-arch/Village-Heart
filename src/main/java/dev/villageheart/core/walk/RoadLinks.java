package dev.villageheart.core.walk;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether a road links buildings: a road or bridge column within {@code reach} of one building connects, column by column over road and
 * bridge (a step of at most one block), to a road column within {@code reach} of another. The Guide's "lay a path" step reads it.
 */
public final class RoadLinks {
	private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
	private static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

	private RoadLinks() {}

	/**
	 * @param buildings the (x, z) of each building
	 * @param maxColumns at most this many road columns are followed from one building
	 * @return true when any two of them are linked by road
	 */
	public static boolean anyLinked(WalkGrid grid, List<int[]> buildings, int reach, int maxColumns) {
		for (int a = 0; a < buildings.size(); a++) {
			Set<Long> road = roadFrom(grid, buildings.get(a)[0], buildings.get(a)[1], reach, maxColumns);
			if (road.isEmpty()) continue;
			for (int b = 0; b < buildings.size(); b++) {
				if (b == a) continue;
				int bx = buildings.get(b)[0], bz = buildings.get(b)[1];
				for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
					if (road.contains(BlockedSpots.column(bx + dx, bz + dz))) return true;
				}
			}
		}
		return false;
	}

	/** The road columns connected to the road columns within {@code reach} of (x, z). */
	static Set<Long> roadFrom(WalkGrid grid, int x0, int z0, int reach, int maxColumns) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<int[]> queue = new ArrayDeque<>();
		for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
			int x = x0 + dx, z = z0 + dz;
			if (grid.kind(x, z).isRoad() && seen.add(BlockedSpots.column(x, z))) queue.add(new int[] {x, z});
		}
		while (!queue.isEmpty() && seen.size() < maxColumns) {
			int[] c = queue.poll();
			int cy = grid.y(c[0], c[1]);
			for (int d = 0; d < 8; d++) {
				int x = c[0] + DX[d], z = c[1] + DZ[d];
				if (!grid.kind(x, z).isRoad()) continue;
				int y = grid.y(x, z);
				if (cy != WalkGrid.UNKNOWN_Y && y != WalkGrid.UNKNOWN_Y && Math.abs(y - cy) > 1) continue;
				if (seen.add(BlockedSpots.column(x, z))) queue.add(new int[] {x, z});
			}
		}
		return seen;
	}
}
