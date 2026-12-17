package dev.villageheart.core.guard;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.guard.GuardAlarmRule.Reach;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** #19: which hostiles may raise or hold the guard alarm. Only one with a walkable path to its villager, and one for at most the cap. */
class GuardAlarmRuleTest {
	private static final UUID ZOMBIE = new UUID(1, 1);
	private static final UUID OTHER = new UUID(1, 2);
	private static final UUID VILLAGER = new UUID(2, 1);
	private static final UUID GUARD = new UUID(2, 2);

	/** A path check that counts how often it is asked. */
	private static final class Check implements Supplier<Reach> {
		Reach answer;
		int asked;

		Check(Reach answer) { this.answer = answer; }

		@Override public Reach get() {
			asked++;
			return answer;
		}
	}

	private static boolean refreshAndHold(GuardAlarmRule rule, long now, UUID hostile, UUID target, Supplier<Reach> reach) {
		rule.beginRefresh(now);
		return rule.holds(hostile, target, now, reach);
	}

	@Test
	void aHostileWithNoPathToItsVillagerNeverHolds() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.NO);
		for (long t = 0; t < 4000; t += 20) assertFalse(refreshAndHold(rule, t, ZOMBIE, VILLAGER, check), "tick " + t);
	}

	@Test
	void aHostileWithAPathHolds() {
		var rule = new GuardAlarmRule();
		assertTrue(refreshAndHold(rule, 100, ZOMBIE, VILLAGER, new Check(Reach.YES)));
	}

	@Test
	void oneHostileHoldsAtMostTheCapFromWhenItFirstHeld() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.YES);
		long first = 1000;
		assertEquals(2400, Balance.GUARD_ALARM_HOSTILE_CAP_TICKS, "two minutes");
		for (long t = first; t < first + Balance.GUARD_ALARM_HOSTILE_CAP_TICKS; t += 20) assertTrue(refreshAndHold(rule, t, ZOMBIE, VILLAGER, check), "tick " + t);
		assertFalse(refreshAndHold(rule, first + Balance.GUARD_ALARM_HOSTILE_CAP_TICKS, ZOMBIE, VILLAGER, check), "capped");
		assertFalse(refreshAndHold(rule, first + 3 * Balance.GUARD_ALARM_HOSTILE_CAP_TICKS / 2, ZOMBIE, VILLAGER, check), "still capped");
		assertTrue(refreshAndHold(rule, first + 3 * Balance.GUARD_ALARM_HOSTILE_CAP_TICKS / 2, OTHER, VILLAGER, check), "another hostile has its own cap");
	}

	@Test
	void theCapCountsFromTheFirstHoldNotFromTheFirstSighting() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.NO);
		assertFalse(refreshAndHold(rule, 0, ZOMBIE, VILLAGER, check));
		check.answer = Reach.YES;
		long opened = 2000; // the wall was opened: the next check finds a path
		assertTrue(refreshAndHold(rule, opened, ZOMBIE, VILLAGER, check), "a path now");
		assertTrue(refreshAndHold(rule, opened + Balance.GUARD_ALARM_HOSTILE_CAP_TICKS - 20, ZOMBIE, VILLAGER, check));
		assertFalse(refreshAndHold(rule, opened + Balance.GUARD_ALARM_HOSTILE_CAP_TICKS, ZOMBIE, VILLAGER, check));
	}

	@Test
	void thePathIsCheckedOncePerRecheckNotEveryRefresh() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.YES);
		for (long t = 0; t < Balance.GUARD_ALARM_PATH_RECHECK_TICKS; t += 20) refreshAndHold(rule, t, ZOMBIE, VILLAGER, check);
		assertEquals(1, check.asked, "cached");
		refreshAndHold(rule, Balance.GUARD_ALARM_PATH_RECHECK_TICKS, ZOMBIE, VILLAGER, check);
		assertEquals(2, check.asked, "checked again after the recheck time");
	}

	@Test
	void aNewTargetIsCheckedAtOnce() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.NO);
		assertFalse(refreshAndHold(rule, 0, ZOMBIE, VILLAGER, check));
		check.answer = Reach.YES;
		assertTrue(refreshAndHold(rule, 20, ZOMBIE, GUARD, check), "the guard outside the wall is reachable");
		assertEquals(2, check.asked);
	}

	@Test
	void anUnknownAnswerDoesNotHoldAndIsNotKept() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.UNKNOWN);
		assertFalse(refreshAndHold(rule, 0, ZOMBIE, VILLAGER, check), "a mob in mid-jump cannot plan yet");
		check.answer = Reach.YES;
		assertTrue(refreshAndHold(rule, 20, ZOMBIE, VILLAGER, check), "asked again at the next refresh");
		assertEquals(2, check.asked);
		check.answer = Reach.UNKNOWN;
		assertTrue(refreshAndHold(rule, 20 + Balance.GUARD_ALARM_PATH_RECHECK_TICKS, ZOMBIE, VILLAGER, check), "an unknown recheck keeps the last answer");
	}

	@Test
	void onlyAFewPathsArePlannedInOneRefresh() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.YES);
		rule.beginRefresh(0);
		int held = 0;
		for (int i = 0; i < Balance.GUARD_ALARM_PATHS_PER_REFRESH + 3; i++) if (rule.holds(new UUID(9, i), VILLAGER, 0, check)) held++;
		assertEquals(Balance.GUARD_ALARM_PATHS_PER_REFRESH, check.asked, "the budget");
		assertEquals(Balance.GUARD_ALARM_PATHS_PER_REFRESH, held, "an unchecked hostile does not hold yet");
		rule.beginRefresh(20);
		assertTrue(rule.holds(new UUID(9, Balance.GUARD_ALARM_PATHS_PER_REFRESH + 2), VILLAGER, 20, check), "checked at the next refresh");
	}

	@Test
	void aHostileGoneLongEnoughIsForgotten() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.YES);
		for (long t = 0; t < Balance.GUARD_ALARM_HOSTILE_CAP_TICKS; t += 20) assertTrue(refreshAndHold(rule, t, ZOMBIE, VILLAGER, check), "tick " + t);
		assertFalse(refreshAndHold(rule, Balance.GUARD_ALARM_HOSTILE_CAP_TICKS, ZOMBIE, VILLAGER, check), "capped while it stays near");
		long back = Balance.GUARD_ALARM_HOSTILE_CAP_TICKS + 20 + Balance.GUARD_ALARM_FORGET_TICKS;
		rule.beginRefresh(back - 1); // nobody seen in between: the entry is dropped once it is FORGET ticks old
		assertTrue(refreshAndHold(rule, back, ZOMBIE, VILLAGER, check), "a hostile that went away and came back later holds again");
	}

	@Test
	void resetForgetsEverything() {
		var rule = new GuardAlarmRule();
		var check = new Check(Reach.YES);
		refreshAndHold(rule, 0, ZOMBIE, VILLAGER, check);
		assertEquals(1, rule.size());
		rule.reset();
		assertEquals(0, rule.size());
	}
}
