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
