package dev.villageheart.core.site;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import org.junit.jupiter.api.Test;

/** The walk-home clock for a new tree. */
class FlagDayTest {
	@Test
	void aBlockIsTenTicks() {
		assertEquals(0, FlagDay.walkTicks(0));
		assertEquals(10, FlagDay.walkTicks(1));
		assertEquals(25, FlagDay.walkTicks(2.5));
	}

	@Test
	void aShortWalkLeavesTheLumberDay() {
		assertEquals(Balance.LUMBER_LAST_FELL, FlagDay.treeCutoff(0));
		assertEquals(Balance.LUMBER_LAST_FELL, FlagDay.treeCutoff(10), "100 ticks of walking still ends after 5000");
		assertTrue(FlagDay.newTree(4999, 0));
		assertFalse(FlagDay.newTree(5000, 0));
		assertTrue(FlagDay.newTree(4999, 10));
	}

	@Test
	void aLongWalkStopsANewTreeEarlier() {
		// 700 blocks is 7000 ticks. Work ends at the meeting, 9000, so 9000 - 7000 = 2000, which is before 5000.
		assertEquals(2000, FlagDay.treeCutoff(700));
		assertTrue(FlagDay.newTree(1999, 700));
		assertFalse(FlagDay.newTree(2000, 700));
		assertFalse(FlagDay.newTree(4999, 700), "the earlier of the two limits wins");
	}
}
