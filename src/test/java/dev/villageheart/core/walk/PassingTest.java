package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.walk.Passing.Action;
import dev.villageheart.core.walk.Passing.Decision;
import dev.villageheart.core.walk.Passing.Other;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Passing oncoming walkers (#79 phase 3): a walker coming the other way on the next cells is passed by stepping aside; where there is no
 * room beside the way (a bridge one wide, a doorway) one waits before the narrow stretch, the one already on it goes on, and of two not on
 * it yet the lower id goes first.
 */
class PassingTest {
	private static final int Y = 64;

	/** A straight route east along z from x0 to x1. */
	private static List<RoutePlanner.Step> east(int x0, int x1, int z) {
		List<RoutePlanner.Step> r = new ArrayList<>();
		for (int x = x0; x <= x1; x++) r.add(new RoutePlanner.Step(x, Y, z));
		return r;
	}

	/** Walking west (heading -1, 0) at the centre of column (x, z). */
	private static Other west(int id, double x, int z) { return new Other(id, x + 0.5, Y, z + 0.5, -1, 0); }

	private static Decision decide(FakeGrid g, List<RoutePlanner.Step> route, int progress, int me, List<Other> others) {
		RoutePlanner.Step s = route.get(progress);
		return Passing.decide(g.map(), route, progress, me, s.x() + 0.5, Y, s.z() + 0.5, others, c -> false);
	}

	private static String cell(long c) { return Trail.unpackX(c) + " " + Trail.unpackY(c) + " " + Trail.unpackZ(c); }

	@Test
	void anOncomingWalkerOnTheNextCellsIsPassedBySteppingAsideToTheRight() {
		FakeGrid g = new FakeGrid(-10, -10, 60, 30, Y).fill(-10, 0, 49, 2, Ground.ROAD);
		Decision d = decide(g, east(0, 30, 1), 10, 5, List.of(west(7, 12, 1)));
		assertEquals(Action.ASIDE, d.action());
		assertEquals(7, d.other());
		assertEquals(2, Trail.unpackZ(d.spot()), "walking east, the right is south: " + cell(d.spot()));
		assertTrue(Trail.unpackX(d.spot()) >= 10 && Trail.unpackX(d.spot()) <= 11, cell(d.spot()));
	}

	@Test
	void walkersInTheOtherLaneOrGoingTheSameWayOrFarAheadAreLeftAlone() {
		FakeGrid g = new FakeGrid(-10, -10, 60, 30, Y).fill(-10, 0, 49, 2, Ground.ROAD);
		List<RoutePlanner.Step> r = east(0, 30, 2);
		assertEquals(Action.GO, decide(g, r, 10, 5, List.of(west(7, 12, 1))).action(), "the other lane");
		assertEquals(Action.GO, decide(g, r, 10, 5, List.of(new Other(7, 12.5, Y, 2.5, 1, 0))).action(), "the same way");
		assertEquals(Action.GO, decide(g, r, 10, 5, List.of(west(7, 16, 2))).action(), "farther than LOOK ahead");
		assertEquals(Action.GO, decide(g, r, 10, 5, List.of(new Other(7, 12.5, Y, 2.5, 0, 0))).action(), "not walking: the jam rules");
		assertEquals(Action.GO, decide(g, r, 10, 5, List.of(new Other(7, 12.5, Y + 4, 2.5, -1, 0))).action(), "on another floor");
	}

	@Test
	void theRightSideTakenStepsLeft() {
		FakeGrid g = new FakeGrid(-10, -10, 60, 30, Y).fill(-10, 0, 49, 2, Ground.ROAD);
		List<Other> others = List.of(west(7, 12, 1), new Other(8, 10.5, Y, 2.5, 0, 0), new Other(9, 11.5, Y, 2.5, 0, 0));
		Decision d = decide(g, east(0, 30, 1), 10, 5, others);
		assertEquals(Action.ASIDE, d.action());
		assertEquals(0, Trail.unpackZ(d.spot()), "the left: " + cell(d.spot()));
	}

	@Test
	void besideAOneWidePathInTheGrassThereIsRoom() {
		FakeGrid g = new FakeGrid(-10, -10, 60, 30, Y).fill(-10, 0, 49, 0, Ground.ROAD);
		List<RoutePlanner.Step> r = east(0, 30, 0);
		assertFalse(Passing.narrow(g.map(), r, 10, c -> false), "grass beside it");
		Decision d = decide(g, r, 10, 5, List.of(west(7, 12, 0)));
		assertEquals(Action.ASIDE, d.action());
		assertEquals(1, Trail.unpackZ(d.spot()), "onto the grass on the right: " + cell(d.spot()));
	}

	/** A road along z 0, a lake over x 15..30 with a bridge one wide along z 0. */
	private static FakeGrid lake() {
		return new FakeGrid(-10, -10, 60, 30, Y).fill(-10, 0, 49, 0, Ground.ROAD).fill(15, -10, 30, 19, Ground.WATER).fill(15, 0, 30, 0, Ground.BRIDGE);
	}

	@Test
	void aBridgeOneWideIsNarrow() {
		FakeGrid g = lake();
		List<RoutePlanner.Step> r = east(0, 45, 0);
		assertTrue(Passing.narrow(g.map(), r, 20, c -> false), "water on both sides");
		assertFalse(Passing.narrow(g.map(), r, 10, c -> false), "the road before it");
	}

	@Test
	void oneAlreadyOnTheBridgeGoesOnAndTheOtherWaitsBeforeIt() {
		FakeGrid g = lake();
		List<RoutePlanner.Step> r = east(0, 45, 0);
		// this walker is at x 13, two cells before the bridge; the other is half way over, coming west. Its id is higher, but it is on it.
		Decision d = decide(g, r, 13, 1, List.of(west(9, 22, 0)));
		assertEquals(Action.WAIT, d.action());
		assertTrue(d.hasSpot(), "beside the last cell before the bridge");
		assertEquals(14, Trail.unpackX(d.spot()), cell(d.spot()));
		assertTrue(Math.abs(Trail.unpackZ(d.spot())) == 1, cell(d.spot()));
		// and the one on the bridge goes on
		List<RoutePlanner.Step> back = new ArrayList<>(east(0, 45, 0));
		java.util.Collections.reverse(back);
		int at = back.indexOf(new RoutePlanner.Step(22, Y, 0));
		assertEquals(Action.GO, Passing.decide(g.map(), back, at, 9, 22.5, Y, 0.5, List.of(new Other(1, 13.5, Y, 0.5, 1, 0)), c -> false).action());
	}

	@Test
	void aWalkerJustOnTheBridgeWhoseProgressRunsAheadIsOnIt() {
		FakeGrid g = lake();
		List<RoutePlanner.Step> r = east(0, 45, 0);
		// the walker stands on the bridge's first cell (x 15) but its progress has run on to x 16; the other comes from the far end
		Decision d = Passing.decide(g.map(), r, 16, 9, 15.4, Y, 0.5, List.of(west(1, 31, 0)), c -> false);
		assertEquals(Action.GO, d.action(), "already on the bridge: it goes on, though the other has the lower id");
	}

	@Test
	void theWaiterWaitsUntilTheOtherHasWalkedPastIt() {
		FakeGrid g = lake();
		List<RoutePlanner.Step> r = east(0, 45, 0);
		// this walker (id 1) waits beside x 13 and 14; the other (id 9) has just come off the bridge at x 14, still ahead of it
		Decision d = Passing.decide(g.map(), r, 13, 1, 13.6, Y, 1.5, List.of(west(9, 14, 0)), c -> false);
		assertEquals(Action.WAIT, d.action(), "the other is off the bridge but not past yet");
		// once the other is behind it, the way is clear
		assertEquals(Action.GO, Passing.decide(g.map(), r, 13, 1, 13.6, Y, 1.5, List.of(west(9, 12, 0)), c -> false).action());
	}

	@Test
	void twoAtEitherEndTheLowerIdGoesFirst() {
		FakeGrid g = lake();
		List<RoutePlanner.Step> r = east(0, 45, 0);
		List<RoutePlanner.Step> back = new ArrayList<>(r);
		java.util.Collections.reverse(back);
		int at = back.indexOf(new RoutePlanner.Step(32, Y, 0));
		// one at x 13 heading east, one at x 32 heading west: neither on the bridge yet
		Decision low = decide(g, r, 13, 1, List.of(west(2, 32, 0)));
		Decision high = Passing.decide(g.map(), back, at, 2, 32.5, Y, 0.5, List.of(new Other(1, 13.5, Y, 0.5, 1, 0)), c -> false);
		assertEquals(Action.GO, low.action(), "id 1 goes first");
		assertEquals(Action.WAIT, high.action(), "id 2 waits");
		assertEquals(31, Trail.unpackX(high.spot()), "beside the last cell before the bridge: " + cell(high.spot()));
	}

	@Test
	void aDoorwayIsNarrow() {
		FakeBlocks b = new FakeBlocks(0, 60, 0, 20, 10, 20).ground(63);
		b.walls(5, 5, 12, 12, 64, 66, FakeBlocks.PLANKS);
		b.set(8, 64, 5, FakeBlocks.DOOR).set(8, 65, 5, FakeBlocks.DOOR);
		WalkMap map = b.map();
		List<RoutePlanner.Step> r = new ArrayList<>();
		for (int z = 1; z <= 9; z++) r.add(new RoutePlanner.Step(8, Y, z));
		int door = 4;
		assertEquals(Ground.DOOR, map.kind(8, Y, 5));
		assertTrue(Passing.narrow(map, r, door, c -> false));
	}

	/** The room of {@link #aDoorwayIsNarrow}: walls x 5..12, z 5..12, its door at (8, 5); the route runs along x 8 from z 1 (outside) to 9. */
	private static WalkMap doorRoom() {
		FakeBlocks b = new FakeBlocks(0, 60, 0, 20, 10, 20).ground(63);
		b.walls(5, 5, 12, 12, 64, 66, FakeBlocks.PLANKS);
		b.set(8, 64, 5, FakeBlocks.DOOR).set(8, 65, 5, FakeBlocks.DOOR);
		return b.map();
	}

	private static List<RoutePlanner.Step> alongX8(int z0, int z1) {
		List<RoutePlanner.Step> r = new ArrayList<>();
		int dz = z1 >= z0 ? 1 : -1;
		for (int z = z0; z != z1 + dz; z += dz) r.add(new RoutePlanner.Step(8, Y, z));
		return r;
	}

	/**
	 * #59/#67: two walkers on either side of a doorway, each on the cell just before it, one going in and one coming out. Each stands within
	 * {@link Passing#LOOK} of the other's last cell before the door, so each took the other for one that had already come through it and
	 * waited for it to walk by: both waited until the wait ran out (240 ticks), again and again. The other side of a doorway is not "through":
	 * the lower id goes first and only the other waits.
	 */
	@Test
	void twoOnEitherSideOfADoorwayTheLowerIdGoesFirst() {
		WalkMap map = doorRoom();
		List<RoutePlanner.Step> in = alongX8(1, 9), out = alongX8(9, 1);
		// id 1 outside at z 4 going in (south), id 2 inside at z 6 coming out (north)
		Decision low = Passing.decide(map, in, 3, 1, 8.5, Y, 4.5, List.of(new Other(2, 8.5, Y, 6.5, 0, -1)), c -> false);
		Decision high = Passing.decide(map, out, 3, 2, 8.5, Y, 6.5, List.of(new Other(1, 8.5, Y, 4.5, 0, 1)), c -> false);
		assertEquals(Action.GO, low.action(), "id 1 goes first: the one inside has not come through the door");
		assertEquals(Action.WAIT, high.action(), "id 2 waits");
	}

	/**
	 * #59/#67: a waiter whose progress has already reached the doorway (it stands on the last cell before it, within reach of the door cell)
	 * waited where it stood, in the very cell the other has to step into when it comes through. It waits beside the way instead.
	 */
	@Test
	void aWaiterAtTheDoorWaitsBesideTheWayNotInIt() {
		WalkMap map = doorRoom();
		List<RoutePlanner.Step> out = alongX8(9, 1);
		int door = out.indexOf(new RoutePlanner.Step(8, Y, 5));
		Decision d = Passing.decide(map, out, door, 2, 8.5, Y, 6.4, List.of(new Other(1, 8.5, Y, 4.5, 0, 1)), c -> false);
		assertEquals(Action.WAIT, d.action());
		assertTrue(d.hasSpot(), "a spot beside the way");
		assertEquals(6, Trail.unpackZ(d.spot()), "beside the cell before the door: " + cell(d.spot()));
		assertTrue(Math.abs(Trail.unpackX(d.spot()) - 8) == 1, cell(d.spot()));
	}

	@Test
	void passedOnceBehind() {
		assertFalse(Passing.passed(10.5, 1.5, 1, 0, west(7, 12, 1)), "still ahead");
		assertTrue(Passing.passed(10.5, 1.5, 1, 0, west(7, 9, 1)), "behind");
		assertTrue(Passing.passed(10.5, 1.5, 1, 0, west(7, 20, 1)), "far off");
	}
}
