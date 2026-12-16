package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * A piece's regions are numbered again when the road rule re-classifies its cells (a neighbouring chunk loads and changes what the most
 * common ground around is). The links other pieces cached into it must not keep the old numbers: on Kees's world a lumberjack's walk got
 * "no route" after looking at no cell at all, though a dry way existed (#79, phase 2).
 */
class RegionRenumberTest {
	private static final int G = 64;
	private static final int F = G + 1;

	@Test
	void aRoadStripReclassifiedByANewNeighbourStillLinksUp() {
		// four chunks: E (0,-1) and D (1,-1) all sand, A (0,0) grass, Q (1,0) grass with a sand strip along its north edge (z 0). Before D
		// loads the strip differs from the grass around it (a road, Q's region 0); once D loads, sand is the most common ground round every
		// strip cell, so the strip is plain ground and Q is one region: Q's grass, which A's cached links pointed at as region 1, is region 0.
		FakeBlocks w = new FakeBlocks(0, 56, -16, 32, 24, 32).ground(G);
		w.fill(0, G, -16, 31, G, -1, FakeBlocks.SAND).fill(16, G, 0, 31, G, 0, FakeBlocks.SAND);
		WalkMap m = new WalkMap();
		m.build(w, 0, -1, 56, 79);
		m.build(w, 0, 0, 56, 79);
		m.build(w, 1, 0, 56, 79);
		assertEquals(Ground.ROAD, m.kind(16, F, 0), "a sand strip through grass is a road");
		assertEquals(1, m.region(20, F, 8), "Q's grass is its second region");
		RoutePlanner planner = new RoutePlanner();
		assertTrue(planner.plan(m, 5, F, 8, 25, F, 8, WalkCosts.hired(), c -> false).found(), "a route before");
		// D loads: the sand around the strip is now the most common ground, so the strip is ground, and Q's regions are numbered again
		m.build(w, 1, -1, 56, 79);
		assertEquals(Ground.GROUND, m.kind(16, F, 0), "the strip is plain ground now");
		assertEquals(0, m.region(20, F, 8), "Q is one region");
		RoutePlanner.Plan after = planner.plan(m, 5, F, 8, 25, F, 8, WalkCosts.hired(), c -> false);
		assertTrue(after.found(), "a route after: " + after.status());
	}
}
