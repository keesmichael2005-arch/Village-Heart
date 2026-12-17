package dev.villageheart.core.walk;

import dev.villageheart.core.Balance;

/**
 * The stall clock of a hired walk. There is no total walk time cap: a walker that keeps moving is never stuck, however long the walk.
 * One that has not moved a block (from where it last moved one) in {@link Balance#WALK_STALL_TICKS} is stalled.
 *
 * <p>Going back and forth between the same two spots is not moving a block (#67): a walker jumping at a step it cannot get up goes more
 * than a block up from where it stands and back down every jump, and one that gets onto a step's edge and is pushed off again does the
 * same. So a move only counts when it is a block from the last spot it moved to and a block from the spot before that as well. A climb up
 * a ladder, a walk on, or a walk that turns back the way it came gets past both.
 */
public final class WalkClock {
	private double ax, ay, az;
	private boolean anchored;
	/** The spot it moved from to the anchor: coming back there is not a move. */
	private double px, py, pz;
	private boolean hasPrevious;
	private long movedAt;

	/** A new walk, or one that was not ticked for a while: the clock starts again and the next position is the anchor. */
	public void start(long now) {
		anchored = false;
		hasPrevious = false;
		movedAt = now;
	}

	/** Counts from now again, keeping the anchor (the walker waited on purpose, or a stall was reported). */
	public void restart(long now) { movedAt = now; }

	/**
	 * Where the walker is now.
	 *
	 * @return true when it moved a block or more from the anchor and from the spot before it (the anchor moves there and the clock starts
	 *         again)
	 */
	public boolean observe(double x, double y, double z, long now) {
		if (anchored && within(x, y, z, ax, ay, az)) return false;
		if (hasPrevious && within(x, y, z, px, py, pz)) return false;
		if (anchored) {
			px = ax;
			py = ay;
			pz = az;
			hasPrevious = true;
		}
		ax = x;
		ay = y;
		az = z;
		anchored = true;
		movedAt = now;
		return true;
	}

	private static boolean within(double x, double y, double z, double ox, double oy, double oz) {
		double dx = x - ox, dy = y - oy, dz = z - oz;
		return dx * dx + dy * dy + dz * dz < 1.0;
	}

	/** When the walker last moved a block (or the clock last started). */
	public long movedAt() { return movedAt; }

	public long sinceMoved(long now) { return now - movedAt; }

	/** True when the walker has not moved a block in more than {@link Balance#WALK_STALL_TICKS}. */
	public boolean stalled(long now) { return now - movedAt > Balance.WALK_STALL_TICKS; }
}
