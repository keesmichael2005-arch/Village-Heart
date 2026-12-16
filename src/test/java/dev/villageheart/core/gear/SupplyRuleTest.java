package dev.villageheart.core.gear;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.job.ToolRequirement.Mode;
import org.junit.jupiter.api.Test;

class SupplyRuleTest {
	@Test
	void withoutASmithItMayAlwaysStart() {
		assertTrue(SupplyRule.selfCraftMayStart(false, SlotState.WORN, Mode.BONUS, 0));
		assertTrue(SupplyRule.selfCraftMayStart(false, SlotState.MISSING, Mode.REQUIRED, 0));
	}

	@Test
	void withASmithOnlyAfterTheFallback() {
		assertFalse(SupplyRule.selfCraftMayStart(true, SlotState.MISSING, Mode.REQUIRED, 2999));
		assertTrue(SupplyRule.selfCraftMayStart(true, SlotState.MISSING, Mode.REQUIRED, 3000));
		assertFalse(SupplyRule.selfCraftMayStart(true, SlotState.WORN, Mode.REQUIRED, 99_999));
		assertFalse(SupplyRule.selfCraftMayStart(true, SlotState.MISSING, Mode.BONUS, 99_999));
	}

	@Test
	void theFallbackClockWaitsWhileASmithWorks() {
		assertEquals(20, SupplyRule.nextOpenTicks(0, true, false, 20));
		assertEquals(1500, SupplyRule.nextOpenTicks(1500, true, true, 20), "a busy smith pauses the clock, it does not reset it");
		assertEquals(1520, SupplyRule.nextOpenTicks(1500, true, false, 20), "the clock runs again once the smith is not working");
		assertEquals(0, SupplyRule.nextOpenTicks(2999, false, false, 20), "an order or a tool resets it");
		assertEquals(0, SupplyRule.nextOpenTicks(2999, false, true, 20));
	}

	@Test
	void aSmithWorksTowardsAToolOnlyWhenItCanMakeIt() {
		assertTrue(SupplyRule.smithWorking(true, false, true, true));
		assertFalse(SupplyRule.smithWorking(false, false, true, true), "idle");
		assertFalse(SupplyRule.smithWorking(true, true, true, true), "stuck on a walk");
		assertFalse(SupplyRule.smithWorking(true, false, false, true), "too hungry to work");
		assertFalse(SupplyRule.smithWorking(true, false, true, false), "nothing to make it from");
	}
}
