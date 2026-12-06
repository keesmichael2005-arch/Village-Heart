package dev.villageheart.core.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.room.Pos;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RoadRouteTest {
	private static Set<Long> line(int x0, int z0, int x1, int z1) {
		Set<Long> out = new HashSet<>();
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) out.add(PathRibbon.pack(x, z));
		return out;
	}

	@Test
	void walksToTheRoadFollowsItAndLeavesIt() {
		Set<Long> road = line(10, 0, 40, 0);
		List<Pos> route = RoadRoute.plan(road, 5, 4, 45, 4, 30);
		assertEquals(new Pos(10, 0, 0), route.get(0));
		assertEquals(new Pos(40, 0, 0), route.get(route.size() - 1));
		assertEquals(31, route.size());
	}

	@Test
	void aRoadMuchLongerThanTheStraightLineIsStillFollowed() {
		// the two ends are 12 blocks apart; the road between them goes 30 round
		Set<Long> road = line(0, 10, 0, 40);
		road.addAll(line(0, 10, 12, 10));
		road.addAll(line(12, 10, 12, 40));
		List<Pos> route = RoadRoute.plan(road, 0, 44, 12, 44, 30);
		assertEquals(new Pos(0, 0, 40), route.get(0));
		assertEquals(new Pos(12, 0, 40), route.get(route.size() - 1));
		assertTrue(route.size() > 60, "follows the whole road: " + route.size());
	}

	@Test
	void noRoadWithinReachOfBothEndsIsNoRoute() {
		Set<Long> road = line(10, 0, 40, 0);
		assertTrue(RoadRoute.plan(road, 5, 50, 45, 4, 30).isEmpty(), "start 50 off the road");
		assertTrue(RoadRoute.plan(Set.of(), 0, 0, 40, 0, 30).isEmpty(), "no roads");
	}

	@Test
	void aRoadThatOnlyLeadsAwayIsNotTaken() {
		// the goal is 25 blocks east; the road starts 20 blocks west and ends beside the start: walking to it costs more than the straight line
		Set<Long> road = line(-20, 0, 0, 0);
		assertTrue(RoadRoute.plan(road, 0, 3, 25, 3, 30).isEmpty());
	}

	@Test
	void separateRoadsAreNotJoined() {
		Set<Long> road = line(0, 0, 10, 0);
		road.addAll(line(30, 0, 40, 0));
		assertTrue(RoadRoute.plan(road, 0, 2, 40, 2, 8).isEmpty(), "ends of two roads 20 apart are different roads, and 8 is the reach");
	}

	@Test
	void waypointsAreTheEntryEveryTwelveAndTheExit() {
		Set<Long> road = line(0, 0, 30, 0);
		List<Pos> route = RoadRoute.plan(road, 0, 3, 30, 3, 30);
		assertEquals(31, route.size());
		assertEquals(List.of(new Pos(0, 0, 0), new Pos(12, 0, 0), new Pos(24, 0, 0), new Pos(30, 0, 0)), RoadRoute.waypoints(route, 12));
	}
}
