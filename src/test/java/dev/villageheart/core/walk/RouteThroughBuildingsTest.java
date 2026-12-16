package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongPredicate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Step 2 of the 3D walking plan (#79): the planner on the 3D map. A road wins over a far shorter dry way; a bridge beats swimming; the route
 * goes in through the door, not the window; the loft is reached up the ladder; a target on a deck ends on the deck, not under it, and is
 * reached by the stairs. A plan across a made-up village three times the size of the default claim stays within a time and memory limit.
 */
class RouteThroughBuildingsTest {
	private static final int G = 64;
	private static final int F = G + 1;
	private static final LongPredicate NONE = c -> false;

	private static List<RoutePlanner.Step> route(WalkMap m, int fx, int fy, int fz, int tx, int ty, int tz) {
		RoutePlanner.Plan p = new RoutePlanner().plan(m, fx, fy, fz, tx, ty, tz, WalkCosts.hired(), NONE);
		assertTrue(p.found(), "a route: " + p.status());
		assertMoves(m, p.steps());
		return p.steps();
	}

	/** Every step of the route is a move of the map. */
	private static void assertMoves(WalkMap m, List<RoutePlanner.Step> r) {
		for (int i = 1; i < r.size(); i++) {
			RoutePlanner.Step a = r.get(i - 1), b = r.get(i);
			assertTrue(m.canMove(a.x(), a.y(), a.z(), b.x(), b.y(), b.z()), "a move: " + a + " -> " + b);
		}
	}

	private static boolean passes(List<RoutePlanner.Step> r, int x, int y, int z) { return r.contains(new RoutePlanner.Step(x, y, z)); }

	@Test
	void aRoadWinsOverAFarShorterDryWay() {
		// the ends are 12 apart; a cobble road joins them going 30 blocks north and back
		FakeBlocks w = new FakeBlocks(-16, 56, -48, 64, 20, 80).ground(G);
		w.fill(0, G, 0, 0, G, -30, FakeBlocks.COBBLE).fill(0, G, -30, 12, G, -30, FakeBlocks.COBBLE).fill(12, G, -30, 12, G, 0, FakeBlocks.COBBLE);
		List<RoutePlanner.Step> r = route(w.map(), 0, F, 0, 12, F, 0);
		assertTrue(passes(r, 6, F, -30), "round by the road: " + r);
		WalkMap m = w.map();
		assertTrue(r.stream().filter(s -> m.kind(s.x(), s.y(), s.z()) == Ground.GROUND).count() <= 2, "on the road: " + r);
	}

	@Test
	void aBridgeBeatsSwimming() {
		// a river x 20..27 across the whole map, 3 deep; a plank bridge 30 blocks off the straight line
		FakeBlocks w = new FakeBlocks(0, 56, -48, 48, 20, 96).ground(G);
		w.fill(20, G - 2, -48, 27, G, 47, FakeBlocks.WATER).fill(19, G, 30, 28, G, 30, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		List<RoutePlanner.Step> r = route(m, 5, F, 0, 40, F, 0);
		assertEquals(0, r.stream().filter(s -> m.kind(s.x(), s.y(), s.z()) == Ground.WATER).count(), "dry: " + r);
		assertTrue(passes(r, 24, F, 30), "over the bridge");
		// with the bridge gone, the river is swum straight across
		w.fill(19, G, 30, 28, G, 30, FakeBlocks.WATER).set(19, G, 30, FakeBlocks.GRASS).set(28, G, 30, FakeBlocks.GRASS);
		WalkMap noBridge = w.map();
		List<RoutePlanner.Step> swim = route(noBridge, 5, F, 0, 40, F, 0);
		assertEquals(8, swim.stream().filter(s -> noBridge.kind(s.x(), s.y(), s.z()) == Ground.WATER).count(), "straight across: " + swim);
	}

	/**
	 * The house of {@link WalkCellsTest#house()} with a one-high open window in its west wall at (10, 66, 13), straight in line between the
	 * two ends, and the door in the north wall. The route goes round to the door, in and out.
	 */
	@Test
	void theRouteGoesInThroughTheDoorNotTheWindow() {
		FakeBlocks w = WalkCellsTest.house();
		w.set(10, F + 1, 13, BlockInfo.AIR); // a one-high window, straight in line
		WalkMap m = w.map();
		List<RoutePlanner.Step> r = route(m, 2, F, 13, 13, F, 13);
		assertTrue(passes(r, 13, F, 10), "through the door: " + r);
		assertFalse(r.stream().anyMatch(s -> s.x() == 10 && s.z() == 13), "never the window");
		assertEquals(new RoutePlanner.Step(13, F, 13), r.get(r.size() - 1), "ends at the target inside");
		// and out again
		List<RoutePlanner.Step> out = route(m, 13, F, 13, 2, F, 13);
		assertTrue(passes(out, 13, F, 10), "out through the door");
	}

	@Test
	void theLoftIsReachedUpTheLadder() {
		FakeBlocks w = WalkCellsTest.loft();
		w.walls(9, 9, 16, 16, F, G + 7, FakeBlocks.PLANKS).set(14, F, 9, FakeBlocks.DOOR).set(14, F + 1, 9, FakeBlocks.DOOR);
		WalkMap m = w.map();
		List<RoutePlanner.Step> r = route(m, 2, F, 2, 14, G + 5, 14);
		for (int y = F; y <= G + 4; y++) assertTrue(passes(r, 12, y, 12), "up the ladder at " + y + ": " + r);
		assertEquals(new RoutePlanner.Step(14, G + 5, 14), r.get(r.size() - 1), "on the loft");
		assertTrue(passes(r, 14, F, 9), "in by the door");
	}

	@Test
	void aTargetOnADeckEndsOnTheDeckNotUnderIt() {
		WalkMap m = WalkCellsTest.deck().map();
		List<RoutePlanner.Step> r = route(m, 30, F, 15, 25, G + 5, 5);
		assertEquals(new RoutePlanner.Step(25, G + 5, 5), r.get(r.size() - 1), "on the deck");
		assertTrue(passes(r, 17, F + 2, 5), "up the stairs: " + r);
		// from under the deck to right above: out, round, up the stairs
		List<RoutePlanner.Step> up = route(m, 25, F, 5, 25, G + 5, 5);
		assertTrue(passes(up, 18, F + 3, 5), "up the stairs: " + up);
		assertEquals(new RoutePlanner.Step(25, G + 5, 5), up.get(up.size() - 1));
	}

	@Test
	void aTargetInABedEndsBesideIt() {
		FakeBlocks w = WalkCellsTest.house();
		w.set(14, F, 14, FakeBlocks.BED).set(14, F, 15, FakeBlocks.BED);
		w.fill(10, F + 2, 10, 16, F + 2, 16, FakeBlocks.PLANKS); // a low ceiling: no room on the bed itself
		w.set(13, F + 2, 10, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		assertFalse(m.isCell(14, F, 14), "no room on the bed under the ceiling");
		List<RoutePlanner.Step> r = route(m, 13, F, 5, 14, F, 14);
		RoutePlanner.Step end = r.get(r.size() - 1);
		assertEquals(F, end.y(), "on the floor");
		assertTrue(Math.abs(end.x() - 14) <= 1 && Math.abs(end.z() - 14) <= 1, "beside the bed: " + end);
	}

	/**
	 * A target that is a block to stand beside, not on: a bed and a chest (the floor would be inside the block) and a full-block
	 * workstation (the cell would be on top of it), in the open house. The route ends on the floor beside each, never on top: a walker
	 * that climbs onto its job block is moved off it again (Minecraft's walker jumps up onto a chest or a workstation now that the route's
	 * node aims at its top).
	 */
	@Test
	void aTargetBlockIsReachedBesideItNotOnIt() {
		FakeBlocks w = WalkCellsTest.house();
		long chest = BlockInfo.of(14, 0, 0, BlockInfo.Material.BUILT, 40);
		w.set(14, F, 14, FakeBlocks.BED).set(12, F, 14, chest).set(11, F, 12, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		assertTrue(m.isCell(14, F, 14) && m.isCell(12, F, 14) && m.isCell(11, F + 1, 12), "each can be stood on");
		for (int[] t : new int[][] {{14, F, 14}, {12, F, 14}, {11, F, 12}}) {
			List<RoutePlanner.Step> r = route(m, 13, F, 5, t[0], t[1], t[2]);
			RoutePlanner.Step end = r.get(r.size() - 1);
			assertEquals(F, end.y(), "on the floor, not on the block at " + java.util.Arrays.toString(t) + ": " + end);
			assertTrue(m.floor(end.x(), end.y(), end.z()) == 0, "on the floor: " + end);
			assertTrue(Math.abs(end.x() - t[0]) <= 2 && Math.abs(end.z() - t[2]) <= 2 && !(end.x() == t[0] && end.z() == t[2]), "beside it: " + end);
		}
	}

	/** West and north of 0 a packed cell is a negative number: the walker there is still on the map (it was read as off the map). */
	@Test
	void aWalkWestAndNorthOfZeroIsPlanned() {
		FakeBlocks w = new FakeBlocks(-64, 56, -64, 64, 20, 64).ground(G);
		WalkMap m = w.map();
		assertTrue(m.standCell(-60, F, -60) != WalkMap.NONE, "standing on the map");
		List<RoutePlanner.Step> r = route(m, -60, F, -60, -20, F, -5);
		assertEquals(new RoutePlanner.Step(-20, F, -5), r.get(r.size() - 1));
		assertEquals(new RoutePlanner.Step(-60, F, -60), r.get(0));
		assertTrue(w.map().standCell(-60, F - 30, -60) == WalkMap.NONE, "deep below the map");
	}

	@Test
	void aWalledInTargetHasNoRoute() {
		FakeBlocks w = WalkCellsTest.house();
		w.set(13, F, 10, FakeBlocks.PLANKS).set(13, F + 1, 10, FakeBlocks.PLANKS);
		RoutePlanner planner = new RoutePlanner();
		RoutePlanner.Plan p = planner.plan(w.map(), 2, F, 2, 13, F, 13, WalkCosts.hired(), NONE);
		assertEquals(RoutePlanner.Status.NO_ROUTE, p.status());
		assertEquals(0, planner.lastExpanded(), "the regions show there is no way: no detailed search");
	}

	// ---- a village three times the size of the default claim

	/** The side of the made-up village: three times the default claim (2 x {@link Balance#CLAIM_RADIUS}). */
	private static final int SIDE = 3 * 2 * Balance.CLAIM_RADIUS;

	@Test
	void aPlanAcrossTheBigVillageIsFound() {
		FakeBlocks w = bigVillage();
		WalkMap m = w.map();
		RoutePlanner.Plan p = new RoutePlanner().planWide(m, 3, F, 3, SIDE - 4, F, SIDE - 4, WalkCosts.hired(), NONE);
		assertTrue(p.found(), p.status().toString());
		assertMoves(m, p.steps());
		assertEquals(0, p.steps().stream().filter(s -> m.kind(s.x(), s.y(), s.z()) == Ground.WATER).count(), "over a bridge");
	}

	/**
	 * Wall clock and memory: a plan corner to corner across the made-up village stays under {@code limitMs} (at most
	 * {@link Balance#WALK_PLANS_PER_TICK} plans run in one 50 ms tick), and a chunk of its map holds no more than {@code limitBytes}. Runs in
	 * perfTest (alone); batches until one median is under the limit.
	 */
	@Test
	@Tag("perf")
	void aPlanAcrossTheBigVillageIsFastAndSmall() throws InterruptedException {
		final long limitMs = 40;
		final long limitBytes = 12_000;
		FakeBlocks w = bigVillage();
		WalkMap m = w.map();
		long bytes = 0;
		for (long k : m.pieceKeys()) bytes += m.at(WalkMap.keyX(k), WalkMap.keyZ(k)).bytes();
		long perChunk = bytes / m.pieceCount();
		RoutePlanner planner = new RoutePlanner();
		for (int i = 0; i < 5; i++) planner.planWide(m, 3, F, 3, SIDE - 4, F, SIDE - 4, WalkCosts.hired(), NONE);
		long best = Long.MAX_VALUE;
		List<Long> medians = new ArrayList<>();
		for (int batch = 0; batch < 20 && best > limitMs * 1_000_000L; batch++) {
			List<Long> times = new ArrayList<>();
			for (int i = 0; i < 7; i++) {
				long t0 = System.nanoTime();
				RoutePlanner.Plan p = planner.planWide(m, 3, F, 3, SIDE - 4, F, SIDE - 4, WalkCosts.hired(), NONE);
				times.add(System.nanoTime() - t0);
				assertTrue(p.found());
			}
			Collections.sort(times);
			medians.add(times.get(times.size() / 2));
			best = Math.min(best, times.get(times.size() / 2));
			Thread.sleep(50);
		}
		System.out.println("perf walk3d village " + SIDE + "x" + SIDE + ": best median " + best / 1_000_000.0 + " ms (limit " + limitMs + " ms), batches "
				+ medians + "; cells looked at " + planner.lastExpanded() + "; " + perChunk + " bytes a chunk (limit " + limitBytes + ")");
		assertTrue(best <= limitMs * 1_000_000L, "best median " + best / 1_000_000.0 + " ms");
		assertTrue(perChunk <= limitBytes, perChunk + " bytes a chunk");
	}

	/**
	 * A village {@link #SIDE} blocks a side: gentle hills, a cobble road every 40 blocks each way, a house with a door and a loft every
	 * road block, a deck here and there, tree crowns, and a river 8 wide across the middle with a bridge every 120 blocks.
	 */
	static FakeBlocks bigVillage() {
		FakeBlocks w = new FakeBlocks(0, 52, 0, SIDE, 28, SIDE);
		for (int x = 0; x < SIDE; x++) for (int z = 0; z < SIDE; z++) {
			int top = G + (int) Math.round(3 * Math.sin(x / 23.0) * Math.cos(z / 31.0));
			w.fill(x, 52, z, x, top - 1, z, FakeBlocks.DIRT).set(x, top, z, FakeBlocks.GRASS);
		}
		for (int k = 0; k < SIDE; k += 40) {
			for (int i = 0; i < SIDE; i++) {
				w.set(k, topOf(w, k, i), i, FakeBlocks.COBBLE);
				w.set(i, topOf(w, i, k), k, FakeBlocks.COBBLE);
			}
		}
		for (int bx = 10; bx + 10 < SIDE; bx += 40) for (int bz = 10; bz + 10 < SIDE; bz += 40) {
			int floor = topOf(w, bx + 3, bz + 3);
			w.fill(bx, floor + 1, bz, bx + 6, floor + 3, bz + 6, BlockInfo.AIR);
			w.fill(bx, floor, bz, bx + 6, floor, bz + 6, FakeBlocks.PLANKS);
			w.walls(bx, bz, bx + 6, bz + 6, floor + 1, floor + 3, FakeBlocks.PLANKS);
			w.fill(bx, floor + 4, bz, bx + 6, floor + 4, bz + 6, FakeBlocks.PLANKS);
			w.set(bx + 3, floor + 1, bz, FakeBlocks.DOOR).set(bx + 3, floor + 2, bz, FakeBlocks.DOOR);
			if ((bx / 40 + bz / 40) % 3 == 0) {
				// a deck east of the house
				w.fill(bx + 8, floor + 3, bz, bx + 14, floor + 3, bz + 6, FakeBlocks.PLANKS);
			} else if ((bx / 40 + bz / 40) % 3 == 1) {
				// a tree crown
				w.fill(bx + 9, floor + 3, bz + 9, bx + 13, floor + 5, bz + 13, FakeBlocks.LEAVES);
			}
		}
		int rz = SIDE / 2 - 4;
		for (int x = 0; x < SIDE; x++) {
			w.fill(x, G - 4, rz, x, G + 4, rz + 7, BlockInfo.AIR);
			w.fill(x, G - 5, rz, x, G - 5, rz + 7, FakeBlocks.STONE);
			w.fill(x, G - 4, rz, x, G - 2, rz + 7, FakeBlocks.WATER);
		}
		for (int bx = 60; bx < SIDE; bx += 120) {
			w.fill(bx, G - 1, rz - 1, bx + 1, G - 1, rz + 8, FakeBlocks.PLANKS);
			for (int z = rz - 8; z <= rz + 15; z++) if (z < rz || z > rz + 7) for (int x = bx; x <= bx + 1; x++) {
				// a ramp down to the bridge: one block a column
				int t = topOf(w, x, z);
				int want = G - 1 + Math.abs(z < rz ? rz - 1 - z : z - rz - 8);
				if (t > want) w.fill(x, want + 1, z, x, t, z, BlockInfo.AIR).set(x, want, z, FakeBlocks.COBBLE);
			}
		}
		return w;
	}

	private static int topOf(FakeBlocks w, int x, int z) {
		for (int y = 79; y >= 52; y--) if (w.block(x, y, z) != BlockInfo.AIR && w.block(x, y, z) != FakeBlocks.LEAVES) return y;
		return 52;
	}

	/** Two ends farther apart than WALK_PLAN_MAX_SPAN: no route, at once, and no box of millions of chunks (a GameTest hung on one). */
	@Test
	void endsFartherApartThanTheWidestBoxHaveNoRoute() {
		WalkMap m = WalkCellsTest.house().map();
		long t0 = System.nanoTime();
		RoutePlanner.Plan p = new RoutePlanner().planWide(m, 2, F, 2, 2 + 5_000_000, F, 2, WalkCosts.hired(), NONE);
		assertEquals(RoutePlanner.Status.NO_ROUTE, p.status());
		assertTrue(System.nanoTime() - t0 < 1_000_000_000L, "at once");
		assertTrue(RoutePlanner.tooFar(0, 0, Balance.WALK_PLAN_MAX_SPAN + 1, 0));
		assertFalse(RoutePlanner.tooFar(0, 0, Balance.WALK_PLAN_MAX_SPAN, -Balance.WALK_PLAN_MAX_SPAN));
	}
}
