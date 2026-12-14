package dev.villageheart.core.walk;

import java.util.Arrays;

/**
 * A made-up landscape for planner tests, described column by column (the old column map's terms): each column has a walk height and a kind,
 * and is turned into blocks. Ground is grass at {@code y - 1}; a road cobble; a bridge planks with water under it; water is shallow water at
 * {@code y} over a floor; closed is leaves at the feet and head. Outside the grid nothing is known. Ported from the path-ribbon tests'
 * FakeGround.
 */
public final class FakeGrid implements BlockView {
	private final int minX, minZ, width, depth;
	private final Ground[] kinds;
	private final int[] heights;
	private final int baseY;
	private WalkMap map;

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
		map = null;
		return this;
	}

	public FakeGrid fill(int x0, int z0, int x1, int z1, Ground kind) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, z, kind);
		return this;
	}

	public FakeGrid height(int x0, int z0, int x1, int z1, int y) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) heights[index(x, z)] = y;
		map = null;
		return this;
	}

	/** The kind the column was given ({@link Ground#CLOSED} outside the grid). */
	public Ground kind(int x, int z) {
		if (!inside(x, z)) return Ground.CLOSED;
		return kinds[index(x, z)];
	}

	/** The walk height the column was given. */
	public int y(int x, int z) {
		if (!inside(x, z)) return baseY;
		return heights[index(x, z)];
	}

	@Override
	public long block(int x, int y, int z) {
		if (!inside(x, z)) return BlockInfo.UNKNOWN;
		int h = heights[index(x, z)];
		Ground k = kinds[index(x, z)];
		if (y > h + 1) return BlockInfo.AIR;
		if (y >= h) {
			if (k == Ground.CLOSED) return FakeBlocks.LEAVES;
			if (k == Ground.WATER && y == h) return FakeBlocks.WATER;
			return BlockInfo.AIR;
		}
		if (y == h - 1) {
			return switch (k) {
				case ROAD, DOOR, GATE, LADDER -> FakeBlocks.COBBLE;
				case BRIDGE -> FakeBlocks.PLANKS;
				case WATER -> FakeBlocks.STONE;
				default -> FakeBlocks.GRASS;
			};
		}
		if (y == h - 2 && k == Ground.BRIDGE) return FakeBlocks.WATER;
		return FakeBlocks.DIRT;
	}

	/** The walk map of the grid (built once, again after a change). */
	public WalkMap map() {
		if (map != null) return map;
		int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
		for (int h : heights) {
			lo = Math.min(lo, h);
			hi = Math.max(hi, h);
		}
		WalkMap m = new WalkMap();
		for (int cx = minX >> 4; cx <= (minX + width - 1) >> 4; cx++) for (int cz = minZ >> 4; cz <= (minZ + depth - 1) >> 4; cz++) m.build(this, cx, cz, lo - 2, hi + 2);
		map = m;
		return m;
	}

	private boolean inside(int x, int z) { return x >= minX && z >= minZ && x < minX + width && z < minZ + depth; }

	private int index(int x, int z) { return (z - minZ) * width + (x - minX); }
}
