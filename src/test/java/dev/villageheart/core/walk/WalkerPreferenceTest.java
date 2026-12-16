package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Each hired villager's own small preference among roads (#79 phase 3): among road routes of about the same length different villagers take
 * different roads, so traffic spreads over parallel roads. A road that connects still always wins over ground.
 */
class WalkerPreferenceTest {
	private static final int Y = 64;

	/**
	 * Two roads of the same length, one wide, from (0, 0) to (40, 0): one north round by z -12, one south round by z 12. Straight across
	 * between them is grass, 40 blocks against the roads' 64.
	 */
	private static FakeGrid twoRoads() {
		return new FakeGrid(-10, -20, 60, 41, Y).fill(0, -12, 0, 12, Ground.ROAD).fill(40, -12, 40, 12, Ground.ROAD).fill(0, -12, 40, -12, Ground.ROAD)
				.fill(0, 12, 40, 12, Ground.ROAD);
	}

	/** -1 north, 1 south. */
	private static int side(FakeGrid g, WalkCosts costs) {
		RoutePlanner.Plan p = new RoutePlanner().plan(g.map(), 0, Y, 0, 40, Y, 0, costs, c -> false);
		assertTrue(p.found());
		List<RoutePlanner.Step> r = p.steps();
		assertTrue(r.stream().allMatch(s -> g.kind(s.x(), s.z()).isRoad()), "on the road all the way, never the short way over the grass: " + r);
		boolean north = r.stream().anyMatch(s -> s.z() == -12), south = r.stream().anyMatch(s -> s.z() == 12);
		assertTrue(north != south, "one road: " + r);
		return north ? -1 : 1;
	}

	@Test
	void villagersWithDifferentIdsSpreadOverParallelRoadsAndStillKeepToTheRoad() {
		FakeGrid g = twoRoads();
		Set<Integer> sides = new HashSet<>();
		for (int i = 1; i <= 16; i++) sides.add(side(g, WalkCosts.hired().forWalker(WalkCosts.seedOf(new UUID(i * 0x9E3779B97F4A7C15L, i)))));
		assertEquals(Set.of(-1, 1), sides, "some villagers take the north road and some the south");
	}

	@Test
	void oneVillagerAlwaysTakesTheSameRoad() {
		FakeGrid g = twoRoads();
		UUID id = UUID.fromString("9d1bf328-0000-4000-8000-000000000001");
		int first = side(g, WalkCosts.hired().forWalker(WalkCosts.seedOf(id)));
		for (int k = 0; k < 3; k++) assertEquals(first, side(g, WalkCosts.hired().forWalker(WalkCosts.seedOf(id))));
	}

	@Test
	void thePreferenceOnlyBreaksNearTies() {
		// the south road is 8 blocks longer (it goes round by z 16): every villager takes the north one
		FakeGrid g = new FakeGrid(-10, -20, 60, 41, Y).fill(0, -12, 0, 16, Ground.ROAD).fill(40, -12, 40, 16, Ground.ROAD).fill(0, -12, 40, -12, Ground.ROAD)
				.fill(0, 16, 40, 16, Ground.ROAD);
		for (int i = 1; i <= 16; i++) assertEquals(-1, side(g, WalkCosts.hired().forWalker(WalkCosts.seedOf(new UUID(i * 0x9E3779B97F4A7C15L, i)))), "villager " + i);
	}

	@Test
	void aLongRoadStillWinsOverAShortDryWay() {
		// the ends are 12 apart across the grass; the road between them goes 30 round
		FakeGrid g = new FakeGrid(-10, 0, 40, 60, Y).fill(0, 10, 0, 40, Ground.ROAD).fill(0, 10, 12, 10, Ground.ROAD).fill(12, 10, 12, 40, Ground.ROAD);
		for (int i = 1; i <= 16; i++) {
			RoutePlanner.Plan p = new RoutePlanner().plan(g.map(), 0, Y, 44, 12, Y, 44, WalkCosts.hired().forWalker(WalkCosts.seedOf(new UUID(i, -i))), c -> false);
			assertTrue(p.found() && p.steps().size() > 60, "villager " + i + " follows the whole road: " + p.steps().size());
		}
	}
}
