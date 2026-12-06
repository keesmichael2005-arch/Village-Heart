package dev.villageheart.core.path;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;

/**
 * Hired walk clocks: no total-time cap, stall with no 1-block move is stuck, then keep trying.
 */
public final class DestinationWalk {
	public enum State { WALKING, ARRIVED, STUCK }

	private Destination dest;
	private long start;
	private long movedAt;
	private Pos lastBlock;
	private boolean stuckReported;

	public void begin(Destination dest, long now) {
		this.dest = dest;
		this.start = now;
		this.movedAt = now;
		this.lastBlock = null;
		this.stuckReported = false;
	}

	public boolean active() { return dest != null; }

	public Destination dest() { return dest; }

	public void clear() { dest = null; }

	public State tick(long now, Pos at) {
		if (dest == null) return State.ARRIVED;
		if (at.equals(dest.pos())) return State.ARRIVED;
		if (lastBlock == null) {
			lastBlock = at;
		} else if (chebyshev(at, lastBlock) >= 1) {
			lastBlock = at;
			movedAt = now;
			stuckReported = false;
		}
		if (now - movedAt > Balance.WALK_STALL_TICKS) {
			if (stuckReported) return State.WALKING;
			stuckReported = true;
			movedAt = now;
			return State.STUCK;
		}
		return State.WALKING;
	}

	/**
	 * Fetches, item collects, prep walks, and a golem walk to the Smithy do not abort because they took too long.
	 * Stuck is a stall with no 1-block move, then keep trying.
	 */
	public static boolean jobWalkTimesOut() { return false; }

	/** Unused by the clocks: a walk that is still moving is never stuck for lasting too long. */
	public long startedAt() { return start; }

	private static int chebyshev(Pos a, Pos b) {
		return Math.max(Math.abs(a.x() - b.x()), Math.max(Math.abs(a.y() - b.y()), Math.abs(a.z() - b.z())));
	}
}
