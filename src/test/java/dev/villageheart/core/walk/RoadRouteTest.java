package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Ported from RoadRouteTest (1.0.10 road rule) to the route planner. The planner prices every step, so there is no "reach" any more: a
 * road that connects is taken however far off it is, and with no road the walk is the shortest dry way.
 */
class RoadRouteTest {
	private static final int Y = 64;

	private static List<RoutePlanner.Step> plan(FakeGrid g, int fx, int fz, int tx, int tz) {
		RoutePlanner.Plan p = new RoutePlanner().plan(g.map(), fx, Y, fz, tx, Y, tz, WalkCosts.hired(), c -> false);
		assertTrue(p.found(), "a route: " + p.status());
		return p.steps();
	}

	private static long onRoad(FakeGrid g, List<RoutePlanner.Step> route) {
		return route.stream().filter(s -> g.kind(s.x(), s.z()).isRoad()).count();
	}

	@Test
	void walksToTheRoadFollowsItAndLeavesIt() {
		FakeGrid g = new FakeGrid(-10, -10, 80, 40, Y).fill(10, 0, 40, 0, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 5, 4, 45, 4);
		assertTrue(onRoad(g, route) >= 25, "follows the road: " + onRoad(g, route) + " of " + route.size());
	}

	@Test
	void aRoadMuchLongerThanTheStraightLineIsStillFollowed() {
		// the two ends are 12 blocks apart; the road between them goes 30 round
		FakeGrid g = new FakeGrid(-10, 0, 40, 60, Y).fill(0, 10, 0, 40, Ground.ROAD).fill(0, 10, 12, 10, Ground.ROAD).fill(12, 10, 12, 40, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 0, 44, 12, 44);
		assertTrue(route.size() > 60, "follows the whole road: " + route.size());
	}

	@Test
	void noRoadIsTheShortestDryWay() {
		FakeGrid g = new FakeGrid(-10, -10, 80, 80, Y);
		List<RoutePlanner.Step> route = plan(g, 0, 0, 40, 0);
		assertEquals(41, route.size(), "straight across");
	}

	@Test
	void aRoadThatOnlyLeadsAwayIsNotTaken() {
		// the goal is 25 blocks east; the road starts 20 blocks west and ends beside the start
		FakeGrid g = new FakeGrid(-30, -10, 70, 30, Y).fill(-20, 0, 0, 0, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 0, 3, 25, 3);
		assertTrue(route.stream().allMatch(s -> s.x() >= 0), "never west of the start: " + route);
	}

	@Test
	void separateRoadsAreBothWalkedWithGroundBetween() {
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(0, 0, 10, 0, Ground.ROAD).fill(30, 0, 40, 0, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 0, 2, 40, 2);
		assertTrue(route.stream().anyMatch(s -> s.z() == 0 && s.x() <= 10), "the first road");
		assertTrue(route.stream().anyMatch(s -> s.z() == 0 && s.x() >= 30), "the second road");
	}

	@Test
	void hopsAreEveryTwelveAndTheEnd() {
		assertArrayEquals(new int[] {12, 24, 30}, RoutePlanner.hopIndices(31, 12));
		FakeGrid g = new FakeGrid(-10, -10, 60, 30, Y).fill(0, 0, 30, 0, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 0, 0, 30, 0);
		assertEquals(31, route.size());
		assertEquals(List.of(route.get(12), route.get(24), route.get(30)), RoutePlanner.hops(route, 12));
	}
}
