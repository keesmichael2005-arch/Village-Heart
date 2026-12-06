package dev.villageheart.core.path;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/** Open flat ground everywhere, with terrain and height set cell by cell, for planner tests. */
final class FakeRoute implements RouteView {
	private final Map<Long, Terrain> terrain = new HashMap<>();
	private IntBinaryOperator height = (x, z) -> 0;

	FakeRoute set(int x, int z, Terrain t) {
		terrain.put(key(x, z), t);
		return this;
	}

	FakeRoute fill(int x0, int z0, int x1, int z1, Terrain t) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) set(x, z, t);
		return this;
	}

	FakeRoute heights(IntBinaryOperator f) {
		this.height = f;
		return this;
	}

	@Override
	public Terrain terrain(int x, int z) { return terrain.getOrDefault(key(x, z), Terrain.OPEN); }

	@Override
	public int height(int x, int z) { return height.applyAsInt(x, z); }

	private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xFFFFFFFFL); }
}
