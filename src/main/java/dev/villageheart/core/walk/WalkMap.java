package dev.villageheart.core.walk;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongConsumer;

/**
 * The live 3D walk map hired villagers plan their walks over: every spot a villager can stand in (inside rooms, on decks and under them, in
 * doorways, on ladders, at the top of water), built in 16 x 16 chunk pieces ({@link WalkPiece}) from the blocks alone and dropped when the
 * chunk unloads. Not saved. A column with no piece is unknown: nothing is walked there.
 *
 * <p>Each cell has a {@link Ground}: what it stands on (a built block is road, over water or a drop a bridge; natural ground that a road is
 * made of is road where it differs from the most common ground around it), or water, a door, a gate, a ladder.
 */
public final class WalkMap implements MoveRules.Pieces {
	private static final Ground[] KINDS = Ground.values();

	private final Map<Long, WalkPiece> pieces = new HashMap<>();
	private final int[] scratch = new int[(2 * GroundClass.AROUND + 1) * (2 * GroundClass.AROUND + 1)];
	private long versions;

	public static long key(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

	public static int keyX(long key) { return (int) (key >> 32); }

	public static int keyZ(long key) { return (int) key; }

	/** No cell ({@link #standCell}). A packed cell west of x 0 is a negative number, so this is the only value that means none. */
	public static final long NONE = Long.MIN_VALUE;

	/** A cell packed in a {@code long} (the same packing as {@link Trail#pack}). */
	public static long cell(int x, int y, int z) { return Trail.pack(x, y, z); }

	public boolean has(int cx, int cz) { return pieces.containsKey(key(cx, cz)); }

	@Override
	public WalkPiece at(int cx, int cz) { return pieces.get(key(cx, cz)); }

	public int pieceCount() { return pieces.size(); }

	/** The keys ({@link #key}) of the pieces held now, a copy. */
	public long[] pieceKeys() {
		long[] out = new long[pieces.size()];
		int i = 0;
		for (long k : pieces.keySet()) out[i++] = k;
		return out;
	}

	public void clear() { pieces.clear(); }

	/** True when the column's piece is held. */
	public boolean known(int x, int z) { return pieces.containsKey(key(x >> 4, z >> 4)); }

	/** Forgets a piece (its chunk unloaded): its columns are unknown again. */
	public void drop(int cx, int cz) {
		WalkPiece gone = pieces.remove(key(cx, cz));
		if (gone == null) return;
		refreshEdges(cx, cz);
		// the neighbours' links into the dropped piece are stale
		for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
			WalkPiece q = at(cx + dx, cz + dz);
			if (q != null) q.version = ++versions;
		}
	}

	/** Builds and adds (or replaces) the piece of chunk (cx, cz) for feet heights {@code minY..maxY}. */
	public WalkPiece build(BlockView view, int cx, int cz, int minY, int maxY) {
		WalkPiece p = PieceBuilder.build(view, cx, cz, minY, maxY);
		put(p);
		return p;
	}

	/** Adds (or replaces) a built piece. */
	public void put(WalkPiece p) {
		pieces.put(key(p.cx, p.cz), p);
		p.version = ++versions;
		for (int k = 0; k < p.cellCount(); k++) p.kind[k] = (byte) baseKind(p.raw[k]).ordinal();
		regions(p);
		refreshEdges(p.cx, p.cz);
	}

	/** Pieces whose cells changed since the last {@link #settle}: their regions and road kinds are worked out again there. */
	private final java.util.Set<WalkPiece> unsettled = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

	/**
	 * Reads column (x, z) again (a block changed there, or the sweep came by) and settles the map at once. Does nothing for a column whose
	 * piece is not held.
	 *
	 * @return true when the column's cells changed
	 */
	public boolean updateColumn(BlockView view, int x, int z) {
		boolean changed = updateColumnLater(view, x, z);
		settle();
		return changed;
	}

	/**
	 * Works out the regions and road kinds of the pieces changed by {@link #updateColumnLater} (once a piece, however many of its columns
	 * changed). The glue calls it once a tick, after the changed columns are read.
	 */
	public void settle() {
		if (unsettled.isEmpty()) return;
		for (WalkPiece p : unsettled.toArray(new WalkPiece[0])) {
			if (at(p.cx, p.cz) != p) continue; // dropped or replaced meanwhile
			regions(p);
			refreshEdges(p.cx, p.cz);
		}
		unsettled.clear();
	}

	/** Same as {@link #updateColumn}, but the piece's regions and road kinds wait for {@link #settle}. */
	public boolean updateColumnLater(BlockView view, int x, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		if (p == null) return false;
		int span = Math.max(0, p.maxY - p.minY + 1);
		PieceBuilder.Column col = new PieceBuilder.Column(span);
		PieceBuilder.column(view, x, z, p.minY, p.maxY, new long[span + 8], col);
		int c = WalkPiece.column(x, z);
		int s = p.colStart[c], e = p.colStart[c + 1], old = e - s;
		boolean same = old == col.n;
		for (int i = 0; same && i < old; i++) {
			same = p.y[s + i] == col.y[i] && p.floor[s + i] == col.floor[i] && p.clear[s + i] == col.clear[i] && p.raw[s + i] == col.raw[i]
					&& p.id[s + i] == col.id[i];
		}
		if (same) return false;
		int n = p.cellCount(), d = col.n - old, nn = n + d;
		p.y = splice(p.y, s, e, n, col.y, col.n);
		p.floor = splice(p.floor, s, e, n, col.floor, col.n);
		p.clear = splice(p.clear, s, e, n, col.clear, col.n);
		p.raw = splice(p.raw, s, e, n, col.raw, col.n);
		int[] ids = new int[nn];
		System.arraycopy(p.id, 0, ids, 0, s);
		System.arraycopy(col.id, 0, ids, s, col.n);
		System.arraycopy(p.id, e, ids, s + col.n, n - e);
		p.id = ids;
		p.kind = new byte[nn];
		p.region = new short[nn];
		for (int i = c + 1; i <= 256; i++) p.colStart[i] += d;
		p.version = ++versions;
		for (int k = 0; k < nn; k++) p.kind[k] = (byte) baseKind(p.raw[k]).ordinal();
		java.util.Arrays.fill(p.region, (short) 0); // a valid region until it is settled
		p.regionCount = Math.max(1, p.regionCount);
		unsettled.add(p);
		return true;
	}

	private static short[] splice(short[] a, int s, int e, int n, short[] in, int m) {
		short[] out = new short[n - (e - s) + m];
		System.arraycopy(a, 0, out, 0, s);
		System.arraycopy(in, 0, out, s, m);
		System.arraycopy(a, e, out, s + m, n - e);
		return out;
	}

	private static byte[] splice(byte[] a, int s, int e, int n, byte[] in, int m) {
		byte[] out = new byte[n - (e - s) + m];
		System.arraycopy(a, 0, out, 0, s);
		System.arraycopy(in, 0, out, s, m);
		System.arraycopy(a, e, out, s + m, n - e);
		return out;
	}

	// ---- reading cells

	/** The kind of the cell with its feet at (x, y, z), or {@link Ground#CLOSED} when there is none. */
	public Ground kind(int x, int y, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		if (p == null) return Ground.CLOSED;
		int k = p.find(x, y, z);
		return k < 0 ? Ground.CLOSED : KINDS[p.kind[k]];
	}

	/** True when there is a cell with its feet at (x, y, z). */
	public boolean isCell(int x, int y, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		return p != null && p.find(x, y, z) >= 0;
	}

	/** The feet heights of the cells of column (x, z), lowest first (empty when none, or the column is unknown). */
	public int[] cellsAt(int x, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		if (p == null) return new int[0];
		int c = WalkPiece.column(x, z);
		int[] out = new int[p.colStart[c + 1] - p.colStart[c]];
		for (int i = 0; i < out.length; i++) out[i] = p.y[p.colStart[c] + i];
		return out;
	}

	/** The room above the floor of the cell at (x, y, z) in blocks, or 0 when there is no cell. */
	public double clearance(int x, int y, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		int k = p == null ? -1 : p.find(x, y, z);
		return k < 0 ? 0 : (p.clear[k] & 0xFF) / (double) BlockInfo.UNIT;
	}

	/** The floor height of the cell at (x, y, z) in blocks above y, or -1 when there is no cell. */
	public double floor(int x, int y, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		int k = p == null ? -1 : p.find(x, y, z);
		return k < 0 ? -1 : p.floor[k] / (double) BlockInfo.UNIT;
	}

	/**
	 * The cell a walker whose feet block is (x, y, z) stands in: that block, or the one above or below it (a farmland floor, a slab), else
	 * one of the 8 around it at those heights. {@link #NONE} when there is none (the walker is off the map: below its band, or in a block).
	 */
	public long standCell(int x, int y, int z) {
		for (int dy : new int[] {0, 1, -1}) if (isCell(x, y + dy, z)) return cell(x, y + dy, z);
		for (int dy : new int[] {0, 1, -1}) {
			for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (isCell(x + dx, y + dy, z + dz)) return cell(x + dx, y + dy, z + dz);
		}
		return NONE;
	}

	/** Every move out of the cell at (x, y, z) (packed with {@link #cell}); nothing when there is no cell there. */
	public void moves(int x, int y, int z, LongConsumer out) {
		WalkPiece pa = at(x >> 4, z >> 4);
		int ka = pa == null ? -1 : pa.find(x, y, z);
		if (ka < 0) return;
		for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
			int bx = x + dx, bz = z + dz;
			if (dx == 0 && dz == 0) {
				int c = WalkPiece.column(x, z);
				for (int kb = pa.colStart[c]; kb < pa.colStart[c + 1]; kb++) if (MoveRules.climb(pa, ka, kb)) out.accept(cell(x, pa.y[kb], z));
				continue;
			}
			WalkPiece pb = at(bx >> 4, bz >> 4);
			if (pb == null) continue;
			int c = WalkPiece.column(bx, bz);
			for (int kb = pb.colStart[c]; kb < pb.colStart[c + 1]; kb++) {
				int dy = pb.y[kb] - y;
				if (dy < -2 || dy > 1) continue;
				if (MoveRules.step(this, pa, ka, x, z, pb, kb, bx, bz)) out.accept(cell(bx, pb.y[kb], bz));
			}
		}
	}

	/** True when a villager can move from the cell at a to the cell at b in one move. */
	public boolean canMove(int ax, int ay, int az, int bx, int by, int bz) {
		long want = cell(bx, by, bz);
		boolean[] found = {false};
		moves(ax, ay, az, c -> {
			if (c == want) found[0] = true;
		});
		return found[0];
	}

	/** The region (cells connected within one piece) of the cell at (x, y, z), or -1. Tests read it. */
	public int region(int x, int y, int z) {
		WalkPiece p = at(x >> 4, z >> 4);
		int k = p == null ? -1 : p.find(x, y, z);
		return k < 0 ? -1 : p.region[k];
	}

	// ---- classification

	private static Ground baseKind(byte raw) {
		return switch (raw & 7) {
			case WalkPiece.BUILT -> (raw & WalkPiece.HOLLOW) != 0 ? Ground.BRIDGE : Ground.ROAD;
			case WalkPiece.WATER -> Ground.WATER;
			case WalkPiece.DOOR -> Ground.DOOR;
			case WalkPiece.GATE -> Ground.GATE;
			case WalkPiece.LADDER -> Ground.LADDER;
			default -> (raw & WalkPiece.CAVE) != 0 ? Ground.CAVE : Ground.GROUND; // road-like natural ground is classified against the ground around it
		};
	}

	/** A piece was added or dropped: the road-like ground of its neighbours' edges is classified again. */
	private void refreshEdges(int cx, int cz) {
		int a = GroundClass.AROUND;
		refreshArea(cx * 16 - a, cz * 16 - a, cx * 16 + 15 + a, cz * 16 + 15 + a);
	}

	/** Classifies the road-like natural cells of the columns in the box again; refreshes the region prices of the pieces touched. */
	private void refreshArea(int minX, int minZ, int maxX, int maxZ) {
		for (int pcz = minZ >> 4; pcz <= maxZ >> 4; pcz++) for (int pcx = minX >> 4; pcx <= maxX >> 4; pcx++) {
			WalkPiece p = at(pcx, pcz);
			if (p == null) continue;
			boolean changed = false;
			int x0 = Math.max(minX, pcx * 16), x1 = Math.min(maxX, pcx * 16 + 15);
			int z0 = Math.max(minZ, pcz * 16), z1 = Math.min(maxZ, pcz * 16 + 15);
			for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
				int c = WalkPiece.column(x, z);
				for (int k = p.colStart[c]; k < p.colStart[c + 1]; k++) {
					if (p.cls(k) != WalkPiece.ROADLIKE || (p.raw[k] & WalkPiece.CAVE) != 0) continue;
					byte kind = (byte) (differsAround(x, p.y[k], z, p.id[k]) ? Ground.ROAD : Ground.GROUND).ordinal();
					if (p.kind[k] != kind) {
						p.kind[k] = kind;
						changed = true;
					}
				}
			}
			if (changed) regions(p);
		}
	}

	/** True when the ground the cell stands on is not the most common ground of the cells around it at about its height. */
	private boolean differsAround(int x, int y, int z, int id) {
		int n = 0, r = GroundClass.AROUND;
		for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
			WalkPiece q = at((x + dx) >> 4, (z + dz) >> 4);
			if (q == null) continue;
			int c = WalkPiece.column(x + dx, z + dz);
			int best = -1, bestD = 3;
			for (int k = q.colStart[c]; k < q.colStart[c + 1]; k++) {
				int d = Math.abs(q.y[k] - y);
				if (d < bestD) {
					bestD = d;
					best = k;
				}
			}
			if (best >= 0) scratch[n++] = q.id[best];
		}
		return GroundClass.differs(id, scratch, n);
	}

	// ---- regions

	/**
	 * Numbers the cells connected within the piece (moves both ways count) that are priced alike: road (with bridges, doors, gates and
	 * ladders), ground, water, or cave. A road through a chunk is a region of its own, and so is a pond.
	 */
	private void regions(WalkPiece p) {
		// the regions are numbered afresh: links other pieces cached into this one (they read its version) must be worked out again
		p.version = ++versions;
		int n = p.cellCount();
		java.util.Arrays.fill(p.region, (short) -1);
		int count = 0;
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		int bx0 = p.cx * 16, bz0 = p.cz * 16;
		for (int k0 = 0; k0 < n; k0++) {
			if (p.region[k0] >= 0) continue;
			short r = (short) count++;
			p.region[k0] = r;
			queue.add(k0);
			while (!queue.isEmpty()) {
				int ka = queue.poll();
				int ca = colOf(p, ka);
				int ax = bx0 + (ca & 15), az = bz0 + (ca >> 4);
				for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
					int bx = ax + dx, bz = az + dz;
					if ((bx >> 4) != p.cx || (bz >> 4) != p.cz) continue;
					int c = WalkPiece.column(bx, bz);
					for (int kb = p.colStart[c]; kb < p.colStart[c + 1]; kb++) {
						if (p.region[kb] >= 0 || priceClass(p, kb) != priceClass(p, ka)) continue;
						boolean link;
						if (dx == 0 && dz == 0) link = MoveRules.climb(p, ka, kb) || MoveRules.climb(p, kb, ka);
						else link = MoveRules.step(this, p, ka, ax, az, p, kb, bx, bz) || MoveRules.step(this, p, kb, bx, bz, p, ka, ax, az);
						if (link) {
							p.region[kb] = r;
							queue.add(kb);
						}
					}
				}
			}
		}
		p.regionCount = count;
		// the regions next to each other inside the piece (a road through the grass): pairs, both ways counted once
		java.util.Set<Long> pairs = new java.util.HashSet<>();
		for (int ka = 0; ka < n; ka++) {
			int ca = colOf(p, ka);
			int ax = bx0 + (ca & 15), az = bz0 + (ca >> 4);
			for (int dz = 0; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
				if (dz == 0 && dx < 0) continue; // each pair of columns once
				int bx = ax + dx, bz = az + dz;
				if ((bx >> 4) != p.cx || (bz >> 4) != p.cz) continue;
				int c = WalkPiece.column(bx, bz);
				for (int kb = p.colStart[c]; kb < p.colStart[c + 1]; kb++) {
					int ra = p.region[ka], rb = p.region[kb];
					if (ra == rb) continue;
					boolean link;
					if (dx == 0 && dz == 0) link = MoveRules.climb(p, ka, kb) || MoveRules.climb(p, kb, ka);
					else link = MoveRules.step(this, p, ka, ax, az, p, kb, bx, bz) || MoveRules.step(this, p, kb, bx, bz, p, ka, ax, az);
					if (link) pairs.add(((long) Math.min(ra, rb) << 32) | Math.max(ra, rb));
				}
			}
		}
		p.innerLinks = new int[pairs.size() * 2];
		int i = 0;
		for (long pr : pairs) {
			p.innerLinks[i++] = (int) (pr >>> 32);
			p.innerLinks[i++] = (int) pr;
		}
		p.links = null;
		p.linksStamp = Long.MIN_VALUE;
		regionPrices(p);
	}

	/** 0 road-priced, 1 ground, 2 water, 3 cave. */
	static int priceClass(WalkPiece p, int k) {
		Ground g = KINDS[p.kind[k]];
		return g == Ground.WATER ? 2 : g == Ground.CAVE ? 3 : g == Ground.GROUND ? 1 : 0;
	}

	/** Water or cave regions ({@link #priceClass} 2 or 3): only entered when there is no dry way on the surface. */
	static boolean dearClass(int priceClass) { return priceClass >= 2; }

	private static void regionPrices(WalkPiece p) {
		p.regionClass = new byte[p.regionCount];
		for (int k = 0; k < p.cellCount(); k++) if (p.region[k] >= 0) p.regionClass[p.region[k]] = (byte) priceClass(p, k);
	}

	/** The column index of cell k (binary search over the column starts). */
	static int colOf(WalkPiece p, int k) {
		int lo = 0, hi = 255;
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			if (p.colStart[mid] <= k) lo = mid;
			else hi = mid - 1;
		}
		return lo;
	}
}
