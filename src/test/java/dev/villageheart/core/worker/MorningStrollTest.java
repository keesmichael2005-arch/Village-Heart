package dev.villageheart.core.worker;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import org.junit.jupiter.api.Test;

/** #29: the morning stroll stays within the radius of the job block. */
class MorningStrollTest {
	private static final int R = Balance.MORNING_STROLL_RADIUS;

	@Test
	void aSpotInsideTheRadiusIsTakenOneOutsideIsNot() {
		assertTrue(MorningStroll.allowed(10.5, 10.5, 10.5 + R, 10.5), "on the edge");
		assertTrue(MorningStroll.allowed(10.5, 10.5, 13.5, 14.5));
		assertFalse(MorningStroll.allowed(10.5, 10.5, 10.5 + R + 0.5, 10.5));
		assertFalse(MorningStroll.allowed(10.5, 10.5, 10.5 + R, 10.5 + 1), "a corner beyond the circle");
	}

	@Test
	void farOffItWalksBackFirst() {
		assertFalse(MorningStroll.tooFar(0, 0, R - 1, 0));
		assertTrue(MorningStroll.tooFar(0, 0, R + 1, 0));
		assertTrue(MorningStroll.tooFar(0, 0, 30, 30), "where vanilla's stroll left them");
	}
}
