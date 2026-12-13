package dev.villageheart.core.walk;

import dev.villageheart.core.Balance;

/**
 * The moves between walk map cells. A step goes to one of the 8 columns around: up at most 1.125 blocks (a stair, a slab, a full block
 * with a jump), down less than {@code PATH_MAX_DROP + 1} blocks (a drop of two or more is never a step), with room for the body over both
 * columns while it goes up or down. A diagonal step needs room in both columns beside it at about the same height, never cuts past water
 * on a dry step, and never goes into or out of a door, a gate or a ladder. A climb goes straight up or down a ladder, vine or scaffolding.
 * Nothing hangs from one ladder cell to another sideways, and a ladder is got onto at its foot or from above.
 */
public final class MoveRules {
	/** The highest step up, in sixteenths (a full block, plus the 1/16 of farmland or a path). */
	static final int MAX_RISE = 18;

	private MoveRules() {}

	/** The highest drop, in sixteenths: just under {@code PATH_MAX_DROP + 1} blocks. */
	static int maxDrop() { return (Balance.PATH_MAX_DROP + 1) * BlockInfo.UNIT - 1; }

	/** The pieces of a map (or of a planner's search box), by chunk. */
	interface Pieces {
		WalkPiece at(int cx, int cz);
	}

	/**
	 * True when a villager can step from cell {@code ka} of {@code pa} in column (ax, az) to cell {@code kb} of {@code pb} in the column
	 * next to it (bx, bz).
	 */
	static boolean step(Pieces pieces, WalkPiece pa, int ka, int ax, int az, WalkPiece pb, int kb, int bx, int bz) {
		int sa = pa.stand(ka), sb = pb.stand(kb);
		int rise = sb - sa;
		if (rise > MAX_RISE || -rise > maxDrop()) return false;
		if ((pa.clear[ka] & 0xFF) < Math.max(0, rise) + PieceBuilder.BODY) return false;
		if ((pb.clear[kb] & 0xFF) < Math.max(0, -rise) + PieceBuilder.BODY) return false;
		boolean ha = pa.hanging(ka), hb = pb.hanging(kb);
		if (ha && hb) return false; // nothing under the feet at either end: no sideways move between two ladder cells
		if (hb && rise > 0) return false; // a ladder is got onto at its foot or from above, never with a jump at its side
		int dx = bx - ax, dz = bz - az;
		if (dx == 0 || dz == 0) return true;
		int ca = pa.cls(ka), cb = pb.cls(kb);
		if (straightOnly(ca) || straightOnly(cb)) return false;
		boolean wetEnd = cb == WalkPiece.WATER;
		int lo = Math.min(sa, sb), hi = Math.max(sa, sb);
		return sideOpen(pieces, bx, az, lo, hi, wetEnd) && sideOpen(pieces, ax, bz, lo, hi, wetEnd);
	}

	/** A climb from cell {@code ka} straight up or down to cell {@code kb} of the same column (the same piece). */
	static boolean climb(WalkPiece p, int ka, int kb) {
		int dy = p.y[kb] - p.y[ka];
		if (dy == 1) return (p.raw[ka] & WalkPiece.CLIMB) != 0;
		if (dy == -1) return (p.raw[kb] & WalkPiece.CLIMB) != 0;
		return false;
	}

	private static boolean straightOnly(int cls) { return cls == WalkPiece.DOOR || cls == WalkPiece.GATE || cls == WalkPiece.LADDER; }

	/** A column beside a diagonal step: a cell at about the step's height with room for the body over the whole step. */
	private static boolean sideOpen(Pieces pieces, int x, int z, int lo, int hi, boolean wetEnd) {
		WalkPiece p = pieces.at(x >> 4, z >> 4);
		if (p == null) return false;
		int c = WalkPiece.column(x, z);
		for (int k = p.colStart[c], e = p.colStart[c + 1]; k < e; k++) {
			int s = p.stand(k);
			if (s > lo + 8 || s < lo - maxDrop()) continue;
			if (s + (p.clear[k] & 0xFF) < hi + PieceBuilder.BODY) continue;
			int cls = p.cls(k);
			if (straightOnly(cls)) return false;
			if (cls == WalkPiece.WATER && !wetEnd) return false; // a dry diagonal step never cuts past water: the body clips the corner and falls in
			return true;
		}
		return false;
	}
}
