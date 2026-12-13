package dev.villageheart.core.walk;

/**
 * Finds the cells of a column from its blocks ({@link BlockInfo}), with Minecraft's own block rules only: a villager stands on top of a
 * collision shape that is wide enough and no taller than a block (a full block, a slab, a carpet, a stair, a bed), or hangs on something
 * climbable, or swims at the top of water; its body (1.95 tall) needs room above the floor clear of anything in the way (a collision shape
 * that is not a door, a gate or something to climb; leaves; danger). Water at the head is under water, never a cell. Nothing here knows any
 * world.
 */
public final class PieceBuilder {
	/** The room above a floor is counted up to this many sixteenths (4 blocks). */
	static final int CLEAR_CAP = 64;
	/** The room a villager's body needs (1.95 blocks, rounded up to sixteenths). */
	static final int BODY = 32;
	/** A collision top this high (in sixteenths) counts as a full block: farmland and a dirt path are walked on like the block above. */
	static final int FULL = 15;

	private PieceBuilder() {}

	/** The cells of one column, lowest first, written into the scratch arrays; returns how many. */
	static final class Column {
		int n;
		final short[] y;
		final byte[] floor, clear, raw;
		final int[] id;

		Column(int capacity) {
			y = new short[capacity];
			floor = new byte[capacity];
			clear = new byte[capacity];
			raw = new byte[capacity];
			id = new int[capacity];
		}
	}

	/**
	 * Builds the piece of chunk (cx, cz) for feet heights {@code minY..maxY}. The blocks from {@code minY - 3} to {@code maxY + 4} are read.
	 */
	public static WalkPiece build(BlockView view, int cx, int cz, int minY, int maxY) {
		WalkPiece p = new WalkPiece(cx, cz, minY, maxY);
		int span = Math.max(0, maxY - minY + 1);
		Column col = new Column(span);
		long[] blocks = new long[span + 8];
		// at most every other height is a cell: two passes, count first
		short[] ys = new short[256 * 4];
		byte[] fl = new byte[ys.length], cl = new byte[ys.length], rw = new byte[ys.length];
		int[] ids = new int[ys.length];
		int n = 0;
		for (int c = 0; c < 256; c++) {
			p.colStart[c] = n;
			int x = (cx << 4) | (c & 15), z = (cz << 4) | (c >> 4);
			column(view, x, z, minY, maxY, blocks, col);
			if (n + col.n > ys.length) {
				int cap = Math.max(ys.length * 2, n + col.n);
				ys = java.util.Arrays.copyOf(ys, cap);
				fl = java.util.Arrays.copyOf(fl, cap);
				cl = java.util.Arrays.copyOf(cl, cap);
				rw = java.util.Arrays.copyOf(rw, cap);
				ids = java.util.Arrays.copyOf(ids, cap);
			}
			System.arraycopy(col.y, 0, ys, n, col.n);
			System.arraycopy(col.floor, 0, fl, n, col.n);
			System.arraycopy(col.clear, 0, cl, n, col.n);
			System.arraycopy(col.raw, 0, rw, n, col.n);
			System.arraycopy(col.id, 0, ids, n, col.n);
			n += col.n;
		}
		p.colStart[256] = n;
		p.y = java.util.Arrays.copyOf(ys, n);
		p.floor = java.util.Arrays.copyOf(fl, n);
		p.clear = java.util.Arrays.copyOf(cl, n);
		p.raw = java.util.Arrays.copyOf(rw, n);
		p.id = java.util.Arrays.copyOf(ids, n);
		p.kind = new byte[n];
		p.region = new short[n];
		return p;
	}

	/** Reads column (x, z) into {@code out} ({@code blocks} is scratch of at least {@code maxY - minY + 9}). */
	static void column(BlockView view, int x, int z, int minY, int maxY, long[] blocks, Column out) {
		out.n = 0;
		int base = minY - 3; // blocks[i] is the block at y = base + i
		int top = maxY + 4;
		for (int yy = base; yy <= top; yy++) blocks[yy - base] = view.block(x, yy, z);
		for (int fy = minY; fy <= maxY; fy++) {
			long f = blocks[fy - base];
			if (BlockInfo.has(f, BlockInfo.UNKNOWN | BlockInfo.DANGER | BlockInfo.LEAVES)) continue;
			int floor;
			int cls;
			int supportY;
			long support;
			int ft = BlockInfo.top(f);
			boolean feetOpen = ft == 0 || BlockInfo.passThrough(f);
			long below = blocks[fy - 1 - base];
			if (!feetOpen && BlockInfo.support(f) && ft < FULL && BlockInfo.bottom(f) == 0) {
				// a slab, a carpet, a bed, snow: the floor is inside the feet block
				floor = ft;
				supportY = fy;
				support = f;
				cls = materialClass(f);
			} else if (feetOpen && BlockInfo.support(below) && BlockInfo.top(below) >= FULL) {
				floor = 0;
				supportY = fy - 1;
				support = below;
				cls = materialClass(below);
			} else if (feetOpen && BlockInfo.has(f, BlockInfo.CLIMB)) {
				floor = 0;
				supportY = Integer.MIN_VALUE;
				support = f;
				cls = WalkPiece.LADDER;
			} else if (feetOpen && BlockInfo.has(f, BlockInfo.WATER)) {
				floor = 0;
				supportY = Integer.MIN_VALUE;
				support = f;
				cls = WalkPiece.WATER;
			} else {
				continue;
			}
			long head = blocks[fy + 1 - base];
			if (BlockInfo.has(head, BlockInfo.WATER) || BlockInfo.has(head, BlockInfo.UNKNOWN)) continue; // under water
			if (feetOpen && BlockInfo.has(f, BlockInfo.WATER) && BlockInfo.top(f) == 0) cls = WalkPiece.WATER; // shallow water over a floor
			else if (BlockInfo.has(f, BlockInfo.DOOR)) cls = WalkPiece.DOOR;
			else if (BlockInfo.has(f, BlockInfo.GATE)) cls = WalkPiece.GATE;
			// the room above the floor
			int stand = fy * BlockInfo.UNIT + floor;
			int roof = stand + CLEAR_CAP;
			boolean unknown = false;
			for (int k = fy + 1; k <= fy + 4; k++) {
				long b = blocks[k - base];
				if (BlockInfo.has(b, BlockInfo.UNKNOWN)) {
					unknown = true;
					break;
				}
				if (BlockInfo.obstacle(b)) {
					roof = Math.min(roof, k * BlockInfo.UNIT + (BlockInfo.top(b) > 0 ? BlockInfo.bottom(b) : 0));
					break;
				}
			}
			if (unknown) continue;
			int clear = Math.min(CLEAR_CAP, roof - stand);
			if (clear < BODY) continue;
			int raw = cls;
			if (BlockInfo.has(f, BlockInfo.CLIMB)) raw |= WalkPiece.CLIMB;
			if (cls == WalkPiece.BUILT && supportY != Integer.MIN_VALUE && supportY - 2 >= base) {
				long u1 = blocks[supportY - 1 - base], u2 = blocks[supportY - 2 - base];
				boolean water = BlockInfo.has(u1, BlockInfo.WATER);
				boolean drop = BlockInfo.top(u1) == 0 && BlockInfo.top(u2) == 0 && !BlockInfo.has(u1, BlockInfo.UNKNOWN | BlockInfo.CLIMB)
						&& !BlockInfo.has(u2, BlockInfo.UNKNOWN);
				if (water || drop) raw |= WalkPiece.HOLLOW;
			}
			if ((cls == WalkPiece.PLAIN || cls == WalkPiece.ROADLIKE) && naturalRoof(blocks, base, fy + 1, top)) raw |= WalkPiece.CAVE;
			int i = out.n++;
			out.y[i] = (short) fy;
			out.floor[i] = (byte) floor;
			out.clear[i] = (byte) clear;
			out.raw[i] = (byte) raw;
			out.id[i] = BlockInfo.id(support);
		}
	}

	/**
	 * True when the first block in the way above the feet (from {@code y0} up to {@code top}; leaves, doors, gates and climbables do not
	 * count) is natural ground: no sky above and no built roof, so the spot is in a cave or under a natural overhang. A deck, a roof, a
	 * floor or anything else built above is not a cave, and neither is a spot under leaves or the open sky.
	 */
	private static boolean naturalRoof(long[] blocks, int base, int y0, int top) {
		for (int k = y0; k <= top; k++) {
			long b = blocks[k - base];
			if (BlockInfo.has(b, BlockInfo.UNKNOWN)) return false;
			if (BlockInfo.top(b) == 0 || BlockInfo.passThrough(b) || BlockInfo.has(b, BlockInfo.LEAVES)) continue;
			return BlockInfo.material(b) != BlockInfo.Material.BUILT;
		}
		return false;
	}

	private static int materialClass(long b) {
		return switch (BlockInfo.material(b)) {
			case BUILT -> WalkPiece.BUILT;
			case ROADLIKE -> WalkPiece.ROADLIKE;
			case PLAIN -> WalkPiece.PLAIN;
		};
	}
}
