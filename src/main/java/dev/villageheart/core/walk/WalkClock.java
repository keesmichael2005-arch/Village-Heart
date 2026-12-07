package dev.villageheart.core.walk;

import dev.villageheart.core.Balance;

/**
 * The stall clock of a hired walk. There is no total walk time cap: a walker that keeps moving is never stuck, however long the walk.
 * One that has not moved a block (from where it last moved one) in {@link Balance#WALK_STALL_TICKS} is stalled.
 */
public final class WalkClock {
	private double ax, ay, az;
	private boolean anchored;
	private long movedAt;

	/** A new walk, or one that was not ticked for a while: the clock starts again and the next position is the anchor. */
	public void start(long now) {
		anchored = false;
		movedAt = now;
	}

	/** Counts from now again, keeping the anchor (the walker waited on purpose, or a stall was reported). */
	public void restart(long now) { movedAt = now; }

	/**
	 * Where the walker is now.
	 *
	 * @return true when it moved a block or more from the anchor (the anchor moves there and the clock starts again)
	 */
	public boolean observe(double x, double y, double z, long now) {
		double dx = x - ax, dy = y - ay, dz = z - az;
		if (anchored && dx * dx + dy * dy + dz * dz < 1.0) return false;
		ax = x;
		ay = y;
		az = z;
		anchored = true;
		movedAt = now;
		return true;
	}

	/** When the walker last moved a block (or the clock last started). */
	public long movedAt() { return movedAt; }

	public long sinceMoved(long now) { return now - movedAt; }

	/** True when the walker has not moved a block in more than {@link Balance#WALK_STALL_TICKS}. */
	public boolean stalled(long now) { return now - movedAt > Balance.WALK_STALL_TICKS; }
}
