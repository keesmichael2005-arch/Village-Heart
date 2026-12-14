package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Each villager at the bell meeting gets its own spot round the bell (#79 phase 3), so twelve villagers do not fight for one cell. */
class MeetingSpotsTest {
	private static final int Y = 64;

	@Test
	void twelveVillagersGetTwelveSpotsNoneSideBySide() {
		FakeGrid g = new FakeGrid(-20, -20, 40, 40, Y);
		Set<Long> seen = new HashSet<>();
		for (int i = 0; i < 12; i++) {
			long c = MeetingSpots.spot(g.map(), 0, Y, 0, i);
			assertTrue(c != WalkMap.NONE);
			assertTrue(seen.add(c), "spot " + i + " given twice");
			int x = Trail.unpackX(c), z = Trail.unpackZ(c);
			double d = Math.hypot(x, z);
			assertTrue(d >= MeetingSpots.MIN_RADIUS && d <= MeetingSpots.MAX_RADIUS, "round the bell, not beside it: " + x + " " + z);
		}
		for (long a : seen) for (long b : seen) {
			if (a == b) continue;
			int dx = Math.abs(Trail.unpackX(a) - Trail.unpackX(b)), dz = Math.abs(Trail.unpackZ(a) - Trail.unpackZ(b));
			assertTrue(dx + dz > 1, "two spots side by side");
		}
	}

	@Test
	void theSameIndexIsTheSameSpotAndTheNearestComeFirst() {
		FakeGrid g = new FakeGrid(-20, -20, 40, 40, Y);
		assertEquals(MeetingSpots.spot(g.map(), 0, Y, 0, 3), MeetingSpots.spot(g.map(), 0, Y, 0, 3));
		List<Long> s = MeetingSpots.spots(g.map(), 0, Y, 0);
		long first = s.get(0);
		assertEquals(2.0, Math.hypot(Trail.unpackX(first), Trail.unpackZ(first)), 1e-9);
		assertEquals(s.get(1), MeetingSpots.spot(g.map(), 0, Y, 0, 1 + s.size()), "past the last spot it starts again");
	}

	@Test
	void neverInTheWaterNorOnAnotherFloor() {
		FakeGrid g = new FakeGrid(-20, -20, 40, 40, Y).fill(-10, 1, 10, 10, Ground.WATER).height(-10, -10, 10, -1, Y + 3);
		List<Long> s = MeetingSpots.spots(g.map(), 0, Y, 0);
		assertTrue(!s.isEmpty());
		for (long c : s) {
			assertTrue(Trail.unpackZ(c) == 0, "the water south and the terrace north are left out: " + Trail.unpackX(c) + " " + Trail.unpackZ(c));
		}
		assertEquals(WalkMap.NONE, MeetingSpots.spot(new WalkMap(), 0, Y, 0, 0), "no map: no spot");
	}
}
