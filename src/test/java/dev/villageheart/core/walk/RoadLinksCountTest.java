package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** #134: how many buildings a road links to another, by the Guide's rule ({@link RoadLinks#anyLinked}), a few road cells at a time. */
class RoadLinksCountTest {
	private static final int G = 64;
	private static final int F = G + 1;

	private static WalkMap roadScene() {
		return new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G).fill(2, G, 3, 11, G, 3, FakeBlocks.COBBLE).map();
	}

	private static final List<int[]> THREE = List.of(new int[] {2, F, 3}, new int[] {11, F, 3}, new int[] {30, F, 30});

	@Test
	void twoOfThreeBuildingsShareARoad() {
		RoadLinks.Count c = new RoadLinks.Count(roadScene(), THREE, 2, 10_000);
		assertTrue(c.step(Integer.MAX_VALUE));
		assertEquals(2, c.linked());
		assertEquals(3, c.buildings());
		assertTrue(RoadLinks.anyLinked(roadScene(), THREE, 2, 10_000), "the same rule as the Guide's");
	}

	@Test
	void aSmallBudgetTakesMoreStepsAndCountsTheSame() {
		RoadLinks.Count c = new RoadLinks.Count(roadScene(), THREE, 2, 10_000);
		int steps = 0;
		while (!c.step(2)) steps++;
		assertTrue(steps > 3, "spread over steps: " + steps);
		assertEquals(2, c.linked());
	}

	@Test
	void noRoadLinksNothing() {
		WalkMap bare = new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G).map();
		RoadLinks.Count c = new RoadLinks.Count(bare, THREE, 2, 10_000);
		assertTrue(c.step(Integer.MAX_VALUE));
		assertEquals(0, c.linked());
		assertFalse(RoadLinks.anyLinked(bare, THREE, 2, 10_000));
		RoadLinks.Count none = new RoadLinks.Count(bare, List.of(), 2, 10_000);
		assertTrue(none.done());
	}
}
