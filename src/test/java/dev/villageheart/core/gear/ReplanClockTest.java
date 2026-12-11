package dev.villageheart.core.gear;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ReplanClockTest {
	private static final long INTERVAL = 20;

	@Test
	void noDecisionYetPlansAtOnce() {
		assertTrue(ReplanClock.due(false, 5_000, 4_999, INTERVAL));
	}

	@Test
	void plansAgainOnceTheIntervalHasPassed() {
		assertFalse(ReplanClock.due(true, 5_019, 5_000, INTERVAL));
		assertTrue(ReplanClock.due(true, 5_020, 5_000, INTERVAL));
	}

	/** #64: a reset to NOW with a decision still set must plan on the next tick. now - Long.MIN_VALUE overflows to a negative number. */
	@Test
	void aResetToNowPlansOnTheNextTickEvenWithADecision() {
		assertTrue(ReplanClock.due(true, 5_000, ReplanClock.NOW, INTERVAL));
		assertTrue(ReplanClock.due(true, 0, ReplanClock.NOW, INTERVAL));
		assertTrue(ReplanClock.due(true, Long.MAX_VALUE / 2, ReplanClock.NOW, INTERVAL));
	}
}
