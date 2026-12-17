package dev.villageheart.core.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.FakeBlocks;
import dev.villageheart.core.walk.FakeGrid;
import dev.villageheart.core.walk.Ground;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkCosts;
import dev.villageheart.core.walk.WalkMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Livelier villagers (#94): each hired villager's own walk speed, the occasional greeting stop when two walkers pass, and fidgeting while
 * standing idle at the workstation.
 */
class LivelyRulesTest {
	private static final int Y = 64;

	private static long seed(int i) { return WalkCosts.seedOf(new UUID(i * 0x9E3779B97F4A7C15L, -i)); }

	// ---- walk speed

	@Test
	void theSpeedFactorIsFixedByTheVillagerAndWithinTheSpread() {
		Set<Long> seen = new HashSet<>();
		double lo = 2, hi = 0;
		for (int i = 1; i <= 200; i++) {
			double f = LivelyRules.speedFactor(seed(i));
			assertEquals(f, LivelyRules.speedFactor(seed(i)), "the same villager, the same speed");
			assertTrue(f >= 1 - Balance.WALK_SPEED_SPREAD && f <= 1 + Balance.WALK_SPEED_SPREAD, "within the spread: " + f);
			seen.add(Math.round(f * 1000));
			lo = Math.min(lo, f);
			hi = Math.max(hi, f);
		}
		assertTrue(seen.size() > 50, "villagers walk at many speeds: " + seen.size());
		assertTrue(lo < 1 - Balance.WALK_SPEED_SPREAD / 2 && hi > 1 + Balance.WALK_SPEED_SPREAD / 2, "over the whole spread: " + lo + " .. " + hi);
	}

	/**
	 * Minecraft moves a mob at about the square of its speed setting (the setting scales both the push and its length), so the setting is the
	 * square root of the pace factor: a villager at factor 0.92 walks 8% slower, not 15% (measured in the GameTest: 0.92 took 263 ticks and
	 * 1.08 took 179 on one road when the factor went straight into the setting).
	 */
	@Test
	void theSpeedSettingIsTheSquareRootOfThePace() {
		for (double f : new double[] {1 - Balance.WALK_SPEED_SPREAD, 0.97, 1.0, 1.05, 1 + Balance.WALK_SPEED_SPREAD}) {
			double s = LivelyRules.speedSetting(f);
			assertEquals(f, s * s, 1e-12, "pace " + f);
		}
	}

	// ---- greeting

	/** A hired walker, calm, on its walk, not passing, backing up or stalled, never greeted. */
	private static LivelyRules.Greeter calm() {
		return new LivelyRules.Greeter(true, false, false, true, false, false, false, Long.MIN_VALUE);
	}

	@Test
	void twoCalmHiredWalkersWithinThreeBlocksMayGreet() {
		assertTrue(LivelyRules.mayGreet(calm(), calm(), 2.0, 10_000));
		assertTrue(LivelyRules.mayGreet(calm(), calm(), Balance.GREET_RANGE, 10_000));
		assertFalse(LivelyRules.mayGreet(calm(), calm(), Balance.GREET_RANGE + 0.1, 10_000), "too far apart");
	}

	@Test
	void neverGreets() {
		LivelyRules.Greeter c = calm();
		LivelyRules.Greeter[] never = {
				new LivelyRules.Greeter(false, false, false, true, false, false, false, Long.MIN_VALUE), // not hired
				new LivelyRules.Greeter(true, true, false, true, false, false, false, Long.MIN_VALUE), // a guard
				new LivelyRules.Greeter(true, false, true, true, false, false, false, Long.MIN_VALUE), // shelter, panic, raid or hide
				new LivelyRules.Greeter(true, false, false, false, false, false, false, Long.MIN_VALUE), // not on a walk
				new LivelyRules.Greeter(true, false, false, true, true, false, false, Long.MIN_VALUE), // stepping aside or waiting (Passing)
				new LivelyRules.Greeter(true, false, false, true, false, true, false, Long.MIN_VALUE), // backing up
				new LivelyRules.Greeter(true, false, false, true, false, false, true, Long.MIN_VALUE), // stalled
				new LivelyRules.Greeter(true, false, false, true, false, false, false, 10_000 - Balance.GREET_COOLDOWN + 1), // greeted lately
		};
		for (int i = 0; i < never.length; i++) {
			assertFalse(LivelyRules.mayGreet(never[i], c, 2.0, 10_000), "case " + i + " as the first");
			assertFalse(LivelyRules.mayGreet(c, never[i], 2.0, 10_000), "case " + i + " as the second");
		}
	}

	@Test
	void onceACooldown() {
		long at = 50_000;
		assertTrue(LivelyRules.cooledDown(Long.MIN_VALUE, at), "never greeted");
		assertFalse(LivelyRules.cooledDown(at, at + Balance.GREET_COOLDOWN - 1));
		assertTrue(LivelyRules.cooledDown(at, at + Balance.GREET_COOLDOWN));
		LivelyRules.Greeter greeted = new LivelyRules.Greeter(true, false, false, true, false, false, false, at);
		assertFalse(LivelyRules.mayGreet(greeted, calm(), 2.0, at + Balance.GREET_COOLDOWN - 1));
		assertTrue(LivelyRules.mayGreet(greeted, calm(), 2.0, at + Balance.GREET_COOLDOWN));
	}

	@Test
	void theChanceIsPerEncounter() {
		assertTrue(LivelyRules.greets(0.0, Balance.GREET_CHANCE));
		assertTrue(LivelyRules.greets(Balance.GREET_CHANCE - 0.001, Balance.GREET_CHANCE));
		assertFalse(LivelyRules.greets(Balance.GREET_CHANCE, Balance.GREET_CHANCE));
		assertFalse(LivelyRules.greets(0.99, Balance.GREET_CHANCE));
		assertTrue(LivelyRules.greets(0.99, 1.0), "a test forces the chance to 1");
		assertFalse(LivelyRules.greets(0.0, 0.0), "or to 0");
		// one encounter: the first tick two walkers come within range; while they stay close it is the same one
		LivelyRules.Encounters e = new LivelyRules.Encounters();
		assertTrue(e.close(3, 7, 100), "they meet");
		assertFalse(e.close(7, 3, 101), "the same encounter, either way round");
		assertFalse(e.close(3, 7, 140));
		assertTrue(e.close(3, 7, 140 + LivelyRules.Encounters.APART_TICKS + 1), "apart for a while, then met again");
		assertTrue(e.close(3, 8, 141), "another pair");
		e.prune(100_000);
		assertEquals(0, e.size());
	}

	@Test
	void aGreetingLastsTwoToThreeSeconds() {
		Set<Integer> seen = new HashSet<>();
		for (int i = 0; i < 100; i++) {
			int t = LivelyRules.greetTicks(i / 100.0);
			assertTrue(t >= Balance.GREET_TICKS_MIN && t <= Balance.GREET_TICKS_MAX, "" + t);
			seen.add(t);
		}
		assertTrue(seen.contains(Balance.GREET_TICKS_MIN) && seen.contains(Balance.GREET_TICKS_MAX), "the whole range: " + seen);
	}

	// ---- fidget

	@Test
	void fidgetTiming() {
		Set<Integer> waits = new HashSet<>();
		for (int i = 0; i < 1000; i++) {
			int w = LivelyRules.fidgetWait(i / 1000.0);
			assertTrue(w >= Balance.FIDGET_MIN && w <= Balance.FIDGET_MAX, "" + w);
			waits.add(w);
		}
		assertTrue(waits.contains(Balance.FIDGET_MIN) && waits.contains(Balance.FIDGET_MAX), "the whole range");
		assertEquals(LivelyRules.Fidget.LOOK, LivelyRules.fidgetKind(0.0));
		assertEquals(LivelyRules.Fidget.STEP, LivelyRules.fidgetKind(0.99));
		assertFalse(LivelyRules.fidgetDue(1000, 1001), "not yet");
		assertTrue(LivelyRules.fidgetDue(1001, 1001));
	}

	@Test
	void aFidgetStepGoesToAFreeCellWithinTwoBlocksAndNoFarther() {
		// the stand at (0, 0) on grass beside a workstation (closed) at (1, 0); a pond south, a wall north with grass behind it
		FakeGrid g = new FakeGrid(-10, -10, 20, 20, Y).set(1, 0, Ground.CLOSED).fill(-3, 2, 3, 4, Ground.WATER).height(-3, 2, 3, 4, Y - 1)
				.fill(-3, -1, 3, -1, Ground.CLOSED);
		long stand = WalkMap.cell(0, Y, 0);
		long taken = WalkMap.cell(-1, Y, 0);
		Set<Long> picked = new HashSet<>();
		for (int i = 0; i < 50; i++) {
			long c = LivelyRules.fidgetStep(g.map(), 0, Y, 0, x -> x == taken, i / 50.0);
			assertNotEquals(WalkMap.NONE, c);
			int x = Trail.unpackX(c), z = Trail.unpackZ(c);
			assertNotEquals(stand, c, "a step away from the stand");
			assertNotEquals(taken, c, "never a cell another villager stands in");
			assertTrue(Math.abs(x) <= Balance.FIDGET_STEP && Math.abs(z) <= Balance.FIDGET_STEP, "within two blocks: " + x + " " + z);
			assertNotEquals(Ground.WATER, g.kind(x, z), "never into the pond");
			assertTrue(z >= 0, "never behind the wall: " + x + " " + z);
			picked.add(c);
		}
		assertTrue(picked.size() >= 3, "different steps: " + picked.size());
		// boxed in: nowhere to step
		FakeGrid box = new FakeGrid(-10, -10, 20, 20, Y).fill(-1, -1, 1, 1, Ground.CLOSED).set(0, 0, Ground.GROUND);
		assertEquals(WalkMap.NONE, LivelyRules.fidgetStep(box.map(), 0, Y, 0, x -> false, 0.5));
	}
	/**
	 * A fidget step never stands in a doorway, an open gap in a wall, or right in front of either (a cook idling in the Kitchen doorway blocks
	 * the other cook): a wall along z 0 with a door at x 0 and a one-wide gap at x 2; the stand is inside at (1, 1).
	 */
	@Test
	void aFidgetStepNeverStandsInOrBeforeADoorwayOrAGap() {
		int f = Y; // feet height: grass at Y - 1
		FakeBlocks w = new FakeBlocks(-10, f - 4, -10, 20, 10, 20).ground(f - 1).fill(-6, f, 0, 6, f + 2, 0, FakeBlocks.PLANKS)
				.set(0, f, 0, FakeBlocks.DOOR).set(0, f + 1, 0, FakeBlocks.DOOR).set(2, f, 0, 0L).set(2, f + 1, 0, 0L);
		WalkMap m = w.map();
		assertEquals(Ground.DOOR, m.kind(0, f, 0), "the door is a door cell");
		assertTrue(m.isCell(2, f, 0), "the gap is open");
		Set<Long> never = Set.of(WalkMap.cell(0, f, 0), WalkMap.cell(0, f, 1), WalkMap.cell(0, f, -1), WalkMap.cell(2, f, 0), WalkMap.cell(2, f, 1),
				WalkMap.cell(2, f, -1));
		Set<Long> picked = new HashSet<>();
		for (int i = 0; i < 200; i++) {
			long c = LivelyRules.fidgetStep(m, 1, f, 1, x -> false, i / 200.0);
			assertNotEquals(WalkMap.NONE, c, "somewhere to step");
			assertFalse(never.contains(c), "in or before a doorway: " + Trail.unpackX(c) + " " + Trail.unpackZ(c));
			picked.add(c);
		}
		assertTrue(picked.size() >= 3, "still several steps: " + picked.size());
	}
}
