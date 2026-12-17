package dev.villageheart.core.worker;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MeetingRulesTest {
	@Test
	void aSleeperStaysInBedForTheMeetingAndTheWalkHome() {
		assertTrue(MeetingRules.stayAsleep(DayPhase.MEET, true));
		assertTrue(MeetingRules.stayAsleep(DayPhase.GO_HOME, true));
		assertFalse(MeetingRules.stayAsleep(DayPhase.MEET, false));
		assertFalse(MeetingRules.stayAsleep(DayPhase.WAKE, true));
		assertFalse(MeetingRules.stayAsleep(DayPhase.WORK, true));
		assertFalse(MeetingRules.stayAsleep(DayPhase.SLEEP, true));
	}

	/** #116: a goer that went to bed early is not woken for the tavern. */
	@Test
	void aSleeperStaysInBedThroughTheTavernHours() {
		assertTrue(MeetingRules.stayAsleep(DayPhase.TAVERN, true));
		assertFalse(MeetingRules.stayAsleep(DayPhase.TAVERN, false));
	}
}
