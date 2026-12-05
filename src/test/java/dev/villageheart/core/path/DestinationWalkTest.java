package dev.villageheart.core.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DestinationWalkTest {
	@Test
	void aDestinationIsKindAndPosition() {
		Destination d = new Destination(DestinationKind.STORAGE, new Pos(4, 2, 8));
		assertEquals(DestinationKind.STORAGE, d.kind());
		assertEquals(new Pos(4, 2, 8), d.pos());
	}

	@Test
	void walkPrefersPathCellsAndStairsOverGrass() {
		Set<Long> path = ribbon(0, 0, 12, 0);
		path.add(Pos.pack(6, 1, 0));
		List<Pos> alongPath = line(0, 0, 12, 0);
		alongPath.add(6, new Pos(6, 1, 0));
		List<Pos> grassCut = line(0, 0, 4, 4);
		assertTrue(PathCost.route(alongPath, path, true) < PathCost.route(grassCut, path, true));
	}

	@Test
	void grassStillHasAFiniteCost() {
		Set<Long> none = Set.of();
		assertTrue(PathCost.cell(true, false) > PathCost.cell(true, true));
		assertEquals(line(0, 0, 5, 0).size() * PathCost.cell(true, false), PathCost.route(line(0, 0, 5, 0), none, true));
	}

	@Test
	void onDutyGuardIgnoresRibbonCost() {
		Set<Long> path = ribbon(0, 0, 12, 0);
		List<Pos> alongPath = line(0, 0, 12, 0);
		List<Pos> grassCut = line(0, 0, 4, 0);
		assertEquals(alongPath.size(), PathCost.route(alongPath, path, false));
		assertEquals(grassCut.size(), PathCost.route(grassCut, path, false));
		assertTrue(PathCost.route(grassCut, path, false) < PathCost.route(alongPath, path, false));
	}

	@Test
	void offDutyUsesRibbonCost() {
		Set<Long> path = ribbon(0, 0, 12, 0);
		List<Pos> alongPath = line(0, 0, 12, 0);
		List<Pos> grassCut = line(0, 2, 4, 2);
		assertTrue(PathCost.route(alongPath, path, true) < PathCost.route(grassCut, path, true));
	}

	@Test
	void aMovingWalkAtEightHundredTicksIsNotStuck() {
		DestinationWalk walk = new DestinationWalk();
		walk.begin(new Destination(DestinationKind.WORK, new Pos(200, 0, 0)), 0);
		DestinationWalk.State last = DestinationWalk.State.WALKING;
		for (int t = 1; t <= 800; t++) {
			last = walk.tick(t, new Pos(t / 10, 0, 0));
			assertFalse(last == DestinationWalk.State.STUCK, "moving at tick " + t);
		}
		assertEquals(DestinationWalk.State.WALKING, last);
		assertTrue(walk.active());
	}

	@Test
	void stallThenStuckKeepsTrying() {
		DestinationWalk walk = new DestinationWalk();
		walk.begin(new Destination(DestinationKind.HOME, new Pos(20, 0, 0)), 0);
		Pos here = new Pos(0, 0, 0);
		for (int t = 1; t <= Balance.WALK_STALL_TICKS; t++) {
			assertEquals(DestinationWalk.State.WALKING, walk.tick(t, here), "tick " + t);
		}
		assertEquals(DestinationWalk.State.STUCK, walk.tick(Balance.WALK_STALL_TICKS + 1, here));
		assertTrue(walk.active());
		assertEquals(DestinationWalk.State.WALKING, walk.tick(Balance.WALK_STALL_TICKS + 2, here));
		assertTrue(walk.active());
	}

	@Test
	void fetchesCollectsAndGolemWalksHaveNoDurationCap() {
		assertFalse(DestinationWalk.jobWalkTimesOut());
	}

	@Test
	void arrivedWhenStandingOnTheDestination() {
		DestinationWalk walk = new DestinationWalk();
		Pos dest = new Pos(3, 0, 3);
		walk.begin(new Destination(DestinationKind.BED, dest), 0);
		assertEquals(DestinationWalk.State.ARRIVED, walk.tick(1, dest));
	}

	private static Set<Long> ribbon(int x0, int z0, int x1, int z1) {
		Set<Long> out = new HashSet<>();
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) out.add(Pos.pack(x, 0, z));
		return out;
	}

	private static List<Pos> line(int x0, int z0, int x1, int z1) {
		List<Pos> out = new ArrayList<>();
		int dx = Integer.compare(x1, x0), dz = Integer.compare(z1, z0);
		int x = x0, z = z0;
		out.add(new Pos(x, 0, z));
		while (x != x1 || z != z1) {
			if (x != x1) x += dx;
			if (z != z1) z += dz;
			out.add(new Pos(x, 0, z));
		}
		return out;
	}
}
