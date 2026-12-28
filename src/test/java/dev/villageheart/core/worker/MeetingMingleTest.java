package dev.villageheart.core.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.FakeGrid;
import dev.villageheart.core.walk.Ground;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The bell meeting (#92): a villager within {@link Balance#MEET_RADIUS} of the bell mills about (strolls, walks up to another villager and
 * chats); one farther off is walked back on the route planner. The strolls stay near the bell: open, dry cells within the radius that are
 * connected to the bell's surroundings without leaving it.
 */
class MeetingMingleTest {
	private static final int Y = 64;
	private static final double R = Balance.MEET_RADIUS;

	@Test
	void withinTheRadiusMillsAboutFartherIsWalkedBack() {
		assertTrue(MeetingMingle.near(0, 0, 0), "at the bell");
		assertTrue(MeetingMingle.near(R - 0.1, 0, 0));
		assertTrue(MeetingMingle.near(5, 1, 5), "a block up, 7.1 across");
		assertFalse(MeetingMingle.near(R + 0.1, 0, 0), "just past the radius");
		assertFalse(MeetingMingle.near(6, 0, 6), "8.5 across");
		assertFalse(MeetingMingle.near(1, -6, 1), "under the bell, in a cellar");
		assertEquals(!MeetingMingle.near(7, 0, 4), MeetingMingle.tooFar(7, 0, 4));
	}

	@Test
	void strollCellsAreOpenDryCellsWithinTheRadius() {
		// a pond east of the bell and grass round it
		FakeGrid g = new FakeGrid(-20, -20, 40, 40, Y).fill(3, -2, 5, 2, Ground.WATER).height(3, -2, 5, 2, Y - 1);
		List<Long> cells = MeetingMingle.strollCells(g.map(), 0, Y, 0);
		assertTrue(cells.size() > 100, "plenty of room round the bell: " + cells.size());
		for (long c : cells) {
			int x = Trail.unpackX(c), y = Trail.unpackY(c), z = Trail.unpackZ(c);
			assertTrue(Math.hypot(x, z) <= R, "within the radius: " + x + " " + z);
			assertTrue(MeetingMingle.near(x, y - Y, z), "near the bell: " + x + " " + z);
			assertNotEquals(Ground.WATER, g.kind(x, z), "never in the pond: " + x + " " + z);
			assertTrue(Math.hypot(x, z) >= MeetingMingle.BESIDE_BELL, "not on the bell itself: " + x + " " + z);
		}
	}

	@Test
	void aRoomWithNoWayInWithinTheRadiusIsNotStrolledInto() {
		// a closed hut 3 x 3 inside walls, 4..8 west of the bell: its inside is within the radius but walled off
		FakeGrid g = new FakeGrid(-20, -20, 40, 40, Y).fill(-8, -2, -4, 2, Ground.CLOSED).fill(-7, -1, -5, 1, Ground.GROUND);
		List<Long> cells = MeetingMingle.strollCells(g.map(), 0, Y, 0);
		assertFalse(cells.isEmpty());
		for (long c : cells) {
			int x = Trail.unpackX(c), z = Trail.unpackZ(c);
			assertFalse(x >= -7 && x <= -5 && z >= -1 && z <= 1, "inside the walled hut: " + x + " " + z);
		}
	}

	@Test
	void noMapNoStrollCells() {
		assertTrue(MeetingMingle.strollCells(new WalkMap(), 0, Y, 0).isEmpty());
	}

	@Test
	void aStrollThatNeverGotGoingIsTriedAgainSoon() {
		assertEquals(1000 + 280, MeetingMingle.nextStrollAt(1000, 280, 1090, 6.2, 0.4), "walked to its cell: the whole wait, from its start");
		assertEquals(1000 + 280, MeetingMingle.nextStrollAt(1000, 280, 1040, 2.0, 5.0), "cut short on the way: the whole wait");
		assertEquals(1000 + 280, MeetingMingle.nextStrollAt(1000, 280, 1003, 0.2, 1.0), "already beside its cell (a friend's side): the whole wait");
		assertEquals(1002 + MeetingMingle.STROLL_RETRY_TICKS, MeetingMingle.nextStrollAt(1000, 280, 1002, 0.2, 6.5), "no path, or stopped at once");
		assertEquals(1001 + MeetingMingle.STROLL_RETRY_TICKS, MeetingMingle.nextStrollAt(1000, 280, 1001, 0, Double.MAX_VALUE), "nowhere to go");
	}

	@Test
	void aStrollGoesSomewhereElseNearTheBell() {
		FakeGrid g = new FakeGrid(-20, -20, 40, 40, Y);
		List<Long> cells = MeetingMingle.strollCells(g.map(), 0, Y, 0);
		Set<Long> picked = new HashSet<>();
		for (int i = 0; i < 20; i++) {
			double roll = i / 20.0;
			long c = MeetingMingle.pickStroll(cells, 2.5, 0.5, roll);
			assertNotEquals(WalkMap.NONE, c);
			assertEquals(c, MeetingMingle.pickStroll(cells, 2.5, 0.5, roll), "the same roll, the same cell");
			double d = Math.hypot(Trail.unpackX(c) + 0.5 - 2.5, Trail.unpackZ(c) + 0.5 - 0.5);
			assertTrue(d >= MeetingMingle.STROLL_MIN, "a stroll moves at least " + MeetingMingle.STROLL_MIN + " blocks: " + d);
			picked.add(c);
		}
		assertTrue(picked.size() >= 10, "strolls spread round the bell: " + picked.size());
		assertEquals(WalkMap.NONE, MeetingMingle.pickStroll(List.of(WalkMap.cell(2, Y, 0)), 2.5, 0.5, 0.3), "nowhere else to go");
		assertEquals(WalkMap.NONE, MeetingMingle.pickStroll(List.of(), 2.5, 0.5, 0.3));
	}
}
