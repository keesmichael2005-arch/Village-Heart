package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Ported from DestinationWalkTest (the old path cost and walk clocks): the route planner's prices ({@link WalkCosts}) and the stall clock
 * ({@link WalkClock}) the hired walker uses.
 */
class WalkPriceTest {
	private static final int Y = 64;

	@Test
	void aStepIsAColumnAndAHeight() {
		RoutePlanner.Step s = new RoutePlanner.Step(4, 2, 8);
		assertEquals(4, s.x());
		assertEquals(2, s.y());
		assertEquals(8, s.z());
	}

	@Test
	void walkPrefersRoadAndStairsOverGrass() {
		// a road along z 0 from x 0 to 12, and the goal 4 blocks off it: the walk keeps to the road
		FakeGrid g = new FakeGrid(-10, -10, 40, 30, Y).fill(0, 0, 12, 0, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 0, 0, 12, 0, WalkCosts.hired());
		assertTrue(route.stream().allMatch(s -> s.z() == 0), "on the road: " + route);
	}

	@Test
	void grassStillHasAFiniteCost() {
		WalkCosts c = WalkCosts.hired();
		assertTrue(c.ground() > c.road());
		FakeGrid g = new FakeGrid(-10, -10, 40, 30, Y);
		assertEquals(6, plan(g, 0, 0, 5, 0, c).size());
	}

	@Test
	void onDutyGuardTakesTheShortestWay() {
		// a road that bends away: the guard cuts straight across the grass
		FakeGrid g = new FakeGrid(-10, -20, 40, 40, Y).fill(0, 0, 0, -8, Ground.ROAD).fill(0, -8, 12, -8, Ground.ROAD).fill(12, -8, 12, 0, Ground.ROAD);
		List<RoutePlanner.Step> guard = plan(g, 0, 0, 12, 0, WalkCosts.guard());
		assertEquals(13, guard.size(), "straight across");
	}

	@Test
	void offDutyFollowsTheRoad() {
		FakeGrid g = new FakeGrid(-10, -20, 40, 40, Y).fill(0, 0, 0, -8, Ground.ROAD).fill(0, -8, 12, -8, Ground.ROAD).fill(12, -8, 12, 0, Ground.ROAD);
		List<RoutePlanner.Step> hired = plan(g, 0, 0, 12, 0, WalkCosts.hired());
		assertTrue(hired.size() > 13, "round by the road: " + hired.size());
	}

	@Test
	void aMovingWalkAtEightHundredTicksIsNotStuck() {
		WalkClock clock = new WalkClock();
		clock.start(0);
		for (int t = 1; t <= 800; t++) {
			clock.observe(t / 10.0, 0, 0, t);
			assertFalse(clock.stalled(t), "moving at tick " + t);
		}
	}

	@Test
	void stallThenStuckKeepsTrying() {
		WalkClock clock = new WalkClock();
		clock.start(0);
		clock.observe(0, 0, 0, 0);
		for (int t = 1; t <= Balance.WALK_STALL_TICKS; t++) {
			clock.observe(0, 0, 0, t);
			assertFalse(clock.stalled(t), "tick " + t);
		}
		assertTrue(clock.stalled(Balance.WALK_STALL_TICKS + 1));
		clock.restart(Balance.WALK_STALL_TICKS + 1); // reported: the walk keeps trying and the clock counts again
		assertFalse(clock.stalled(Balance.WALK_STALL_TICKS + 2));
	}

	/** A villager's jump, tick by tick: up to 1.25 blocks and back down in 12 ticks (jump power 0.42, gravity 0.08, drag 0.98). */
	private static double jumpHeight(int tick) {
		double y = 0, vy = 0.42;
		for (int i = 0; i < tick % 12; i++) {
			y = Math.max(0, y + vy);
			vy = (vy - 0.08) * 0.98;
		}
		return y;
	}

	/**
	 * #67: a worker stood one step below a doorway, jumping at the step, with its walk still going for a whole morning. Each jump took it
	 * more than a block up from where it stood, and back, so the clock counted every jump as a move and never stalled: neither the hop rule
	 * (go round it) nor the stall rule (give the target back, or start over) ever ran. Going up and down between the same two spots is not
	 * moving a block.
	 */
	@Test
	void jumpingInPlaceAtAStepStalls() {
		WalkClock clock = new WalkClock();
		clock.start(0);
		int end = 2 * Balance.WALK_STALL_TICKS;
		for (int t = 0; t <= end; t++) clock.observe(10.5, jumpHeight(t), 3.6 + (t % 24 < 12 ? 0 : 0.3), t);
		assertTrue(clock.stalled(end), "jumping in place is not moving: moved at " + clock.movedAt());
	}

	/** And on and off the step's edge, again and again: the same two spots. */
	@Test
	void onAndOffAStepStalls() {
		WalkClock clock = new WalkClock();
		clock.start(0);
		int end = 2 * Balance.WALK_STALL_TICKS;
		for (int t = 0; t <= end; t++) {
			boolean up = (t / 30) % 2 == 1;
			clock.observe(11.5, up ? 1.0 : 0.0, up ? 3.9 : 3.4, t);
		}
		assertTrue(clock.stalled(end), "on and off the step is not moving: moved at " + clock.movedAt());
	}

	/** A climb up a ladder is straight up, a block at a time: it is moving. So is a walk that turns round and goes back the way it came. */
	@Test
	void aLadderClimbAndATurnBackAreMoving() {
		WalkClock clock = new WalkClock();
		clock.start(0);
		for (int t = 1; t <= 600; t++) {
			clock.observe(0.5, t / 8.0, 0.5, t);
			assertFalse(clock.stalled(t), "climbing at tick " + t);
		}
		WalkClock back = new WalkClock();
		back.start(0);
		for (int t = 1; t <= 600; t++) {
			double x = t <= 300 ? t / 10.0 : 30 - (t - 300) / 10.0;
			back.observe(x, 0, 0, t);
			assertFalse(back.stalled(t), "walking back at tick " + t);
		}
	}

	@Test
	void fetchesCollectsAndGolemWalksHaveNoDurationCap() {
		WalkClock clock = new WalkClock();
		clock.start(0);
		for (int t = 1; t <= 20_000; t++) {
			clock.observe(t / 5.0, 0, 0, t);
			assertFalse(clock.stalled(t));
		}
	}

	@Test
	void standingOnTheDestinationIsAOneStepRoute() {
		FakeGrid g = new FakeGrid(-10, -10, 20, 20, Y);
		assertEquals(List.of(new RoutePlanner.Step(3, Y, 3)), plan(g, 3, 3, 3, 3, WalkCosts.hired()));
	}

	private static List<RoutePlanner.Step> plan(FakeGrid g, int fx, int fz, int tx, int tz, WalkCosts c) {
		RoutePlanner.Plan p = new RoutePlanner().plan(g.map(), fx, Y, fz, tx, Y, tz, c, x -> false);
		assertTrue(p.found(), "a route: " + p.status());
		return p.steps();
	}
}
