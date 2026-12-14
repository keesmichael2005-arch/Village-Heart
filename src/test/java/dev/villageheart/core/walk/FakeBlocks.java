package dev.villageheart.core.walk;

import dev.villageheart.core.walk.BlockInfo.Material;
import java.util.Arrays;

/**
 * A made-up world of blocks for walk map tests: a box of blocks, air by default, stone below its floor; outside the box in x and z nothing
 * is known (no chunk). {@link #map()} builds the walk map of the box.
 */
public final class FakeBlocks implements BlockView {
	public static final long GRASS = BlockInfo.solid(Material.PLAIN, 1);
	public static final long DIRT = BlockInfo.solid(Material.ROADLIKE, 2);
	public static final long PLANKS = BlockInfo.solid(Material.BUILT, 3);
	public static final long COBBLE = BlockInfo.solid(Material.BUILT, 4);
	public static final long GRAVEL = BlockInfo.solid(Material.ROADLIKE, 5);
	public static final long STONE = BlockInfo.solid(Material.ROADLIKE, 6);
	public static final long WATER = BlockInfo.of(0, 0, BlockInfo.WATER, Material.PLAIN, 7);
	public static final long LEAVES = BlockInfo.of(16, 0, BlockInfo.LEAVES, Material.PLAIN, 8);
	public static final long DOOR = BlockInfo.of(16, 0, BlockInfo.DOOR | BlockInfo.NARROW, Material.BUILT, 9);
	public static final long IRON_DOOR = BlockInfo.of(16, 0, BlockInfo.NARROW, Material.BUILT, 10);
	public static final long LADDER = BlockInfo.of(16, 0, BlockInfo.CLIMB | BlockInfo.NARROW, Material.BUILT, 11);
	public static final long FENCE = BlockInfo.of(24, 0, 0, Material.BUILT, 12);
	public static final long PANE = BlockInfo.of(16, 0, BlockInfo.NARROW, Material.BUILT, 13);
	public static final long SLAB = BlockInfo.of(8, 0, 0, Material.BUILT, 14);
	public static final long GATE = BlockInfo.of(24, 0, BlockInfo.GATE, Material.BUILT, 15);
	public static final long STAIRS = BlockInfo.solid(Material.BUILT, 16);
	public static final long VINE = BlockInfo.of(0, 0, BlockInfo.CLIMB, Material.PLAIN, 17);
	public static final long TOP_SLAB = BlockInfo.of(16, 8, 0, Material.BUILT, 18);
	public static final long CARPET = BlockInfo.of(1, 0, 0, Material.BUILT, 19);
	public static final long FIRE = BlockInfo.of(0, 0, BlockInfo.DANGER, Material.PLAIN, 20);
	public static final long BED = BlockInfo.of(9, 0, 0, Material.BUILT, 21);
	public static final long SAND = BlockInfo.solid(Material.ROADLIKE, 22);

	private final int x0, y0, z0, w, h, d;
	private final long[] blocks;

	/** The box x0..x0+w-1, y0..y0+h-1, z0..z0+d-1, all air. */
	public FakeBlocks(int x0, int y0, int z0, int w, int h, int d) {
		this.x0 = x0;
		this.y0 = y0;
		this.z0 = z0;
		this.w = w;
		this.h = h;
		this.d = d;
		blocks = new long[w * h * d];
	}

	/** Grass at {@code top} over dirt down to the bottom of the box: the cells stand at {@code top + 1}. */
	public FakeBlocks ground(int top) {
		fill(x0, y0, z0, x0 + w - 1, top - 1, z0 + d - 1, DIRT);
		fill(x0, top, z0, x0 + w - 1, top, z0 + d - 1, GRASS);
		return this;
	}

	public FakeBlocks set(int x, int y, int z, long b) {
		if (inside(x, y, z)) blocks[index(x, y, z)] = b;
		return this;
	}

	public FakeBlocks fill(int xa, int ya, int za, int xb, int yb, int zb, long b) {
		for (int x = Math.min(xa, xb); x <= Math.max(xa, xb); x++) for (int y = Math.min(ya, yb); y <= Math.max(ya, yb); y++)
			for (int z = Math.min(za, zb); z <= Math.max(za, zb); z++) set(x, y, z, b);
		return this;
	}

	/** Walls of {@code b} round the box (x0..x1, z0..z1) from {@code ya} to {@code yb}. */
	public FakeBlocks walls(int xa, int za, int xb, int zb, int ya, int yb, long b) {
		fill(xa, ya, za, xb, yb, za, b);
		fill(xa, ya, zb, xb, yb, zb, b);
		fill(xa, ya, za, xa, yb, zb, b);
		fill(xb, ya, za, xb, yb, zb, b);
		return this;
	}

	@Override
	public long block(int x, int y, int z) {
		if (x < x0 || z < z0 || x >= x0 + w || z >= z0 + d) return BlockInfo.UNKNOWN;
		if (y < y0) return STONE;
		if (y >= y0 + h) return BlockInfo.AIR;
		return blocks[index(x, y, z)];
	}

	/** The walk map of the whole box. */
	public WalkMap map() {
		WalkMap m = new WalkMap();
		for (int cx = x0 >> 4; cx <= (x0 + w - 1) >> 4; cx++) for (int cz = z0 >> 4; cz <= (z0 + d - 1) >> 4; cz++) m.build(this, cx, cz, y0, y0 + h - 1);
		return m;
	}

	private boolean inside(int x, int y, int z) { return x >= x0 && y >= y0 && z >= z0 && x < x0 + w && y < y0 + h && z < z0 + d; }

	private int index(int x, int y, int z) { return ((y - y0) * d + (z - z0)) * w + (x - x0); }

	@Override
	public String toString() { return "FakeBlocks" + Arrays.asList(x0, y0, z0, w, h, d); }
}
