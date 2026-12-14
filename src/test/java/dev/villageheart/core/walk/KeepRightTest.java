package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Keep right (#79 phase 3): on a road or bridge two or more wide a walker follows the lane to the right of its direction of travel (x
 * east, z south: walking east the right is south), so two walkers going opposite ways are in different lanes. A 1-wide way keeps its
 * middle, and the lane never leaves the road's kind or changes height.
 */
class KeepRightTest {
	private static final int Y = 64;

	private static List<RoutePlanner.Step> plan(FakeGrid g, int fx, int fz, int tx, int tz, WalkCosts costs) {
		RoutePlanner.Plan p = new RoutePlanner().plan(g.map(), fx, Y, fz, tx, Y, tz, costs, c -> false);
		assertTrue(p.found(), "a route: " + p.status());
		return p.steps();
	}

	/** The lanes (z) the route is in between x {@code x0} and {@code x1}. */
	private static java.util.Set<Integer> lanes(List<RoutePlanner.Step> route, int x0, int x1) {
		return route.stream().filter(s -> s.x() >= x0 && s.x() <= x1).map(RoutePlanner.Step::z).collect(Collectors.toCollection(java.util.TreeSet::new));
	}

	@Test
	void opposingWalkersOnAThreeWideRoadTakeDifferentLanes() {
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 2, Ground.ROAD);
		List<RoutePlanner.Step> east = plan(g, 0, 1, 48, 1, WalkCosts.hired());
		List<RoutePlanner.Step> west = plan(g, 48, 1, 0, 1, WalkCosts.hired());
		assertEquals(java.util.Set.of(2), lanes(east, 8, 40), "walking east, the right is the south lane: " + east);
		assertEquals(java.util.Set.of(0), lanes(west, 8, 40), "walking west, the right is the north lane: " + west);
	}

	@Test
	void opposingWalkersOnATwoWideRoadTakeDifferentLanes() {
		// a road along z (north-south), two wide: x 0 and 1
		FakeGrid g = new FakeGrid(-10, -10, 30, 70, Y).fill(0, -10, 1, 59, Ground.ROAD);
		RoutePlanner.Plan s = new RoutePlanner().plan(g.map(), 0, Y, 0, 0, Y, 48, WalkCosts.hired(), c -> false);
		RoutePlanner.Plan n = new RoutePlanner().plan(g.map(), 0, Y, 48, 0, Y, 0, WalkCosts.hired(), c -> false);
		java.util.Set<Integer> south = s.steps().stream().filter(t -> t.z() >= 8 && t.z() <= 40).map(RoutePlanner.Step::x).collect(Collectors.toSet());
		java.util.Set<Integer> north = n.steps().stream().filter(t -> t.z() >= 8 && t.z() <= 40).map(RoutePlanner.Step::x).collect(Collectors.toSet());
		assertEquals(java.util.Set.of(0), south, "walking south, the right is the west lane: " + s.steps());
		assertEquals(java.util.Set.of(1), north, "walking north, the right is the east lane: " + n.steps());
	}

	@Test
	void aBridgeTwoWideHasLanesToo() {
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 1, Ground.ROAD).fill(15, -10, 30, 19, Ground.WATER).fill(15, 0, 30, 1, Ground.BRIDGE);
		assertEquals(java.util.Set.of(1), lanes(plan(g, 0, 0, 45, 0, WalkCosts.hired()), 16, 29), "east over the bridge: the south lane");
		assertEquals(java.util.Set.of(0), lanes(plan(g, 45, 1, 0, 1, WalkCosts.hired()), 16, 29), "west over the bridge: the north lane");
	}

	@Test
	void aOneWidePathKeepsItsMiddle() {
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 0, Ground.ROAD);
		List<RoutePlanner.Step> lanes = plan(g, 0, 0, 48, 0, WalkCosts.hired());
		List<RoutePlanner.Step> none = plan(g, 0, 0, 48, 0, WalkCosts.hired().withLane(0));
		assertEquals(none, lanes, "a 1-wide path: the same route with or without lanes");
		assertEquals(java.util.Set.of(0), lanes(lanes, 0, 48), "never onto the grass beside it");
	}

	@Test
	void theLaneNeverLeavesTheRoadNorChangesHeight() {
		// the road is one wide; south of it is grass at the same height, and a raised road strip one block up beyond that
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 0, Ground.ROAD).fill(-10, 2, 59, 2, Ground.ROAD).height(-10, 2, 59, 2, Y + 1);
		List<RoutePlanner.Step> east = plan(g, 0, 0, 48, 0, WalkCosts.hired());
		assertTrue(east.stream().allMatch(s -> s.z() == 0 && s.y() == Y), "on the road at its own height: " + east);
		// a two-wide road whose south lane is a block higher: walking east keeps to the lower lane
		FakeGrid h = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 1, Ground.ROAD).height(-10, 1, 59, 1, Y + 1);
		List<RoutePlanner.Step> low = plan(h, 0, 0, 48, 0, WalkCosts.hired());
		assertTrue(low.stream().allMatch(s -> s.z() == 0 && s.y() == Y), "never up onto the raised lane: " + low);
	}

	@Test
	void aRoadStillWinsOverGround() {
		// the ends are 12 apart across the grass; the road between them goes 30 round, two wide
		FakeGrid g = new FakeGrid(-10, 0, 40, 60, Y).fill(-1, 10, 0, 40, Ground.ROAD).fill(-1, 9, 13, 10, Ground.ROAD).fill(12, 10, 13, 40, Ground.ROAD);
		List<RoutePlanner.Step> route = plan(g, 0, 44, 12, 44, WalkCosts.hired());
		assertTrue(route.size() > 60, "follows the whole road: " + route.size());
	}
}
