package dev.villageheart.core.walk;

/**
 * The walk map cells of one chunk (16 x 16 columns), in a band of heights around its surface. A cell is a spot a villager (0.6 wide, 1.95
 * tall) can be in: its feet block y, how high the floor is in that block, how much room there is above the floor, and what it stands on.
 * The cells are held column by column ({@code (z & 15) * 16 + (x & 15)}), lowest first. Not saved.
 */
public final class WalkPiece {
	/** What a cell stands on, before the map turns it into a {@link Ground} (bits 0 to 2 of {@link #raw}). */
	static final int BUILT = 0, ROADLIKE = 1, PLAIN = 2, WATER = 3, DOOR = 4, GATE = 5, LADDER = 6;
	/** Water or a drop of two blocks or more right under the block stood on. */
	static final int HOLLOW = 1 << 3;
	/** Something climbable at the feet. */
	static final int CLIMB = 1 << 4;
	/** Natural ground stood on under a natural roof (no sky above): a cave cell ({@link Ground#CAVE}). */
	static final int CAVE = 1 << 5;

	final int cx, cz;
	/** The band of feet heights the piece was built for. */
	final int minY, maxY;
	/** Index of the first cell of each column; {@code colStart[256]} is the cell count. */
	int[] colStart = new int[257];
	short[] y = new short[0];
	/** The floor height in the feet block, in sixteenths (0 for a full block below, 8 on a bottom slab). */
	byte[] floor = new byte[0];
	/** The room above the floor, in sixteenths, at most {@link PieceBuilder#CLEAR_CAP}. */
	byte[] clear = new byte[0];
	byte[] raw = new byte[0];
	/** The id of the block stood on (only compared with each other). */
	int[] id = new int[0];
	/** The {@link Ground} ordinal of each cell. */
	byte[] kind = new byte[0];
	/** The cells connected within the piece share a region. */
	short[] region = new short[0];
	int regionCount;
	/** Per region: how it is priced ({@link WalkMap#priceClass}: 0 road, 1 ground, 2 water, 3 cave). */
	byte[] regionClass = new byte[0];
	/** Pairs of regions of this piece next to each other (a move between them, either way). */
	int[] innerLinks = new int[0];
	/** Changes every time the piece's cells change (the planner's cached links between pieces read it). */
	long version;
	/** Links from this piece's regions to its east, south and south-east neighbours' regions (cached by {@link RoutePlanner}). */
	int[] links;
	long linksStamp = Long.MIN_VALUE;

	WalkPiece(int cx, int cz, int minY, int maxY) {
		this.cx = cx;
		this.cz = cz;
		this.minY = minY;
		this.maxY = maxY;
	}

	public int cx() { return cx; }

	public int cz() { return cz; }

	public int cellCount() { return colStart[256]; }

	public int minY() { return minY; }

	public int maxY() { return maxY; }

	static int column(int x, int z) { return ((z & 15) << 4) | (x & 15); }

	/** The index of the cell at feet height {@code fy} in column (x, z), or -1. */
	int find(int x, int fy, int z) {
		int c = column(x, z);
		for (int k = colStart[c], e = colStart[c + 1]; k < e; k++) if (y[k] == fy) return k;
		return -1;
	}

	/** The stand height of cell {@code k} in sixteenths of a block (feet y times 16 plus the floor). */
	int stand(int k) { return y[k] * BlockInfo.UNIT + floor[k]; }

	int cls(int k) { return raw[k] & 7; }

	Ground kindOf(int k) { return Ground.values()[kind[k]]; }

	/** Nothing under the feet but something to climb. */
	boolean hanging(int k) { return cls(k) == LADDER; }

	/** Approximate heap bytes held by the piece (the perf test's memory limit). */
	public long bytes() {
		int n = cellCount();
		return 64 + 257 * 4 + n * (2 + 1 + 1 + 1 + 4 + 1 + 2) + regionCount * 8L + (links == null ? 0 : links.length * 4L);
	}
}
