package dev.villageheart.core.worker;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.room.Pos;
import java.util.List;
import org.junit.jupiter.api.Test;

class StandChoiceTest {
	@Test
	void picksTheClosestOpenSideAndKeepsTiesInOrder() {
		Pos block = new Pos(0, 64, 0);
		Pos north = new Pos(0, 64, -1);
		Pos east = new Pos(1, 64, 0);
		assertEquals(east, StandChoice.nearest(List.of(north, east), new Pos(2, 64, 0)).orElseThrow());
		assertEquals(north, StandChoice.nearest(List.of(north, east), block).orElseThrow());
		assertTrue(StandChoice.nearest(List.of(), block).isEmpty());
	}

	/** #76: the top chest of a two-high stack is reached from the floor beside the stack; a side at the chest's own height still comes first. */
	@Test
	void aRaisedChestIsReachedFromTheFloorBesideIt() {
		Pos top = new Pos(5, 65, 5);
		List<Pos> sides = StandChoice.chestSides(top, 1);
		assertEquals(List.of(new Pos(5, 65, 4), new Pos(6, 65, 5), new Pos(5, 65, 6), new Pos(4, 65, 5),
				new Pos(5, 64, 4), new Pos(6, 64, 5), new Pos(5, 64, 6), new Pos(4, 64, 5)), sides);
		assertEquals(4, StandChoice.chestSides(top, 0).size(), "no reach below: the four sides at its height");
		Pos floorNorth = new Pos(5, 64, 4), sameEast = new Pos(6, 65, 5);
		assertEquals(sameEast, StandChoice.nearest(List.of(floorNorth, sameEast), top).orElseThrow(), "the chest's own height wins");
		assertEquals(floorNorth, StandChoice.nearest(List.of(floorNorth), top).orElseThrow());
	}

	@Test
	void reachingUpNeedsTheColumnAboveTheHeadOpen() {
		Pos box = new Pos(0, 66, 0);
		assertTrue(StandChoice.reachOver(new Pos(0, 66, -1), box).isEmpty(), "same height");
		assertTrue(StandChoice.reachOver(new Pos(0, 65, -1), box).isEmpty(), "one lower: the head is beside the chest");
		assertEquals(List.of(new Pos(0, 66, -1)), StandChoice.reachOver(new Pos(0, 64, -1), box), "two lower: the cell beside the chest");
	}
}
