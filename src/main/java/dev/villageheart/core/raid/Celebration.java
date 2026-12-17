package dev.villageheart.core.raid;

import dev.villageheart.core.worker.DayPhase;

/** #112: who celebrates at the bell after a threat, and for how long. Stub: the rules come in the next commit. */
public final class Celebration {
	/** The worker has not reached the bell yet. */
	public static final long NOT_YET = Long.MIN_VALUE;

	private Celebration() {}

	public static boolean afterRaid(RaidOutcome outcome) { return false; }

	public static boolean joins(boolean sheltering, boolean guard) { return false; }

	public static boolean goesOn(long endedAt, long arrivedAt, long now, boolean underAttack, DayPhase phase, boolean asleep) { return false; }
}
