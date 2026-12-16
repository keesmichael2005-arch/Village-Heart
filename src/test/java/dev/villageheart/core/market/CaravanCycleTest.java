package dev.villageheart.core.market;

import static dev.villageheart.core.market.CaravanClock.Event.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Caravans step 4: prep day, departure, 3 days away, back on the 4th morning (#91). The overworld day index drives it. */
class CaravanCycleTest {
	static long at(long day, int time) { return day * 24000 + time; }

	static CaravanClock.Step step(CaravanClock c, long day, int time) { return c.step(at(day, time), true); }

	@Test
	void prepDepartureThreeDaysAwayAndReturn() {
		CaravanClock c = CaravanClock.initial();
		assertTrue(c.step(at(10, 1500), false).events().isEmpty(), "no merchant, no caravan");
		CaravanClock.Step s = step(c, 10, 500);
		assertTrue(s.events().isEmpty(), "before work starts");
		s = step(s.next(), 10, 1000);
		assertEquals(List.of(PREP), s.events());
		assertEquals(CaravanClock.Phase.PREP, s.next().phase());
		assertEquals(1, s.next().nextTrip());
		assertTrue(step(s.next(), 10, 5000).events().isEmpty(), "once a day");
		s = step(s.next(), 11, 1000);
		assertEquals(List.of(DEPART), s.events());
		assertEquals(CaravanClock.Phase.AWAY, s.next().phase());
		assertEquals(1, s.next().trip());
		assertEquals(3, s.next().daysLeft());
		s = step(s.next(), 12, 1200);
		assertTrue(s.events().isEmpty());
		assertEquals(2, s.next().daysLeft());
		s = step(s.next(), 13, 1000);
		assertTrue(s.events().isEmpty());
		s = step(s.next(), 14, 999);
		assertTrue(s.events().isEmpty(), "back on the morning of the 4th day, at the start of work");
		s = step(s.next(), 14, 1000);
		assertEquals(List.of(RETURN, PREP), s.events(), "the return day is the next prep day");
		assertEquals(CaravanClock.Phase.PREP, s.next().phase());
		s = step(s.next(), 15, 1000);
		assertEquals(List.of(DEPART), s.events());
		assertEquals(2, s.next().trip());
	}

	@Test
	void timeSetBackDoesNotBreakIt() {
		CaravanClock c = step(step(CaravanClock.initial(), 10, 1000).next(), 11, 1000).next(); // away, trip 1
		CaravanClock.Step s = step(c, 3, 2000); // /time set back a week: a day change, counted as one day
		assertTrue(s.events().isEmpty());
		assertEquals(2, s.next().daysLeft());
		s = step(s.next(), 3, 8000);
		assertTrue(s.events().isEmpty(), "the same (earlier) day does not count twice");
		s = step(s.next(), 4, 1000);
		s = step(s.next(), 5, 1000);
		assertEquals(List.of(RETURN, PREP), s.events());
	}

	@Test
	void aJumpForwardCountsEveryDay() {
		CaravanClock c = step(step(CaravanClock.initial(), 10, 1000).next(), 11, 1000).next();
		CaravanClock.Step s = step(c, 20, 1000);
		assertEquals(List.of(RETURN, PREP), s.events());
		assertEquals(9, s.elapsedDays(), "the prices fade by the days that passed");
	}

	@Test
	void noMerchantLeftEndsThePrep() {
		CaravanClock c = step(CaravanClock.initial(), 10, 1000).next();
		CaravanClock.Step s = c.step(at(11, 1000), false);
		assertTrue(s.events().isEmpty());
		assertEquals(CaravanClock.Phase.IDLE, s.next().phase());
		s = s.next().step(at(12, 1000), true);
		assertEquals(List.of(PREP), s.events(), "hiring again starts a prep day");
		assertEquals(1, s.next().nextTrip());
	}
}
