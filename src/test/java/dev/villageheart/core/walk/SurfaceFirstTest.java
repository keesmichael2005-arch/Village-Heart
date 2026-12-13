package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.LongPredicate;
import org.junit.jupiter.api.Test;

/**
 * The dry way on the surface comes first (#79, phase 2). Kees's rules: a route never takes a short cut through a cave (a natural space
 * under a natural roof), and a villager swims only when there is no dry way. A built tunnel, a basement and the ground under a deck or a
 * tree are not caves. A walker that starts in the water swims to the shore and keeps out of the water after that; a target in the water
 * is reached from the shore beside it.
 */
class SurfaceFirstTest {
	private static final int G = 64;
	private static final int F = G + 1;
	private static final LongPredicate NONE = c -> false;

	private static List<RoutePlanner.Step> route(WalkMap m, int fx, int fy, int fz, int tx, int ty, int tz) {
		RoutePlanner.Plan p = new RoutePlanner().plan(m, fx, fy, fz, tx, ty, tz, WalkCosts.hired(), NONE);
		assertTrue(p.found(), "a route: " + p.status());
		for (int i = 1; i < p.steps().size(); i++) {
			RoutePlanner.Step a = p.steps().get(i - 1), b = p.steps().get(i);
			assertTrue(m.canMove(a.x(), a.y(), a.z(), b.x(), b.y(), b.z()), "a move: " + a + " -> " + b);
		}
		return p.steps();
	}

	private static long count(WalkMap m, List<RoutePlanner.Step> r, Ground kind) {
		return r.stream().filter(s -> m.kind(s.x(), s.y(), s.z()) == kind).count();
	}

	private static boolean passes(List<RoutePlanner.Step> r, int x, int y, int z) { return r.contains(new RoutePlanner.Step(x, y, z)); }

	/**
	 * A hill of stone (x 24..34, z 0..{@code hillEnd}, cliffs 6 high, grass on top) on a grass field, with a natural tunnel straight through
	 * it along z 20 at ground level (grass floor, stone roof).
	 */
	private static FakeBlocks hillWithATunnel(int hillEnd) {
		FakeBlocks w = new FakeBlocks(0, 56, 0, 64, 24, 64).ground(G);
		w.fill(24, F, 0, 34, G + 5, hillEnd, FakeBlocks.STONE).fill(24, G + 6, 0, 34, G + 6, hillEnd, FakeBlocks.GRASS);
		w.fill(24, F, 20, 34, F + 1, 20, BlockInfo.AIR);
		return w;
	}

	// ---- caves

	@Test
	void aNaturalTunnelIsACaveAndTheRouteWalksRoundTheHill() {
		WalkMap m = hillWithATunnel(40).map();
		assertEquals(Ground.CAVE, m.kind(29, F, 20), "natural ground under a natural roof");
		assertEquals(Ground.CAVE, m.kind(24, F, 20), "the mouth is under the hill too");
		assertEquals(Ground.GROUND, m.kind(23, F, 20), "open sky in front of it");
		assertEquals(Ground.GROUND, m.kind(29, G + 7, 20), "the hill top");
		List<RoutePlanner.Step> r = route(m, 10, F, 20, 50, F, 20);
		assertEquals(0, count(m, r, Ground.CAVE), "never through the cave: " + r);
		assertTrue(r.stream().anyMatch(s -> s.z() > 40), "round the end of the hill: " + r);
	}

	@Test
	void aTunnelLinedWithBuiltBlocksIsRoadAndWalked() {
		FakeBlocks w = hillWithATunnel(40);
		w.fill(24, G, 20, 34, G, 20, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		assertEquals(Ground.ROAD, m.kind(29, F, 20), "a built floor is road, not a cave");
		List<RoutePlanner.Step> r = route(m, 10, F, 20, 50, F, 20);
		assertTrue(passes(r, 29, F, 20), "through the built tunnel: " + r);
	}

	@Test
	void aCaveIsWalkedOnlyWhenThereIsNoOtherWay() {
		WalkMap m = hillWithATunnel(63).map(); // the hill crosses the whole field
		List<RoutePlanner.Step> r = route(m, 10, F, 20, 50, F, 20);
		assertTrue(passes(r, 29, F, 20), "through the cave, the only way: " + r);
	}

	@Test
	void aCaveIsDearerThanWater() {
		// the hill crosses the field, and a moat (x 40..41) cuts the far side: the only ways are through the cave, or ... the cave and the
		// moat both; and with a second gap in the hill flooded, a swim through it beats the cave
		FakeBlocks w = hillWithATunnel(63);
		w.fill(24, F, 44, 34, G + 6, 46, BlockInfo.AIR).fill(24, G - 1, 44, 34, G, 46, FakeBlocks.WATER); // a flooded gap through the hill
		WalkMap m = w.map();
		List<RoutePlanner.Step> r = route(m, 10, F, 20, 50, F, 20);
		assertEquals(0, count(m, r, Ground.CAVE), "swims through the flooded gap rather than the cave: " + r);
		assertTrue(count(m, r, Ground.WATER) > 0, "through the water: " + r);
	}

	@Test
	void underADeckUnderATreeAndInAnOpenCutIsNotACave() {
		WalkMap deck = WalkCellsTest.deck().map();
		assertEquals(Ground.GROUND, deck.kind(25, F, 5), "under a built deck");
		FakeBlocks w = new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G);
		w.fill(9, F + 3, 9, 11, F + 4, 11, FakeBlocks.LEAVES); // a canopy
		w.fill(30, F, 0, 40, F + 3, 47, FakeBlocks.STONE).fill(35, F, 0, 35, F + 3, 47, BlockInfo.AIR); // a cut through rock, open above
		WalkMap m = w.map();
		assertEquals(Ground.GROUND, m.kind(10, F, 10), "under leaves");
		assertEquals(Ground.GROUND, m.kind(35, F, 20), "in an open cut");
		assertEquals(Ground.ROAD, WalkCellsTestBasement.map().kind(33, 59, 33), "a basement with a built floor");
	}

	// ---- water

	/**
	 * A stream 2 wide (x 30..31) crosses the whole field; its only bridge is 40 blocks off the line. Swimming the stream is cheaper by the
	 * prices (2 water steps against about 60 more ground steps), but there is a dry way, so the route takes the bridge.
	 */
	@Test
	void aNarrowStreamIsNotSwumWhileADryWayExists() {
		FakeBlocks w = new FakeBlocks(0, 56, -16, 64, 24, 80).ground(G);
		w.fill(30, G - 1, -16, 31, G, 63, FakeBlocks.WATER).fill(29, G, 50, 32, G, 50, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		List<RoutePlanner.Step> r = route(m, 10, F, 10, 50, F, 10);
		assertEquals(0, count(m, r, Ground.WATER), "dry: " + r);
		assertTrue(passes(r, 30, F, 50), "over the bridge: " + r);
		// with no bridge, the stream is swum straight across
		w.fill(30, G, 50, 31, G, 50, FakeBlocks.WATER);
		WalkMap noBridge = w.map();
		List<RoutePlanner.Step> swim = route(noBridge, 10, F, 10, 50, F, 10);
		assertEquals(2, count(noBridge, swim, Ground.WATER), "straight across: " + swim);
	}

	/** A walker in the middle of a pond swims to the shore on the way to the target and never goes back into the water. */
	@Test
	void aWalkerInTheWaterSwimsOutAndStaysOut() {
		FakeBlocks w = new FakeBlocks(0, 56, 0, 64, 24, 64).ground(G);
		w.fill(20, G - 2, 10, 40, G, 50, FakeBlocks.WATER);
		WalkMap m = w.map();
		RoutePlanner.Plan p = new RoutePlanner().plan(m, 30, G, 30, 50, F, 30, WalkCosts.hired(), NONE);
		assertTrue(p.found() && p.surface(), "the way out is the dry way: " + p.status());
		List<RoutePlanner.Step> r = p.steps();
		int firstDry = 0;
		while (firstDry < r.size() && m.kind(r.get(firstDry).x(), r.get(firstDry).y(), r.get(firstDry).z()) == Ground.WATER) firstDry++;
		assertTrue(firstDry > 0 && firstDry < r.size(), "starts in the water and gets out: " + r);
		for (int i = firstDry; i < r.size(); i++) assertTrue(m.kind(r.get(i).x(), r.get(i).y(), r.get(i).z()) != Ground.WATER, "back in the water at " + r.get(i));
		assertTrue(firstDry <= 12, "the near shore on the way, not a long swim: " + firstDry);
	}

	/**
	 * A walker under a natural overhang on the bank of a stream 2 wide (a cave cell: stone two blocks over its head). The stream's bridge is
	 * 30 blocks off. A walker that starts in a cave may walk on through the cave to get out, but never on into the water: the route takes
	 * the bridge, though the swim is cheaper by the prices. (Kees's world: a shore under an overhang led a "dry" route into the lake.)
	 */
	@Test
	void aWalkerUnderAnOverhangDoesNotGoOnIntoTheWater() {
		FakeBlocks w = new FakeBlocks(0, 56, 0, 64, 24, 64).ground(G);
		w.fill(20, G - 1, 0, 21, G, 63, FakeBlocks.WATER).fill(19, G, 60, 22, G, 60, FakeBlocks.PLANKS);
		w.fill(14, F + 2, 26, 19, F + 2, 34, FakeBlocks.STONE).fill(14, F, 26, 14, F + 1, 34, FakeBlocks.STONE); // the overhang
		WalkMap m = w.map();
		assertEquals(Ground.CAVE, m.kind(18, F, 30), "under the overhang");
		List<RoutePlanner.Step> r = route(m, 18, F, 30, 45, F, 30);
		assertEquals(0, count(m, r, Ground.WATER), "never on from the overhang into the stream: " + r);
		assertTrue(passes(r, 20, F, 60), "over the bridge: " + r);
	}

	/** A target in the water two blocks off the shore: the route ends dry on the shore beside it, not in the water. */
	@Test
	void aTargetInTheWaterIsReachedFromTheShore() {
		FakeBlocks w = new FakeBlocks(0, 56, 0, 64, 24, 64).ground(G);
		w.fill(20, G - 2, 10, 40, G, 50, FakeBlocks.WATER);
		WalkMap m = w.map();
		assertEquals(Ground.WATER, m.kind(21, G, 30));
		List<RoutePlanner.Step> r = route(m, 5, F, 30, 21, G, 30);
		assertEquals(0, count(m, r, Ground.WATER), "dry all the way: " + r);
		RoutePlanner.Step end = r.get(r.size() - 1);
		assertTrue(Math.abs(end.x() - 21) <= 2 && Math.abs(end.z() - 30) <= 2, "on the shore beside it: " + end);
	}

	/** A plan swims straight across when the stream has no dry way at all: the planner says it is not the surface way. */
	@Test
	void aSwimIsNotTheSurfaceWay() {
		FakeBlocks w = new FakeBlocks(0, 56, 0, 64, 24, 64).ground(G);
		w.fill(30, G - 1, 0, 31, G, 63, FakeBlocks.WATER);
		RoutePlanner.Plan p = new RoutePlanner().plan(w.map(), 10, F, 10, 50, F, 10, WalkCosts.hired(), NONE);
		assertTrue(p.found(), p.status().toString());
		assertFalse(p.surface(), "a swim");
	}

	/** The basement scene of {@link WalkCellsTest#aBasementIsWalkedAndReachedByItsStairs}. */
	private static final class WalkCellsTestBasement {
		static WalkMap map() {
			FakeBlocks w = new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G);
			w.fill(30, 58, 30, 36, 58, 36, FakeBlocks.PLANKS).fill(30, 59, 30, 36, 61, 36, BlockInfo.AIR);
			for (int i = 0; i < 5; i++) w.fill(26 + i, G - i, 33, 26 + i, G, 33, BlockInfo.AIR).fill(26 + i, G - i - 1, 33, 26 + i, G - i - 1, 33, FakeBlocks.STAIRS);
			return w.map();
		}
	}
}
