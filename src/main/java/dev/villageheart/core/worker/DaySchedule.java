package dev.villageheart.core.worker;

import dev.villageheart.core.Balance;

/**
 * Pure day-time to phase mapping: WAKE [0, WORK_START), WORK [WORK_START, WORK_END), MEET [WORK_END, HOME_START),
 * GO_HOME [HOME_START, SLEEP_START), SLEEP [SLEEP_START, DAY_TICKS).
 */
public final class DaySchedule {
	private DaySchedule() {}

	public static DayPhase phaseAt(long dayTime) { return phaseAt(dayTime, Balance.WORK_START); }

	/** The same day for a villager whose work starts at {@code workStart} (#132: an Early Riser or a Night Owl). */
	public static DayPhase phaseAt(long dayTime, int workStart) {
		long t = Math.floorMod(dayTime, (long) Balance.DAY_TICKS);
		if (t < workStart) return DayPhase.WAKE;
		if (t < Balance.WORK_END) return DayPhase.WORK;
		if (t < Balance.HOME_START) return DayPhase.MEET;
		if (t < Balance.SLEEP_START) return DayPhase.GO_HOME;
		return DayPhase.SLEEP;
	}
}
