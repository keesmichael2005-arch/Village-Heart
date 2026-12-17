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
 * Step 3 of the village-walking plan, on the 3D map of #79 (landscapes built column by column): the route planner. Hill, river and a bridge 40 blocks off the straight line: it crosses on the
 * bridge. A road 5 times longer still wins. No road: the shortest dry way. Water only when nothing dry exists. A blocked spot is gone
 * round. A goal below the map ends above it; a start below it is underground. With the ground price turned down to 5, a road 10 times longer loses and one 3
 * times longer wins. A full plan across a 300 x 300 map stays under a set time.
 */
class RoutePlannerTest {
	private static final int Y = 64;
	private static final LongPredicate NONE = c -> false;

	private static RoutePlanner.Plan plan(FakeGrid g, int fx, int fy, int fz, int tx, int ty, int tz, WalkCosts c, LongPredicate blocked) {
		return new RoutePlanner().plan(g.map(), fx, fy, fz, tx, ty, tz, c, blocked);
	}

	private static List<RoutePlanner.Step> route(FakeGrid g, int fx, int fz, int tx, int tz, WalkCosts c) {
		RoutePlanner.Plan p = plan(g, fx, g.y(fx, fz), fz, tx, g.y(tx, tz), tz, c, NONE);
		assertTrue(p.found(), "a route: " + p.status());
		return p.steps();
	}

	private static long count(FakeGrid g, List<RoutePlanner.Step> r, Ground kind) {
		return r.stream().filter(s -> g.kind(s.x(), s.z()) == kind).count();
	}

	/** Every step is one column on from the last (straight or diagonal) and at most one block up or down (these scenes have no slabs). */
	private static void assertWalkable(List<RoutePlanner.Step> r) {
		for (int i = 1; i < r.size(); i++) {
			RoutePlanner.Step a = r.get(i - 1), b = r.get(i);
			assertTrue(Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z())) == 1, "one column on: " + a + " -> " + b);
			assertTrue(b.y() - a.y() <= 1 && a.y() - b.y() <= Balance.PATH_MAX_DROP, "one block up or down: " + a + " -> " + b);
		}
	}

	/** Every step is at the map's walk height: on the surface, never in a cave below it. */
	private static void assertOnTheSurface(FakeGrid g, List<RoutePlanner.Step> r) {
		for (RoutePlanner.Step s : r) assertEquals(g.y(s.x(), s.z()), s.y(), "on the surface at " + s);
	}

	// ---- hill, river and the bridge

	/**
	 * The start is on a hill (falling one block a column from y 94 to 64), a river 6 wide runs across the whole map between the two ends,
	 * and the only bridge is 40 blocks off the straight line. The route comes down the hill, crosses on the bridge, never steps into the
	 * water, and stays on the surface.
	 */
	@Test
	void hillRiverAndABridgeFortyOffTheLine() {
		FakeGrid g = hillAndRiver(40);
		List<RoutePlanner.Step> r = route(g, 0, 0, 100, 0, WalkCosts.hired());
		assertEquals(0, count(g, r, Ground.WATER), "no water: " + r);
		assertEquals(6, count(g, r, Ground.BRIDGE), "over the whole bridge");
		assertTrue(r.stream().anyMatch(s -> s.z() == 40 && s.x() == 52), "on the bridge at z 40");
		assertWalkable(r);
		assertOnTheSurface(g, r);
		assertEquals(94, r.get(0).y(), "starts on the hill top");
	}

	/**
	 * A one-wide bridge across a lake (the GameTest lake scene). A diagonal step onto, along or off the bridge would cut across the corner of
	 * a water column, and a walker following it clips the water and falls in: every diagonal step on a dry route has dry columns on both
	 * sides.
	 */
	@Test
	void aDiagonalStepNeverCutsPastWater() {
		FakeGrid g = new FakeGrid(0, 0, 32, 32, Y).fill(12, 8, 19, 28, Ground.WATER).height(12, 8, 19, 28, Y - 1)
				.fill(12, 14, 19, 14, Ground.BRIDGE).height(12, 14, 19, 14, Y + 1);
		List<RoutePlanner.Step> r = route(g, 4, 18, 27, 18, WalkCosts.hired());
		assertEquals(0, count(g, r, Ground.WATER), "over the bridge: " + r);
		for (int i = 1; i < r.size(); i++) {
			RoutePlanner.Step a = r.get(i - 1), b = r.get(i);
			if (a.x() == b.x() || a.z() == b.z()) continue;
			assertTrue(g.kind(b.x(), a.z()) != Ground.WATER && g.kind(a.x(), b.z()) != Ground.WATER, "diagonal past water: " + a + " -> " + b);
		}
		assertWalkable(r);
	}

	/** The same river with no bridge anywhere: there is no dry way, so the route swims straight across (water only when nothing dry exists). */
	@Test
	void waterOnlyWhenNothingDryExists() {
		FakeGrid g = hillAndRiver(Integer.MIN_VALUE);
		List<RoutePlanner.Step> r = route(g, 0, 0, 100, 0, WalkCosts.hired());
		assertEquals(6, count(g, r, Ground.WATER), "straight across the river, no more water than its width");
		assertWalkable(r);
	}

	@Test
	void aLakeWithDryGroundRoundItIsWalkedRound() {
		FakeGrid g = new FakeGrid(-20, -40, 100, 80, Y).fill(20, -12, 30, 12, Ground.WATER);
		List<RoutePlanner.Step> r = route(g, 0, 0, 50, 0, WalkCosts.hired());
		assertEquals(0, count(g, r, Ground.WATER), "round the lake");
		assertTrue(r.size() < 70, "the short way round, not a long detour: " + r.size());
	}

	/** A guard prices ground like road, so a short swim costs less than a long walk round; it still keeps out of a lake it can walk round. */
	@Test
	void aGuardKeepsOutOfWaterItCanWalkRound() {
		FakeGrid g = new FakeGrid(-20, -40, 100, 80, Y).fill(20, -12, 30, 12, Ground.WATER);
		List<RoutePlanner.Step> r = route(g, 0, 0, 50, 0, WalkCosts.guard());
		assertEquals(0, count(g, r, Ground.WATER), "round the lake");
	}

	// ---- roads

	/** The two ends are 16 apart on the same road, which goes 80 blocks round (5 times as long): the route follows the road all the way. */
	@Test
	void aRoadFiveTimesLongerStillWins() {
		FakeGrid g = new FakeGrid(-30, -60, 80, 90, Y).fill(0, 0, 0, -32, Ground.ROAD).fill(0, -32, 16, -32, Ground.ROAD).fill(16, -32, 16, 0, Ground.ROAD);
		List<RoutePlanner.Step> r = route(g, 0, 0, 16, 0, WalkCosts.hired());
		assertTrue(count(g, r, Ground.GROUND) <= 2, "on the road (a corner may be cut): " + r);
		assertTrue(r.size() > 70, "round by the road: " + r.size());
	}

	/** With the ground price turned down to 5, a road 3 times longer than the straight line still wins. */
	@Test
	void groundPriceFiveARoadThreeTimesLongerWins() {
		FakeGrid g = uRoad(10);
		List<RoutePlanner.Step> r = route(g, 0, 0, 10, 0, WalkCosts.hired().withGround(5));
		assertTrue(r.stream().anyMatch(s -> s.z() == -10), "round by the road: " + r);
		assertTrue(count(g, r, Ground.GROUND) <= 2, "on the road (a corner may be cut): " + r);
	}

	/** With the ground price turned down to 5, a road 10 times longer than the straight line loses: the route goes straight over the grass. */
	@Test
	void groundPriceFiveARoadTenTimesLongerLoses() {
		FakeGrid g = uRoad(45);
		List<RoutePlanner.Step> r = route(g, 0, 0, 10, 0, WalkCosts.hired().withGround(5));
		assertEquals(11, r.size(), "straight across: " + r);
		assertTrue(r.stream().allMatch(s -> s.z() == 0));
	}

	/** The same road 10 times longer at the real ground price: the road wins, however much longer. */
	@Test
	void realGroundPriceARoadTenTimesLongerWins() {
		FakeGrid g = uRoad(45);
		List<RoutePlanner.Step> r = route(g, 0, 0, 10, 0, WalkCosts.hired());
		assertTrue(r.stream().anyMatch(s -> s.z() == -45), "round by the road: " + r.size());
		assertTrue(count(g, r, Ground.GROUND) <= 2, "on the road: " + r);
	}

	@Test
	void noRoadIsTheShortestDryWayOverHills() {
		// gentle hills: a step up or down of one block is walked; the route is still about the straight line
		FakeGrid g = new FakeGrid(-20, -40, 100, 80, Y);
		for (int x = -20; x < 80; x++) g.height(x, -40, x, 39, Y + (int) Math.round(4 * Math.sin(x / 6.0)));
		List<RoutePlanner.Step> r = route(g, 0, 0, 60, 0, WalkCosts.hired());
		assertEquals(61, r.size(), "straight across");
		assertWalkable(r);
		assertOnTheSurface(g, r);
	}

	// ---- each walker's own line across a wide way (#93; replaces keep right)

	/** The costs of hired walker {@code i} (1, 2, ...): its own line and its own preference among roads, fixed by its id. */
	private static WalkCosts walker(int i) {
		return WalkCosts.hired().forWalker(WalkCosts.seedOf(new java.util.UUID(i * 0x9E3779B97F4A7C15L, i)));
	}

	private static final int WALKERS = 5;

	/** A cobble road five wide (z 0..4) from x -10 to 99. */
	private static FakeGrid fiveWide() {
		return new FakeGrid(-10, -10, 110, 30, Y).fill(-10, 0, 99, 4, Ground.ROAD);
	}

	/** The z each walker's route is at when it passes x {@code at}. */
	private static int zAt(List<RoutePlanner.Step> r, int at) {
		return r.stream().filter(s -> s.x() == at).mapToInt(RoutePlanner.Step::z).findFirst().orElseThrow(() -> new AssertionError("never at x " + at + ": " + r));
	}

	/** The flat length of a route: a straight step is 1, a diagonal one 1.41. */
	private static double length(List<RoutePlanner.Step> r) {
		double len = 0;
		for (int i = 1; i < r.size(); i++) len += Math.hypot(r.get(i).x() - r.get(i - 1).x(), r.get(i).z() - r.get(i - 1).z());
		return len;
	}

	/**
	 * Five walkers going the same way along a road five wide, all from its middle to its middle, spread over the road's width: over the
	 * middle stretch they use at least three different lines (under keep right they all walked the one right-hand lane, nose to tail).
	 */
	@Test
	void fiveWalkersOnAFiveWideRoadUseAtLeastThreeLines() {
		FakeGrid g = fiveWide();
		java.util.Set<Integer> lines = new java.util.TreeSet<>();
		StringBuilder seen = new StringBuilder();
		for (int i = 1; i <= WALKERS; i++) {
			List<RoutePlanner.Step> r = route(g, 0, 2, 80, 2, walker(i));
			assertTrue(r.stream().allMatch(s -> g.kind(s.x(), s.z()) == Ground.ROAD), "on the road: " + r);
			for (int x = 24; x <= 56; x += 16) lines.add(zAt(r, x));
			seen.append(" walker ").append(i).append(": ").append(zAt(r, 24)).append('/').append(zAt(r, 40)).append('/').append(zAt(r, 56));
		}
		assertTrue(lines.size() >= 3, "lines used over the middle stretch " + lines + ":" + seen);
	}

	@Test
	void oneWalkerGetsTheSameRouteEveryTime() {
		FakeGrid g = fiveWide();
		RoutePlanner shared = new RoutePlanner();
		for (int i = 1; i <= WALKERS; i++) {
			List<RoutePlanner.Step> first = route(g, 0, 2, 80, 2, walker(i));
			for (int k = 0; k < 3; k++) {
				assertEquals(first, route(g, 0, 2, 80, 2, walker(i)), "walker " + i + ", a new planner");
				assertEquals(first, shared.plan(g.map(), 0, Y, 2, 80, Y, 2, walker(i), NONE).steps(), "walker " + i + ", a reused planner");
			}
		}
	}

	/** The line is fixed by the walker and drifts only a little from one 16 x 16 square to the next. */
	@Test
	void theLineIsTheWalkersOwnAndDriftsGently() {
		for (int i = 1; i <= WALKERS; i++) {
			WalkCosts c = walker(i);
			assertEquals(c.line(5, 5), walker(i).line(5, 5), "fixed by the walker");
			assertEquals(c.line(0, 0), c.line(15, 15), "one line in a square");
			for (int sq = 0; sq < 20; sq++) {
				int here = c.line(sq * 16, 0), next = c.line(sq * 16 + 16, 0);
				assertTrue(here >= 0 && here <= 1000, "a fraction of the width: " + here);
				assertTrue(Math.abs(here - next) <= 2 * WalkCosts.LINE_DRIFT, "drifts gently: " + here + " -> " + next);
			}
		}
		java.util.Set<Integer> lines = new java.util.HashSet<>();
		for (int i = 1; i <= 16; i++) lines.add(walker(i).line(0, 0) / 100);
		assertTrue(lines.size() >= 5, "different walkers, different lines: " + lines);
	}

	@Test
	void walkingTheOwnLineCostsLittle() {
		WalkCosts c = walker(1);
		for (int left = 0; left <= WalkCosts.LINE_CAP; left++) for (int right = 0; right <= WalkCosts.LINE_CAP; right++) {
			int extra = c.offLine(left, right, 0, 0);
			assertTrue(extra >= 0 && extra <= Balance.WALK_LANE_COST, "a few tenths of a road step at most: " + extra);
			if (left + right == 0) assertEquals(0, extra, "a way one wide has no line");
		}
		assertEquals(0, WalkCosts.guard().offLine(2, 2, 0, 0), "a guard on patrol has no line");
	}

	/** Walking its own line, a route is at most 5% longer than the same walker's route with no line (lane price 0). */
	@Test
	void theLineAddsAtMostFivePercentToARoute() {
		FakeGrid straight = fiveWide();
		// an L of road five wide: east along z 0..4, then south along x 60..64
		FakeGrid bend = new FakeGrid(-10, -10, 90, 90, Y).fill(-10, 0, 64, 4, Ground.ROAD).fill(60, 0, 64, 69, Ground.ROAD);
		for (int i = 1; i <= WALKERS; i++) {
			double with = length(route(straight, 0, 2, 80, 2, walker(i))), without = length(route(straight, 0, 2, 80, 2, walker(i).withLane(0)));
			assertTrue(with <= without * 1.05, "walker " + i + " on the straight road: " + with + " against " + without);
			with = length(route(bend, 0, 2, 62, 60, walker(i)));
			without = length(route(bend, 0, 2, 62, 60, walker(i).withLane(0)));
			assertTrue(with <= without * 1.05, "walker " + i + " round the bend: " + with + " against " + without);
		}
	}

	/** A road that connects still beats a short cut over the grass, whatever the walker's line (the road is two wide and goes 30 round). */
	@Test
	void aRoadStillBeatsAGroundShortCut() {
		FakeGrid g = new FakeGrid(-10, 0, 40, 60, Y).fill(-1, 10, 0, 40, Ground.ROAD).fill(-1, 9, 13, 10, Ground.ROAD).fill(12, 10, 13, 40, Ground.ROAD);
		for (int i = 1; i <= WALKERS; i++) {
			List<RoutePlanner.Step> r = route(g, 0, 44, 12, 44, walker(i));
			assertTrue(r.size() > 60, "walker " + i + " follows the whole road: " + r.size());
			assertTrue(count(g, r.subList(5, r.size() - 5), Ground.GROUND) == 0, "walker " + i + " never leaves the road: " + r);
		}
		FakeGrid u = uRoad(45);
		for (int i = 1; i <= WALKERS; i++) assertTrue(route(u, 0, 0, 10, 0, walker(i)).stream().anyMatch(s -> s.z() == -45), "walker " + i + " round by the road");
	}

	/** A bridge one wide over a lake is still crossed, never swum round, by every walker. */
	@Test
	void aBridgeOneWideIsStillUsed() {
		FakeGrid g = new FakeGrid(0, 0, 32, 32, Y).fill(12, 8, 19, 28, Ground.WATER).height(12, 8, 19, 28, Y - 1)
				.fill(12, 14, 19, 14, Ground.BRIDGE).height(12, 14, 19, 14, Y + 1);
		FakeGrid river = hillAndRiver(40);
		for (int i = 1; i <= WALKERS; i++) {
			List<RoutePlanner.Step> r = route(g, 4, 18, 27, 18, walker(i));
			assertEquals(0, count(g, r, Ground.WATER), "walker " + i + " over the bridge: " + r);
			assertEquals(8, count(g, r, Ground.BRIDGE), "walker " + i + " over the whole bridge: " + r);
			List<RoutePlanner.Step> far = route(river, 0, 0, 100, 0, walker(i));
			assertEquals(0, count(river, far, Ground.WATER), "walker " + i + " over the river's bridge");
			assertEquals(6, count(river, far, Ground.BRIDGE), "walker " + i + " over the whole bridge 40 off the line");
		}
	}

	/** A way one wide is walked exactly as with no line: there is one position across it. */
	@Test
	void aWayOneWideIsWalkedAsWithNoLine() {
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 0, Ground.ROAD);
		for (int i = 1; i <= WALKERS; i++) {
			List<RoutePlanner.Step> r = route(g, 0, 0, 48, 0, walker(i));
			assertEquals(route(g, 0, 0, 48, 0, walker(i).withLane(0)), r, "walker " + i + ": the same route with or without lines");
			assertTrue(r.stream().allMatch(s -> s.z() == 0), "never onto the grass beside it: " + r);
		}
	}

	/** The line never takes a walker off the road's kind or up or down a block (cells of another kind or height are not across the way). */
	@Test
	void theLineNeverLeavesTheRoadNorChangesHeight() {
		// the road is one wide; south of it is grass at the same height, and a raised road strip one block up beyond that
		FakeGrid g = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 0, Ground.ROAD).fill(-10, 2, 59, 2, Ground.ROAD).height(-10, 2, 59, 2, Y + 1);
		// a road two wide whose south lane is a block higher
		FakeGrid h = new FakeGrid(-10, -10, 70, 30, Y).fill(-10, 0, 59, 1, Ground.ROAD).height(-10, 1, 59, 1, Y + 1);
		for (int i = 1; i <= WALKERS; i++) {
			assertTrue(route(g, 0, 0, 48, 0, walker(i)).stream().allMatch(s -> s.z() == 0 && s.y() == Y), "walker " + i + " on the road at its own height");
			assertTrue(route(h, 0, 0, 48, 0, walker(i)).stream().allMatch(s -> s.z() == 0 && s.y() == Y), "walker " + i + " never up onto the raised lane");
		}
	}

	// ---- blocked spots

	/** A wall with two gaps: the route takes the near gap; with that gap blocked it goes round by the far one; with both blocked there is none. */
	@Test
	void aBlockedSpotIsGoneRound() {
		FakeGrid g = new FakeGrid(-20, -40, 80, 80, Y).fill(20, -40, 20, 39, Ground.CLOSED).set(20, 0, Ground.GROUND).set(20, 20, Ground.GROUND);
		List<RoutePlanner.Step> open = route(g, 0, 0, 40, 0, WalkCosts.hired());
		assertTrue(open.contains(new RoutePlanner.Step(20, Y, 0)), "through the near gap");

		long near = WalkMap.cell(20, Y, 0);
		RoutePlanner.Plan round = plan(g, 0, Y, 0, 40, Y, 0, WalkCosts.hired(), c -> c == near);
		assertTrue(round.found(), round.status().toString());
		assertTrue(round.steps().contains(new RoutePlanner.Step(20, Y, 20)), "through the far gap");
		assertFalse(round.steps().stream().anyMatch(s -> s.x() == 20 && s.z() == 0), "never the blocked spot");

		long far = WalkMap.cell(20, Y, 20);
		RoutePlanner.Plan none = plan(g, 0, Y, 0, 40, Y, 0, WalkCosts.hired(), c -> c == near || c == far);
		assertEquals(RoutePlanner.Status.NO_ROUTE, none.status());
	}

	/**
	 * The only gap in a long wall is 70 blocks off the line, farther than the usual search box reaches ({@link Balance#WALK_PLAN_MARGIN}):
	 * the usual plan finds no route, the wide plan (which a walk makes next) goes round by the gap.
	 */
	@Test
	void aWayRoundFartherOffThanTheUsualBoxIsFoundByTheWidePlan() {
		FakeGrid g = new FakeGrid(-60, -150, 160, 300, Y).fill(20, -150, 20, 149, Ground.CLOSED).set(20, 70, Ground.GROUND);
		assertEquals(RoutePlanner.Status.NO_ROUTE, plan(g, 0, Y, 0, 40, Y, 0, WalkCosts.hired(), NONE).status(), "beyond the usual box");
		RoutePlanner.Plan wide = new RoutePlanner().planWide(g.map(), 0, Y, 0, 40, Y, 0, WalkCosts.hired(), NONE);
		assertTrue(wide.found(), wide.status().toString());
		assertTrue(wide.steps().contains(new RoutePlanner.Step(20, Y, 70)), "through the far gap");
		assertWalkable(wide.steps());
	}

	@Test
	void theSpotTheWalkerStandsOnNeverCountsAsBlocked() {
		FakeGrid g = new FakeGrid(-20, -20, 60, 40, Y);
		long start = WalkMap.cell(0, Y, 0);
		RoutePlanner.Plan p = plan(g, 0, Y, 0, 20, Y, 0, WalkCosts.hired(), c -> c == start);
		assertTrue(p.found(), p.status().toString());
		assertEquals(new RoutePlanner.Step(0, Y, 0), p.steps().get(0));
	}

	@Test
	void blockedSpotsExpire() {
		BlockedSpots b = new BlockedSpots();
		b.block(3, 70, 4, 100, Balance.WALK_BLOCKED_TICKS);
		assertTrue(b.blocked(3, 70, 4, 100));
		assertFalse(b.blocked(3, 74, 4, 100), "another cell of the column (under a deck, on it)");
		assertTrue(b.blocked(BlockedSpots.column(3, 4), 100 + Balance.WALK_BLOCKED_TICKS - 1), "the column holds a blocked cell");
		assertFalse(b.blocked(3, 70, 4, 100 + Balance.WALK_BLOCKED_TICKS), "expired");
		assertFalse(b.blocked(4, 70, 3, 100));
		b.prune(100 + Balance.WALK_BLOCKED_TICKS);
		assertEquals(0, b.size());
	}

	// ---- buildings and caves

	/** A goal below the surface (the mine): the route ends on the surface above it and never goes below the surface on the way. */
	@Test
	void aGoalBelowTheSurfaceEndsOnTheSurfaceAboveIt() {
		FakeGrid g = new FakeGrid(-20, -20, 100, 40, Y);
		RoutePlanner.Plan p = plan(g, 0, Y, 0, 50, Y - 20, 0, WalkCosts.hired(), NONE);
		assertTrue(p.found(), p.status().toString());
		assertEquals(new RoutePlanner.Step(50, Y, 0), p.steps().get(p.steps().size() - 1), "right above the goal");
		assertOnTheSurface(g, p.steps());
	}

	/** A walker below the surface with no open surface at about its height nearby is underground: there is no route from there. */
	@Test
	void aStartBelowTheSurfaceIsUnderground() {
		FakeGrid g = new FakeGrid(-20, -20, 100, 40, Y);
		RoutePlanner.Plan p = plan(g, 0, Y - 20, 0, 50, Y, 0, WalkCosts.hired(), NONE);
		assertEquals(RoutePlanner.Status.UNDERGROUND, p.status());
		assertTrue(p.steps().isEmpty());
	}

	// ---- speed

	/** A plan across a 300 x 300 village of hills, a river, a bridge and roads is found (within the planner's node limit). */
	@Test
	void aPlanAcrossThreeHundredBlocksIsFound() {
		FakeGrid g = bigVillage();
		RoutePlanner.Plan p = plan(g, 0, g.y(0, 0), 0, 299, g.y(299, 299), 299, WalkCosts.hired(), NONE);
		assertTrue(p.found(), p.status().toString());
		assertEquals(0, count(g, p.steps(), Ground.WATER), "over the bridge");
		assertWalkable(p.steps());
	}

	/**
	 * Wall clock: a full plan corner to corner across the 300 x 300 village stays under {@code LIMIT_MS}. At most two plans run in one
	 * 50 ms server tick ({@link Balance#WALK_PLANS_PER_TICK}). Runs in perfTest (alone); batches until one median is under the limit.
	 */
	@Test
	@Tag("perf")
	void aFullPlanAcrossThreeHundredBlocksIsFast() throws InterruptedException {
		final long limitMs = 40;
		FakeGrid g = bigVillage();
		RoutePlanner planner = new RoutePlanner();
		for (int i = 0; i < 5; i++) planner.plan(g.map(), 0, g.y(0, 0), 0, 299, g.y(299, 299), 299, WalkCosts.hired(), NONE);
		long best = Long.MAX_VALUE;
		List<Long> medians = new ArrayList<>();
		for (int batch = 0; batch < 20 && best > limitMs * 1_000_000L; batch++) {
			List<Long> times = new ArrayList<>();
			for (int i = 0; i < 7; i++) {
				long t0 = System.nanoTime();
				RoutePlanner.Plan p = planner.plan(g.map(), 0, g.y(0, 0), 0, 299, g.y(299, 299), 299, WalkCosts.hired(), NONE);
				times.add(System.nanoTime() - t0);
				assertTrue(p.found());
			}
			Collections.sort(times);
			medians.add(times.get(times.size() / 2));
			best = Math.min(best, times.get(times.size() / 2));
			Thread.sleep(50);
		}
		System.out.println("perf RoutePlanner 300x300: best median " + best / 1_000_000.0 + " ms (limit " + limitMs + " ms), batches " + medians);
		assertTrue(best <= limitMs * 1_000_000L, "best median " + best / 1_000_000.0 + " ms");
	}

	// ---- scenes

	/**
	 * x from -20 to 129, z from -60 to 59. A hill falls one block a column from y 94 at x 0 to y 64 at x 30; a river 6 wide (x 50 to 55)
	 * runs across the whole map; a plank bridge crosses it at {@code bridgeZ} (none when {@link Integer#MIN_VALUE}).
	 */
	private static FakeGrid hillAndRiver(int bridgeZ) {
		FakeGrid g = new FakeGrid(-20, -60, 150, 120, Y);
		for (int x = -20; x < 30; x++) g.height(x, -60, x, 59, Y + Math.min(30, 30 - x));
		g.fill(50, -60, 55, 59, Ground.WATER).height(50, -60, 55, 59, Y - 1);
		if (bridgeZ != Integer.MIN_VALUE) g.fill(50, bridgeZ, 55, bridgeZ, Ground.BRIDGE).height(50, bridgeZ, 55, bridgeZ, Y);
		return g;
	}

	/** Road ends at (0, 0) and (10, 0), joined by a road that goes {@code depth} north and back: 2 x depth + 10 long. */
	private static FakeGrid uRoad(int depth) {
		return new FakeGrid(-30, -60, 70, 90, Y).fill(0, 0, 0, -depth, Ground.ROAD).fill(0, -depth, 10, -depth, Ground.ROAD).fill(10, -depth, 10, 0, Ground.ROAD);
	}

	/**
	 * x and z from -50 to 349 (the search box of a corner-to-corner plan across 0..299): gentle hills, a river 8 wide across the middle
	 * with one bridge, a road every 60 blocks each way, and some closed patches (trees).
	 */
	static FakeGrid bigVillage() {
		FakeGrid g = new FakeGrid(-50, -50, 400, 400, Y);
		for (int x = -50; x < 350; x++) for (int z = -50; z < 350; z++) {
			int y = Y + (int) Math.round(6 * Math.sin(x / 23.0) * Math.cos(z / 31.0));
			g.height(x, z, x, z, y);
			if (Math.floorMod(x * 7 + z * 13, 97) == 0) g.set(x, z, Ground.CLOSED);
		}
		for (int k = 0; k < 350; k += 60) {
			g.fill(k, -50, k, 349, Ground.ROAD);
			g.fill(-50, k, 349, k, Ground.ROAD);
		}
		g.fill(-50, 146, 349, 153, Ground.WATER);
		g.fill(200, 146, 200, 153, Ground.BRIDGE);
		for (int z = 146; z <= 153; z++) g.height(200, z, 200, z, g.y(200, 145));
		return g;
	}
}
