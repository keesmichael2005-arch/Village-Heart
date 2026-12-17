package dev.villageheart.core.raid;

import dev.villageheart.core.Balance;
import dev.villageheart.core.worker.DayPhase;

/**
 * #112 (Kees, 2026-12-18): when a raid is won or a zombie siege ends with the village standing, the hired workers that were sheltering
 * come out, walk to the village bell and celebrate there for {@link Balance#CELEBRATE_TICKS} (about 30 seconds, from when they get there),
 * as vanilla villagers do after a raid, then go back to their day. Not during a new threat, not when it is time to go home or to bed,
 * and a guard on duty stays on duty.
 */
public final class Celebration {
	/** The worker has not reached the bell yet. */
	public static final long NOT_YET = Long.MIN_VALUE;

	private Celebration() {}

	/** Only a won raid is celebrated; a lost, stopped or vanished one is not. (A siege that ends is always celebrated.) */
	public static boolean afterRaid(RaidOutcome outcome) { return outcome == RaidOutcome.VICTORY; }

	/** Who comes out: a hired worker that was sheltering when the threat ended. A guard never shelters and stays on duty. */
	public static boolean joins(boolean sheltering, boolean guard) { return sheltering && !guard; }

	/**
	 * Whether a celebration that began when the threat ended at {@code endedAt} goes on at {@code now}: on the way to the bell for at most
	 * {@link Balance#CELEBRATE_WALK_TICKS}, then {@link Balance#CELEBRATE_TICKS} at it. False ends it for good.
	 */
	public static boolean goesOn(long endedAt, long arrivedAt, long now, boolean underAttack, DayPhase phase, boolean asleep) {
		if (underAttack || asleep || phase == DayPhase.SLEEP || phase == DayPhase.GO_HOME) return false;
		if (arrivedAt == NOT_YET) return now - endedAt < Balance.CELEBRATE_WALK_TICKS;
		return now - arrivedAt < Balance.CELEBRATE_TICKS;
	}
}
