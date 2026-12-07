package dev.villageheart.core.walk;

import java.util.HashMap;
import java.util.Map;

/**
 * The live map of the ground hired villagers plan their walks over: one entry per block column with its walk height and its kind of
 * ground. Built in 16 x 16 chunk pieces where villagers walk and dropped when the chunk unloads. Not saved. A column with no piece is
 * unknown: ordinary ground at any height.
 */
public final class WalkMap implements WalkGrid {
	private static final int SIDE = 16;
	private static final int AREA = SIDE * SIDE;
	private static final byte HOLLOW = (byte) 0x80;
	private static final Top[] TOPS = Top.values();
	private static final Ground[] KINDS = Ground.values();

	private static final class Piece {
		final short[] y = new short[AREA];
		final byte[] top = new byte[AREA];
		final int[] id = new int[AREA];
		final byte[] kind = new byte[AREA];
	}

	private final Map<Long, Piece> pieces = new HashMap<>();
	private final int[] scratch = new int[(2 * GroundClass.AROUND + 1) * (2 * GroundClass.AROUND + 1)];

	public static long key(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

	public static int keyX(long key) { return (int) (key >> 32); }

	public static int keyZ(long key) { return (int) key; }

	/** The packed raw top of a column: what {@link #putPiece} takes. */
	public static byte encode(Top top, boolean hollow) { return (byte) (top.ordinal() | (hollow ? HOLLOW : 0)); }

	public boolean has(int cx, int cz) { return pieces.containsKey(key(cx, cz)); }

	public int pieceCount() { return pieces.size(); }

	/** The keys ({@link #key}) of the pieces held now, a copy. */
	public long[] pieceKeys() {
		long[] out = new long[pieces.size()];
		int i = 0;
		for (long k : pieces.keySet()) out[i++] = k;
		return out;
	}

	public void clear() { pieces.clear(); }

	/** Forgets a piece (its chunk unloaded): its columns are unknown again. */
	public void drop(int cx, int cz) {
		if (pieces.remove(key(cx, cz)) != null) refreshArea(cx * SIDE - GroundClass.AROUND, cz * SIDE - GroundClass.AROUND,
				cx * SIDE + SIDE - 1 + GroundClass.AROUND, cz * SIDE + SIDE - 1 + GroundClass.AROUND);
	}

	/**
	 * Adds (or replaces) the piece of chunk {@code (cx, cz)}. The arrays hold the 256 columns in the order {@code (z & 15) * 16 + (x & 15)}.
	 *
	 * @param y   walk heights (feet y)
	 * @param top raw tops, {@link #encode}
	 * @param id  top block ids (only compared with each other)
	 */
	public void putPiece(int cx, int cz, short[] y, byte[] top, int[] id) {
		Piece p = new Piece();
		System.arraycopy(y, 0, p.y, 0, AREA);
		System.arraycopy(top, 0, p.top, 0, AREA);
		System.arraycopy(id, 0, p.id, 0, AREA);
		pieces.put(key(cx, cz), p);
		refreshArea(cx * SIDE - GroundClass.AROUND, cz * SIDE - GroundClass.AROUND,
				cx * SIDE + SIDE - 1 + GroundClass.AROUND, cz * SIDE + SIDE - 1 + GroundClass.AROUND);
	}

	/**
	 * Updates one column of a piece the map holds (a block changed there, or the sweep read it again). Does nothing for a column whose
	 * piece is not held.
	 *
	 * @return true when anything of the column changed
	 */
	public boolean setColumn(int x, int z, int y, Top top, boolean hollow, int id) {
		Piece p = pieces.get(key(x >> 4, z >> 4));
		if (p == null) return false;
		int i = index(x, z);
		byte raw = encode(top, hollow);
		if (p.y[i] == (short) y && p.top[i] == raw && p.id[i] == id) return false;
		boolean idChanged = p.id[i] != id;
		p.y[i] = (short) y;
		p.top[i] = raw;
		p.id[i] = id;
		// another top block changes what is most common around it: the 9 x 9 around it is classified again
		if (idChanged) refreshArea(x - GroundClass.AROUND, z - GroundClass.AROUND, x + GroundClass.AROUND, z + GroundClass.AROUND);
		else refreshColumn(p, x, z);
		return true;
	}

	@Override
	public Ground kind(int x, int z) {
		Piece p = pieces.get(key(x >> 4, z >> 4));
		return p == null ? Ground.GROUND : KINDS[p.kind[index(x, z)]];
	}

	@Override
	public int y(int x, int z) {
		Piece p = pieces.get(key(x >> 4, z >> 4));
		return p == null ? UNKNOWN_Y : p.y[index(x, z)];
	}

	/** True when the column's piece is held. */
	public boolean known(int x, int z) { return pieces.containsKey(key(x >> 4, z >> 4)); }

	private void refreshArea(int minX, int minZ, int maxX, int maxZ) {
		for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
			Piece p = pieces.get(key(x >> 4, z >> 4));
			if (p != null) refreshColumn(p, x, z);
		}
	}

	private void refreshColumn(Piece p, int x, int z) {
		int i = index(x, z);
		byte raw = p.top[i];
		Top top = TOPS[raw & 0x7F];
		boolean hollow = (raw & HOLLOW) != 0;
		boolean differs = top == Top.NATURAL_ROADLIKE && differsAround(x, z, p.id[i]);
		p.kind[i] = (byte) GroundClass.classify(top, hollow, differs).ordinal();
	}

	private boolean differsAround(int x, int z, int id) {
		int n = 0, r = GroundClass.AROUND;
		for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
			Piece q = pieces.get(key((x + dx) >> 4, (z + dz) >> 4));
			if (q != null) scratch[n++] = q.id[index(x + dx, z + dz)];
		}
		return GroundClass.differs(id, scratch, n);
	}

	private static int index(int x, int z) { return ((z & 15) << 4) | (x & 15); }
}
