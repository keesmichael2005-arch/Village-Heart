package dev.villageheart.core.walk;

import java.util.Arrays;

/** A walk grid for planner tests: ground at one height everywhere unless set. Ported from the path-ribbon tests' FakeGround. */
public final class FakeGrid implements WalkGrid {
	private final int minX, minZ, width, depth;
	private final Ground[] kinds;
	private final int[] heights;
	private final int baseY;

	public FakeGrid(int width, int depth) {
		this(0, 0, width, depth, 64);
	}

	public FakeGrid(int minX, int minZ, int width, int depth, int baseY) {
		if (width < 1 || depth < 1) throw new IllegalArgumentException(width + "x" + depth);
		this.minX = minX;
		this.minZ = minZ;
		this.width = width;
		this.depth = depth;
		this.baseY = baseY;
		this.kinds = new Ground[width * depth];
		this.heights = new int[width * depth];
		Arrays.fill(kinds, Ground.GROUND);
		Arrays.fill(heights, baseY);
	}

	public FakeGrid set(int x, int z, Ground kind) {
		kinds[index(x, z)] = kind;
		return this;
	}

	public FakeGrid fill(int x0, int z0, int x1, int z1, Ground kind) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, z, kind);
		return this;
	}

	public FakeGrid height(int x0, int z0, int x1, int z1, int y) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) heights[index(x, z)] = y;
		return this;
	}

	@Override
	public Ground kind(int x, int z) {
		if (x < minX || z < minZ || x >= minX + width || z >= minZ + depth) return Ground.CLOSED;
		return kinds[index(x, z)];
	}

	@Override
	public int y(int x, int z) {
		if (x < minX || z < minZ || x >= minX + width || z >= minZ + depth) return baseY;
		return heights[index(x, z)];
	}

	private int index(int x, int z) { return (z - minZ) * width + (x - minX); }
}
