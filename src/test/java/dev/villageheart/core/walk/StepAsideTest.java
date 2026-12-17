package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Where an idler in a walker's way steps aside to (#26): a cell it can walk to in a few moves, off the walker's way, never through a door, a
 * gate, water or a blocked cell; nowhere at all on a one-wide strip.
 */
class StepAsideTest {
	private static final int Y = 64;

	/** The way north along column x from z0 to z1 (the walker stands at its first cell). */
	private static List<Long> way(int x, int z0, int z1) {
		List<Long> w = new ArrayList<>();
		for (int z = z0; z <= z1; z++) w.add(WalkMap.cell(x, Y, z));
		return w;
	}

	private static double off(long c, List<Long> way) {
		double best = Double.MAX_VALUE;
		for (long w : way) best = Math.min(best, Math.hypot(Trail.unpackX(c) - Trail.unpackX(w), Trail.unpackZ(c) - Trail.unpackZ(w)));
		return best;
	}

	private static String cell(long c) { return Trail.unpackX(c) + " " + Trail.unpackY(c) + " " + Trail.unpackZ(c); }

	@Test
	void onOpenGroundTheIdlerStepsOffTheWayNearby() {
		FakeGrid g = new FakeGrid(-10, -10, 30, 30, Y);
		List<Long> way = way(0, 0, 10);
		List<Long> s = StepAside.spots(g.map(), WalkMap.cell(0, Y, 4), 0.5, 0.5, way, c -> false);
		assertFalse(s.isEmpty());
		long best = s.get(0);
		assertTrue(off(best, way) >= StepAside.OFF_WAY, "off the way: " + cell(best));
		assertTrue(Math.abs(Trail.unpackX(best)) == 2 && Math.abs(Trail.unpackZ(best) - 4) <= 2, "a short step: " + cell(best));
		for (long c : s) assertTrue(off(c, way) >= StepAside.OFF_WAY_MIN, "never on the way: " + cell(c));
	}

	/**
	 * A wall along z 5 (x -10..19) with a gap one wide at x 0: the idler stands in the gap, the way goes north through it. It steps off
	 * into the open on either side of the wall, never along the way.
	 */
	@Test
	void anIdlerInAGapInAWallStepsOutOfIt() {
		FakeGrid g = new FakeGrid(-10, -10, 30, 30, Y).fill(-10, 5, 19, 5, Ground.CLOSED).set(0, 5, Ground.GROUND);
		List<Long> way = way(0, 0, 10);
		List<Long> s = StepAside.spots(g.map(), WalkMap.cell(0, Y, 5), 0.5, 0.5, way, c -> false);
		assertFalse(s.isEmpty());
		long best = s.get(0);
		assertTrue(off(best, way) >= StepAside.OFF_WAY, cell(best));
		assertTrue(Trail.unpackZ(best) != 5, "out of the wall's row: " + cell(best));
	}

	@Test
	void aOneWideStripOverWaterHasNowhereToStepTo() {
		FakeGrid g = new FakeGrid(-10, -10, 30, 30, Y).fill(-10, -10, 19, 19, Ground.WATER).fill(0, -10, 0, 19, Ground.ROAD);
		List<Long> s = StepAside.spots(g.map(), WalkMap.cell(0, Y, 4), 0.5, 0.5, way(0, 0, 10), c -> false);
		assertTrue(s.isEmpty(), "swimming is no step aside: " + s.size() + " spots");
	}

	@Test
	void blockedCellsAndCellsTooFarAreLeftOut() {
		FakeGrid g = new FakeGrid(-10, -10, 30, 30, Y);
		long from = WalkMap.cell(0, Y, 4);
		List<Long> s = StepAside.spots(g.map(), from, 0.5, 0.5, way(0, 0, 10), c -> Trail.unpackX(c) < 0);
		assertFalse(s.isEmpty());
		for (long c : s) {
			assertTrue(Trail.unpackX(c) > 0, "never a blocked cell: " + cell(c));
			assertTrue(Math.max(Math.abs(Trail.unpackX(c)), Math.abs(Trail.unpackZ(c) - 4)) <= StepAside.MAX_MOVES, "within the moves: " + cell(c));
		}
	}

	@Test
	void theBestSpotIsTheSameEveryTime() {
		FakeGrid g = new FakeGrid(-10, -10, 30, 30, Y);
		List<Long> a = StepAside.spots(g.map(), WalkMap.cell(0, Y, 4), 0.5, 0.5, way(0, 0, 10), c -> false);
		List<Long> b = StepAside.spots(g.map(), WalkMap.cell(0, Y, 4), 0.5, 0.5, way(0, 0, 10), c -> false);
		assertEquals(a, b);
	}
}
