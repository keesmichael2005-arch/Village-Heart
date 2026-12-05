package dev.villageheart.core.path;

import java.util.Arrays;

/** Sparse-on-natural grid for path-ribbon tests. */
public final class FakeGround implements GroundView {
	private final int minX, minZ, width, depth;
	private final GroundKind[] cells;

	public FakeGround(int width, int depth) {
		this(0, 0, width, depth);
	}

	public FakeGround(int minX, int minZ, int width, int depth) {
		if (width < 1 || depth < 1) throw new IllegalArgumentException(width + "x" + depth);
		this.minX = minX;
		this.minZ = minZ;
		this.width = width;
		this.depth = depth;
		this.cells = new GroundKind[width * depth];
		Arrays.fill(cells, GroundKind.NATURAL);
	}

	public FakeGround set(int x, int z, GroundKind kind) {
		cells[index(x, z)] = kind;
		return this;
	}

	public FakeGround fill(int x0, int z0, int x1, int z1, GroundKind kind) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) set(x, z, kind);
		return this;
	}

	@Override
	public GroundKind kind(int x, int z) {
		if (x < minX || z < minZ || x >= minX + width || z >= minZ + depth) return GroundKind.NATURAL;
		return cells[index(x, z)];
	}

	@Override
	public int minX() { return minX; }
	@Override
	public int maxX() { return minX + width - 1; }
	@Override
	public int minZ() { return minZ; }
	@Override
	public int maxZ() { return minZ + depth - 1; }

	private int index(int x, int z) { return (z - minZ) * width + (x - minX); }
}
