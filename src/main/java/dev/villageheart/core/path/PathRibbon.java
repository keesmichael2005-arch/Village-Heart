package dev.villageheart.core.path;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Estimated village paths: tagged cells and stairs, plus a ribbon 1–3 wide and at least
 * {@link Balance#PATH_MIN_LENGTH} long of non-natural top blocks.
 */
public final class PathRibbon {
	private PathRibbon() {}

	public static Set<Long> cells(GroundView view) {
		int minX = view.minX(), maxX = view.maxX(), minZ = view.minZ(), maxZ = view.maxZ();
		int w = maxX - minX + 1, d = maxZ - minZ + 1;
		boolean[] hard = new boolean[w * d];
		Set<Long> out = new HashSet<>();
		for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
			GroundKind k = view.kind(x, z);
			if (k == GroundKind.TAGGED || k == GroundKind.STAIRS) out.add(pack(x, z));
			if (k != GroundKind.NATURAL) hard[idx(x, z, minX, minZ, w)] = true;
		}
		boolean[] ribbon = new boolean[hard.length];
		markHorizontal(hard, ribbon, w, d);
		markVertical(hard, ribbon, w, d);
		for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
			if (ribbon[z * w + x]) out.add(pack(minX + x, minZ + z));
		}
		return out;
	}

	/** True when both buildings sit on the same estimated path (Chebyshev 2 of a path cell, then 4-connected). */
	public static boolean buildingsShare(Set<Long> path, Pos a, Pos b) {
		if (path.isEmpty()) return false;
		long ca = component(path, a);
		if (ca == Long.MIN_VALUE) return false;
		long cb = component(path, b);
		return cb != Long.MIN_VALUE && ca == cb;
	}

	private static long component(Set<Long> path, Pos building) {
		long start = nearest(path, building);
		if (start == Long.MIN_VALUE) return Long.MIN_VALUE;
		ArrayDeque<Long> q = new ArrayDeque<>();
		Set<Long> seen = new HashSet<>();
		q.add(start);
		seen.add(start);
		long min = start;
		while (!q.isEmpty()) {
			long cur = q.removeFirst();
			if (cur < min) min = cur;
			Pos p = Pos.unpack(cur);
			tryAdd(path, seen, q, p.x() + 1, p.z());
			tryAdd(path, seen, q, p.x() - 1, p.z());
			tryAdd(path, seen, q, p.x(), p.z() + 1);
			tryAdd(path, seen, q, p.x(), p.z() - 1);
		}
		return min;
	}

	private static void tryAdd(Set<Long> path, Set<Long> seen, ArrayDeque<Long> q, int x, int z) {
		long k = pack(x, z);
		if (path.contains(k) && seen.add(k)) q.add(k);
	}

	private static long nearest(Set<Long> path, Pos building) {
		long best = Long.MIN_VALUE;
		int bestD = Integer.MAX_VALUE;
		for (long k : path) {
			Pos p = Pos.unpack(k);
			int d = Math.max(Math.abs(p.x() - building.x()), Math.abs(p.z() - building.z()));
			if (d > 2) continue;
			if (d < bestD) {
				bestD = d;
				best = k;
			}
		}
		return best;
	}

	private static void markHorizontal(boolean[] hard, boolean[] ribbon, int w, int d) {
		int min = Balance.PATH_MIN_LENGTH, maxW = Balance.PATH_MAX_WIDTH;
		for (int z = 0; z < d; z++) {
			int x = 0;
			while (x < w) {
				if (!hard[z * w + x]) { x++; continue; }
				int x0 = x;
				while (x < w && hard[z * w + x]) x++;
				int x1 = x - 1;
				if (x1 - x0 + 1 < min) continue;
				int z0 = z, z1 = z;
				while (z0 > 0 && filledX(hard, w, x0, x1, z0 - 1)) z0--;
				while (z1 + 1 < d && filledX(hard, w, x0, x1, z1 + 1)) z1++;
				if (z1 - z0 + 1 > maxW) continue;
				for (int zz = z0; zz <= z1; zz++) for (int xx = x0; xx <= x1; xx++) ribbon[zz * w + xx] = true;
			}
		}
	}

	private static void markVertical(boolean[] hard, boolean[] ribbon, int w, int d) {
		int min = Balance.PATH_MIN_LENGTH, maxW = Balance.PATH_MAX_WIDTH;
		for (int x = 0; x < w; x++) {
			int z = 0;
			while (z < d) {
				if (!hard[z * w + x]) { z++; continue; }
				int z0 = z;
				while (z < d && hard[z * w + x]) z++;
				int z1 = z - 1;
				if (z1 - z0 + 1 < min) continue;
				int x0 = x, x1 = x;
				while (x0 > 0 && filledZ(hard, w, x0 - 1, z0, z1)) x0--;
				while (x1 + 1 < w && filledZ(hard, w, x1 + 1, z0, z1)) x1++;
				if (x1 - x0 + 1 > maxW) continue;
				for (int zz = z0; zz <= z1; zz++) for (int xx = x0; xx <= x1; xx++) ribbon[zz * w + xx] = true;
			}
		}
	}

	private static boolean filledX(boolean[] hard, int w, int x0, int x1, int z) {
		for (int x = x0; x <= x1; x++) if (!hard[z * w + x]) return false;
		return true;
	}

	private static boolean filledZ(boolean[] hard, int w, int x, int z0, int z1) {
		for (int z = z0; z <= z1; z++) if (!hard[z * w + x]) return false;
		return true;
	}

	private static int idx(int x, int z, int minX, int minZ, int w) { return (z - minZ) * w + (x - minX); }

	public static long pack(int x, int z) { return Pos.pack(x, 0, z); }
}
