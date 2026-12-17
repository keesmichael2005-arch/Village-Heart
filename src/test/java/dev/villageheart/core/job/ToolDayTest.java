package dev.villageheart.core.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import dev.villageheart.core.guard.Shift;
import dev.villageheart.core.heart.ActivityKind;
import dev.villageheart.core.job.ToolDay.Evening;
import dev.villageheart.core.job.ToolDay.Morning;
import dev.villageheart.core.tavern.TavernEvening;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.WorkerStatus;
import org.junit.jupiter.api.Test;

/** Evening the tool goes home, morning it comes back out, and a death sends it home while the cargo drops. */
class ToolDayTest {
	@Test
	void needsChestIsAppended() {
		// appended after the values that came before it; #61 appended NEEDS_FEED after it in turn
		assertEquals(WorkerStatus.NEEDS_CHEST, WorkerStatus.values()[WorkerStatus.values().length - 2]);
		assertEquals(ActivityKind.NEEDS_CHEST, ActivityKind.values()[41]); // #116 appended AT_TAVERN and CHEERFUL after NEEDS_FEED, #52 NO_BOW after them
	}

	@Test
	void morningTakesTheToolAndEveningPutsItBack() {
		assertEquals(Morning.TAKE, ToolDay.morning(false, true));
		assertEquals(Morning.ALREADY, ToolDay.morning(true, true));
		assertEquals(Morning.NONE, ToolDay.morning(false, false));
		assertEquals(Evening.RETURN_THEN_DUMP, ToolDay.evening(true, true));
		assertEquals(Evening.STAY_THEN_DUMP, ToolDay.evening(true, false));
		assertEquals(Evening.DUMP, ToolDay.evening(false, true));
	}

	/** The tool goes back in the worker's own evening (#116): from 10000 with a tavern in the village, from 11000 without. */
	@Test
	void theToolGoesBackInTheWorkersOwnEvening() {
		for (TavernEvening.Plan plan : TavernEvening.Plan.values()) {
			assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.WORK_END - 1, plan)), "at work: " + plan);
			assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.WORK_END + 500, plan)), "the meeting: " + plan);
			assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.SLEEP_START + 2_000, plan)), "asleep: " + plan);
		}
		// without a tavern: the meeting until 11000, the walk home until 12000, as before
		assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.TAVERN_MEET_END, TavernEvening.Plan.NO_TAVERN)));
		assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.HOME_START - 1, TavernEvening.Plan.NO_TAVERN)));
		assertTrue(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.HOME_START, TavernEvening.Plan.NO_TAVERN)));
		assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.SLEEP_START, TavernEvening.Plan.NO_TAVERN)));
		// with one: the meeting ends at 10000 for the goer and the home-goer alike
		for (TavernEvening.Plan plan : new TavernEvening.Plan[] {TavernEvening.Plan.TAVERN, TavernEvening.Plan.HOME}) {
			assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.TAVERN_MEET_END - 1, plan)), "the meeting: " + plan);
			assertTrue(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.TAVERN_MEET_END, plan)), "from 10000: " + plan);
			assertTrue(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.HOME_START, plan)), "at 11000: " + plan);
		}
		assertTrue(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.TAVERN_LEAVE - 1, TavernEvening.Plan.TAVERN)), "the goer until 13000");
		assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.TAVERN_LEAVE, TavernEvening.Plan.TAVERN)), "the goer in bed");
		assertFalse(ToolDay.returnsTool(TavernEvening.phaseAt(Balance.SLEEP_START, TavernEvening.Plan.HOME)), "the home-goer in bed");
		assertFalse(ToolDay.returnsTool(DayPhase.WAKE));
		assertFalse(ToolDay.returnsTool(DayPhase.WORK));
	}

	@Test
	void deathSendsTheToolHomeAndDropsTheCargo() {
		ToolDay.Death d = ToolDay.onDeath(true);
		assertTrue(d.toolToChest());
		assertTrue(d.dropCargo());
		assertFalse(ToolDay.onDeath(false).toolToChest());
	}

	@Test
	void aNightGuardHandsGearInAtDawnAndADayGuardAtDusk() {
		assertTrue(ToolDay.guardHandsIn(Shift.NIGHT, 0));
		assertFalse(ToolDay.guardHandsIn(Shift.NIGHT, Balance.WORK_START + 100));
		assertTrue(ToolDay.guardHandsIn(Shift.DAY, Balance.GUARD_DUTY_TICKS));
		assertFalse(ToolDay.guardHandsIn(Shift.DAY, Balance.WORK_START));
	}
}
