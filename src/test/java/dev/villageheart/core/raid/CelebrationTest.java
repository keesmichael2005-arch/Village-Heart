package dev.villageheart.core.raid;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.worker.DayPhase;
import org.junit.jupiter.api.Test;

/** #112 (Kees, 2026-12-18): sheltered workers celebrate at the bell for about 30 seconds after a raid is won or a siege ends. */
class CelebrationTest {
	private static final long END = 10_000;

	@Test
	void onlyAWonRaidIsCelebrated() {
		assertTrue(Celebration.afterRaid(RaidOutcome.VICTORY));
		assertFalse(Celebration.afterRaid(RaidOutcome.LOSS));
		assertFalse(Celebration.afterRaid(RaidOutcome.STOPPED));
		assertFalse(Celebration.afterRaid(RaidOutcome.GONE));
	}

	@Test
	void shelteredWorkersJoinGuardsDoNot() {
		assertTrue(Celebration.joins(true, false));
		assertFalse(Celebration.joins(false, false), "a worker that was not sheltering (away, asleep at home) is left alone");
		assertFalse(Celebration.joins(true, true), "a guard on duty stays on duty");
		assertFalse(Celebration.joins(false, true));
	}

	@Test
	void thirtySecondsFromArrivingAtTheBell() {
		long arrived = END + 300;
		assertEquals(600, Balance.CELEBRATE_TICKS, "about 30 seconds");
		assertTrue(Celebration.goesOn(END, arrived, arrived, false, DayPhase.WORK, false));
		assertTrue(Celebration.goesOn(END, arrived, arrived + Balance.CELEBRATE_TICKS - 1, false, DayPhase.WORK, false));
		assertFalse(Celebration.goesOn(END, arrived, arrived + Balance.CELEBRATE_TICKS, false, DayPhase.WORK, false), "back to work");
	}

	@Test
	void theWalkToTheBellHasALimit() {
		assertTrue(Celebration.goesOn(END, Celebration.NOT_YET, END, false, DayPhase.WORK, false));
		assertTrue(Celebration.goesOn(END, Celebration.NOT_YET, END + Balance.CELEBRATE_WALK_TICKS - 1, false, DayPhase.WORK, false));
		assertFalse(Celebration.goesOn(END, Celebration.NOT_YET, END + Balance.CELEBRATE_WALK_TICKS, false, DayPhase.WORK, false), "a bell it cannot reach");
	}

	@Test
	void notDuringANewThreat() {
		assertFalse(Celebration.goesOn(END, END + 10, END + 20, true, DayPhase.WORK, false));
		assertFalse(Celebration.goesOn(END, Celebration.NOT_YET, END + 20, true, DayPhase.WORK, false));
	}

	@Test
	void notWhenItIsTimeForBed() {
		assertFalse(Celebration.goesOn(END, END + 10, END + 20, false, DayPhase.SLEEP, false));
		assertFalse(Celebration.goesOn(END, END + 10, END + 20, false, DayPhase.GO_HOME, false), "the walk home and dinner stay on the clock");
		assertFalse(Celebration.goesOn(END, END + 10, END + 20, false, DayPhase.WORK, true), "a sleeper stays asleep");
	}

	@Test
	void anEveningAtTheTavernIsFine() {
		assertTrue(Celebration.goesOn(END, END + 10, END + 20, false, DayPhase.TAVERN, false), "#116: the tavern-goer celebrates, then goes on to the tavern");
	}

	@Test
	void theMorningAndTheMeetingAreFine() {
		assertTrue(Celebration.goesOn(END, END + 10, END + 20, false, DayPhase.WAKE, false));
		assertTrue(Celebration.goesOn(END, END + 10, END + 20, false, DayPhase.MEET, false));
	}
}
