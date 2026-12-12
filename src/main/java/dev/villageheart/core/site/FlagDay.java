package dev.villageheart.core.site;

import dev.villageheart.core.Balance;

/**
 * The walk home from a flag. Straight-line distance times {@link #TICKS_PER_BLOCK}. A short walk leaves the work day as
 * it is. A long one starts no new tree unless the work and the walk both finish before the day ends.
 */
public final class FlagDay {
	public static final int TICKS_PER_BLOCK = 10;

	private FlagDay() {}

	/** Ticks to walk {@code blocks}, rounded up. Zero or less is no walk. */
	public static long walkTicks(double blocks) {
		if (!(blocks > 0)) return 0;
		return (long) Math.ceil(blocks * TICKS_PER_BLOCK - 1e-9);
	}

	public static double blocks(int x, int y, int z, int hx, int hy, int hz) {
		double dx = (double) x - hx, dy = (double) y - hy, dz = (double) z - hz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/**
	 * The latest day time at which a new tree may start: the earlier of {@link Balance#LUMBER_LAST_FELL} and the time
	 * that still leaves the walk home. The caller compares with {@code dayTime < cutoff}.
	 */
	public static long treeCutoff(double blocksHome) {
		long byWalk = Balance.WORK_END - walkTicks(blocksHome);
		return Math.min(Balance.LUMBER_LAST_FELL, byWalk);
	}

	/** A new tree starts when the day time is still before {@link #treeCutoff}. */
	public static boolean newTree(long dayTime, double blocksHome) {
		long t = Math.floorMod(dayTime, (long) Balance.DAY_TICKS);
		return t < treeCutoff(blocksHome);
	}
}
