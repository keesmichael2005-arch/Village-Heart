package dev.villageheart.core.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.room.Pos;
import java.util.List;
import org.junit.jupiter.api.Test;

class PathPlannerTest {
	private static Pos at(int x, int z) { return new Pos(x, 0, z); }

	private static boolean touches(FakeRoute view, PathPlanner.Route r, Terrain t) {
		for (Pos p : r.cells()) if (view.terrain(p.x(), p.z()) == t) return true;
		return false;
	}

	@Test
	void openGroundIsTheStraightLineAndNotWorthLegs() {
		FakeRoute view = new FakeRoute();
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 0), at(40, 0));
		assertNotNull(r);
		assertEquals(41, r.cells().size());
		assertEquals(at(0, 0), r.cells().get(0));
		assertEquals(at(40, 0), r.cells().get(40));
		assertEquals(0, r.roadCells());
		assertFalse(r.worthFollowing());
	}

	@Test
	void aRoadSixTimesLongerStillBeatsOpenGround() {
		// start (0,40), goal (12,40): 12 blocks apart. The road goes 30 north, 12 across, 30 back: 72 cells, six times as many.
		FakeRoute view = new FakeRoute();
		view.fill(0, 10, 0, 40, Terrain.ROAD);
		view.fill(0, 10, 12, 10, Terrain.ROAD);
		view.fill(12, 10, 12, 40, Terrain.ROAD);
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 40), at(12, 40));
		assertNotNull(r);
		// the 72 steps of the road, less one cell at each of its two corners, which the walker cuts on the diagonal (14 beats 10 + 10)
		assertEquals(71, r.roadCells(), "every cell from the start to the goal is on the road");
		assertEquals(r.cells().size(), r.roadCells());
		assertTrue(r.worthFollowing());
		for (Pos p : r.cells()) assertEquals(Terrain.ROAD, view.terrain(p.x(), p.z()), "off the road at " + p);
	}

	@Test
	void aRoadSixteenTimesLongerStillBeatsOpenGround() {
		// Roads are almost free: the road is 64 cells where the grass is 4, and it is still taken (it was not, when grass cost eight roads).
		// The road stays inside the search box, which reaches ROUTE_MARGIN blocks beyond the two ends: z 8 to 72 here.
		FakeRoute view = new FakeRoute();
		view.fill(0, 10, 0, 40, Terrain.ROAD);
		view.fill(0, 10, 4, 10, Terrain.ROAD);
		view.fill(4, 10, 4, 40, Terrain.ROAD);
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 40), at(4, 40));
		assertNotNull(r);
		for (Pos p : r.cells()) assertEquals(Terrain.ROAD, view.terrain(p.x(), p.z()), "off the road at " + p);
	}

	@Test
	void withNoRoadTheRouteIsTheShortestDistance() {
		FakeRoute view = new FakeRoute();
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 0), at(30, 12));
		assertNotNull(r);
		assertEquals(31, r.cells().size(), "12 diagonal steps and 18 straight ones");
	}

	@Test
	void aBridgeBeatsSwimmingTheLake() {
		FakeRoute view = new FakeRoute();
		view.fill(10, 0, 19, 60, Terrain.WATER);
		view.fill(10, 5, 19, 5, Terrain.ROAD); // the bridge, far from the straight line
		PathPlanner.Route r = PathPlanner.plan(view, at(2, 30), at(28, 30));
		assertNotNull(r);
		assertFalse(touches(view, r, Terrain.WATER), "no swimming");
		assertEquals(10, r.roadCells());
		assertTrue(r.worthFollowing());
	}

	@Test
	void aLakeWithoutABridgeIsWalkedAroundWhenTheEndIsNear() {
		FakeRoute view = new FakeRoute();
		view.fill(10, 20, 19, 60, Terrain.WATER); // the lake ends at z 20
		PathPlanner.Route r = PathPlanner.plan(view, at(2, 40), at(28, 40));
		assertNotNull(r);
		assertFalse(touches(view, r, Terrain.WATER), "no swimming");
		assertTrue(r.worthFollowing());
	}

	@Test
	void waterIsStillCrossedWhenThereIsNoOtherWay() {
		FakeRoute view = new FakeRoute();
		view.fill(10, -200, 19, 200, Terrain.WATER);
		PathPlanner.Route r = PathPlanner.plan(view, at(2, 0), at(28, 0));
		assertNotNull(r);
		assertTrue(touches(view, r, Terrain.WATER));
	}

	@Test
	void aHillIsClimbedNotWalkedAround() {
		// A ridge one block higher per column up to 30 and back down, along z below 40. Climbing costs nothing extra: the route is the
		// straight line over the top (61 cells), though the ridge ends only ten blocks away.
		FakeRoute view = new FakeRoute();
		view.heights((x, z) -> z < 40 && x >= 0 && x <= 60 ? Math.min(x, 60 - x) : 0);
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 30), at(60, 30));
		assertNotNull(r);
		assertEquals(61, r.cells().size());
		int top = 0;
		for (Pos p : r.cells()) top = Math.max(top, p.y());
		assertEquals(30, top, "over the top");
	}

	@Test
	void aWallWithAGapIsPassedThroughTheGap() {
		FakeRoute view = new FakeRoute();
		view.fill(10, -40, 10, 40, Terrain.BLOCKED);
		view.set(10, 7, Terrain.OPEN);
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 0), at(20, 0));
		assertNotNull(r);
		boolean through = false;
		for (Pos p : r.cells()) if (p.x() == 10) through = p.z() == 7;
		assertTrue(through);
	}

	@Test
	void aClosedWallIsNoRoute() {
		FakeRoute view = new FakeRoute();
		view.fill(10, -100, 10, 100, Terrain.BLOCKED);
		assertNull(PathPlanner.plan(view, at(0, 0), at(20, 0)));
	}

	@Test
	void aDropOfTwoBlocksIsNotAStepAndOneIs() {
		FakeRoute twoDown = new FakeRoute().heights((x, z) -> x < 10 ? 2 : 0);
		assertNull(PathPlanner.plan(twoDown, new Pos(0, 2, 0), new Pos(20, 0, 0)), "a cliff of two");
		FakeRoute oneDown = new FakeRoute().heights((x, z) -> x < 10 ? 1 : 0);
		assertNotNull(PathPlanner.plan(oneDown, new Pos(0, 1, 0), new Pos(20, 0, 0)), "a step of one");
	}

	@Test
	void aStepUpOfTwoBlocksIsNotAStep() {
		FakeRoute view = new FakeRoute().heights((x, z) -> x >= 10 ? 2 : 0);
		assertNull(PathPlanner.plan(view, new Pos(0, 0, 0), new Pos(20, 2, 0)));
	}

	@Test
	void stairsClimbAsCheaplyAsAnyRoadAndGrassSlopeCostsMore() {
		// A grass hill with a stair road straight up it, two blocks wide next to open grass. The route takes the stairs.
		FakeRoute view = new FakeRoute().heights((x, z) -> x >= 0 && x <= 10 ? x : x > 10 && x <= 20 ? 20 - x : 0);
		view.fill(0, 0, 20, 0, Terrain.ROAD);
		PathPlanner.Route r = PathPlanner.plan(view, new Pos(0, 0, 8), new Pos(20, 0, 8));
		assertNotNull(r);
		assertTrue(r.roadCells() >= 18, "uses the stair road: " + r.roadCells());
	}

	@Test
	void anEndInsideABlockedColumnMovesToTheNearestUsableOne() {
		FakeRoute view = new FakeRoute();
		view.fill(18, -2, 22, 2, Terrain.BLOCKED);
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 0), at(20, 0));
		assertNotNull(r);
		Pos last = r.cells().get(r.cells().size() - 1);
		assertEquals(Terrain.OPEN, view.terrain(last.x(), last.z()));
		assertTrue(Math.abs(last.x() - 20) <= 3 && Math.abs(last.z()) <= 3);
	}

	@Test
	void aRoofAboveTheFloorIsNotWhereAnEndMoves() {
		// The walker stands on the floor (y 0) inside a house. The column straight above it is the roof, four blocks higher.
		FakeRoute view = new FakeRoute().heights((x, z) -> x >= 4 && x <= 6 && z >= 4 && z <= 6 ? 4 : 0);
		view.fill(4, 4, 6, 6, Terrain.OPEN);
		PathPlanner.Route r = PathPlanner.plan(view, new Pos(5, 0, 5), at(40, 5));
		assertNotNull(r);
		assertEquals(0, r.cells().get(0).y(), "starts on the floor, not the roof");
	}

	@Test
	void anEndWithNothingUsableNearIsNoRoute() {
		FakeRoute view = new FakeRoute();
		view.fill(-30, -30, 30, 30, Terrain.BLOCKED);
		assertNull(PathPlanner.plan(view, at(0, 0), at(60, 0)));
	}

	@Test
	void waypointsAreEveryTwelveAndNoneIsNearTheEnd() {
		FakeRoute view = new FakeRoute();
		PathPlanner.Route r = PathPlanner.plan(view, at(0, 0), at(49, 0));
		assertNotNull(r);
		List<Pos> wp = r.waypoints(12);
		assertEquals(List.of(at(12, 0), at(24, 0), at(36, 0)), wp);
		assertTrue(PathPlanner.plan(view, at(0, 0), at(10, 0)).waypoints(12).isEmpty());
	}

	@Test
	void theSameInputGivesTheSameRoute() {
		FakeRoute view = new FakeRoute();
		view.fill(10, 0, 19, 60, Terrain.WATER);
		view.fill(10, 5, 19, 5, Terrain.ROAD);
		assertEquals(PathPlanner.plan(view, at(2, 30), at(28, 30)), PathPlanner.plan(view, at(2, 30), at(28, 30)));
	}
}
