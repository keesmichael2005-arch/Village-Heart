package dev.villageheart.core.raid;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.room.Pos;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** #118 (Kees, 2026-12-18): a sheltering villager walks about inside its room, never out of it, and the door stays shut. */
class ShelterStrollTest {
	/** A room 3 x 2 cells, 3 high (y 1..3), floor at y 0; one cell (2, 1, 1) holds a bed (not air). */
	private static Set<Long> room() {
		Set<Long> in = new HashSet<>();
		for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) for (int y = 1; y <= 3; y++) in.add(new Pos(x, y, z).pack());
		in.remove(new Pos(2, 1, 1).pack());
		return in;
	}

	@Test
	void theCellsAreTheFloorCellsWithHeadroom() {
		List<Pos> cells = ShelterStroll.cells(room());
		assertTrue(cells.contains(new Pos(0, 1, 0)) && cells.contains(new Pos(2, 1, 0)));
		assertFalse(cells.contains(new Pos(0, 2, 0)), "in the air above the floor");
		assertFalse(cells.contains(new Pos(2, 1, 1)), "the bed is no air");
		assertTrue(cells.contains(new Pos(2, 2, 1)), "standing on the bed, with headroom");
		assertFalse(cells.contains(new Pos(0, 3, 0)), "under the roof there is no headroom");
		assertEquals(6, cells.size());
	}

	/** It walks about the floor: never onto the bed or a chest (#120 CI: a farmer standing on the bed was out of the room's air cells). */
	@Test
	void notOntoTheFurniture() {
		Set<Long> bed = Set.of(new Pos(2, 1, 1).pack());
		List<Pos> cells = ShelterStroll.cells(room(), bed);
		assertFalse(cells.contains(new Pos(2, 2, 1)), "not on the bed");
		assertTrue(cells.contains(new Pos(2, 1, 0)), "beside it");
		assertEquals(5, cells.size());
	}

	@Test
	void theNextCellIsAnotherOneInsideTheRoom() {
		List<Pos> cells = ShelterStroll.cells(room());
		Pos me = new Pos(0, 1, 0);
		Set<Pos> seen = new HashSet<>();
		for (int roll = 0; roll < 50; roll++) {
			Pos next = ShelterStroll.next(cells, me, roll).orElseThrow();
			assertNotEquals(me, next, "it moves");
			assertTrue(cells.contains(next), "inside the room");
			seen.add(next);
		}
		assertTrue(seen.size() >= 3, "it goes about, not to one cell: " + seen);
		assertTrue(ShelterStroll.next(List.of(me), me, 3).isEmpty(), "a room of one cell: it stays");
		assertTrue(ShelterStroll.next(List.of(), me, 3).isEmpty());
	}

	@Test
	void theDoorIsClosedWhileTheyShelterAndNobodyIsInTheDoorway() {
		assertTrue(ShelterStroll.closeDoor(true, true, false));
		assertFalse(ShelterStroll.closeDoor(true, true, true), "someone is coming in");
		assertFalse(ShelterStroll.closeDoor(true, false, false), "nobody shelters: the door is the player's business");
		assertFalse(ShelterStroll.closeDoor(false, true, false), "already shut");
	}
}
