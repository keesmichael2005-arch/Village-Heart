package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Step 1 of the 3D walking plan (#79): the cells of the walk map and the moves between them, from the blocks alone. A door under a roof is
 * a way in; a deck over a drop and the ground under it are both cells, linked only by a real way up; a basement is walked; a ladder is
 * climbed to a loft; a fence is too tall to step over; a drop of two is not walked; water is swum at its top; an open window is no door.
 */
class WalkCellsTest {
	/** The ground's top block: villagers stand at {@code G + 1}. */
	private static final int G = 64;
	private static final int F = G + 1;

	private static FakeBlocks field() { return new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G); }

	private static List<Long> moves(WalkMap m, int x, int y, int z) {
		List<Long> out = new ArrayList<>();
		m.moves(x, y, z, out::add);
		return out;
	}

	// ---- plain ground

	@Test
	void flatGrassIsGroundWithRoomAbove() {
		WalkMap m = field().map();
		assertEquals(Ground.GROUND, m.kind(5, F, 5));
		assertArrayEquals(new int[] {F}, m.cellsAt(5, 5), "one cell, on the grass");
		assertEquals(4.0, m.clearance(5, F, 5), "room counted up to 4 blocks");
		assertEquals(8, moves(m, 5, F, 5).size(), "a step to each of the 8 columns around");
	}

	@Test
	void slabsCarpetsAndStairsAreStoodOnAtTheirHeight() {
		FakeBlocks w = field().set(5, F, 5, FakeBlocks.SLAB).set(6, F, 5, FakeBlocks.CARPET).set(7, F, 5, FakeBlocks.STAIRS);
		WalkMap m = w.map();
		assertEquals(0.5, m.floor(5, F, 5), "on the slab");
		assertEquals(Ground.ROAD, m.kind(5, F, 5));
		assertEquals(1 / 16.0, m.floor(6, F, 5), "on the carpet");
		assertFalse(m.isCell(7, F, 5), "inside the stair");
		assertTrue(m.isCell(7, F + 1, 5), "on top of the stair");
		assertTrue(m.canMove(4, F, 5, 5, F, 5), "onto the slab");
		assertTrue(m.canMove(5, F, 5, 4, F, 5), "off the slab");
		assertTrue(m.canMove(6, F, 5, 7, F + 1, 5), "up the stair");
		assertTrue(m.canMove(7, F + 1, 5, 6, F, 5), "down the stair");
	}

	// ---- a door under a roof

	/**
	 * A plank house x 10..16, z 10..16, walls 3 high, a flat roof over all of it, a door in the north wall at (13, 10). The doorway is a door
	 * cell walked through straight, the room inside has the floor and 3 blocks of room, and the wall and the roof's underside are no cells.
	 */
	@Test
	void aDoorUnderARoofIsAWayIn() {
		WalkMap m = house().map();
		assertEquals(Ground.DOOR, m.kind(13, F, 10));
		assertEquals(Ground.GROUND, m.kind(13, F, 13), "the grass floor inside");
		assertEquals(3.0, m.clearance(13, F, 13), "up to the roof");
		assertFalse(m.isCell(12, F, 10), "the wall beside the door");
		assertTrue(m.isCell(13, F + 4, 13), "the roof top is a cell (nobody gets up there)");
		assertTrue(m.canMove(13, F, 9, 13, F, 10), "into the doorway");
		assertTrue(m.canMove(13, F, 10, 13, F, 11), "into the room");
		assertTrue(m.canMove(13, F, 11, 13, F, 10), "and back out");
		assertFalse(m.canMove(12, F, 9, 13, F, 10), "never diagonally into a door");
		assertFalse(m.canMove(13, F, 10, 14, F, 11), "never diagonally out of a door");
		assertFalse(m.canMove(12, F, 9, 13, F + 4, 10), "no step up onto the roof");
	}

	@Test
	void anIronDoorIsAWall() {
		WalkMap m = house().set(13, F, 10, FakeBlocks.IRON_DOOR).set(13, F + 1, 10, FakeBlocks.IRON_DOOR).map();
		assertFalse(m.isCell(13, F, 10));
		assertTrue(moves(m, 13, F, 9).stream().noneMatch(c -> Trail.unpackZ(c) == 10 && Trail.unpackX(c) == 13));
	}

	@Test
	void aFenceGateIsAWayThroughAFenceIsNot() {
		FakeBlocks w = field().fill(20, F, 0, 20, F, 47, FakeBlocks.FENCE).set(20, F, 20, FakeBlocks.GATE);
		WalkMap m = w.map();
		assertEquals(Ground.GATE, m.kind(20, F, 20));
		assertTrue(m.canMove(19, F, 20, 20, F, 20));
		assertTrue(m.canMove(20, F, 20, 21, F, 20));
		assertFalse(m.isCell(20, F, 5), "in the fence");
		assertFalse(m.isCell(20, F + 1, 5), "on top of the fence (1.5 high is no floor)");
		assertTrue(moves(m, 19, F, 5).stream().noneMatch(c -> Trail.unpackX(c) == 20), "a fence is too tall to step over");
	}

	// ---- a deck over a drop

	/**
	 * A plank deck at y 68 (x 20..29, z 0..9) on posts over the grass, with stairs up its west side at z 5. The grass under the deck and the
	 * deck are both cells in the same columns; there is no move between the two levels, and the stairs are the way up.
	 */
	@Test
	void aDeckAndTheRoomUnderItAreBothCellsLinkedOnlyByTheStairs() {
		WalkMap m = deck().map();
		assertTrue(m.isCell(25, F, 5), "under the deck");
		assertTrue(m.isCell(25, G + 5, 5), "on the deck");
		assertEquals(Ground.BRIDGE, m.kind(25, G + 5, 5), "a deck over a drop of two or more counts as a bridge (road)");
		assertEquals(3.0, m.clearance(25, F, 5), "room under the deck");
		assertArrayEquals(new int[] {F, G + 5}, m.cellsAt(25, 5));
		for (long c : moves(m, 25, F, 5)) assertEquals(F, Trail.unpackY(c), "under the deck only to under the deck: " + c);
		for (long c : moves(m, 25, G + 5, 5)) assertEquals(G + 5, Trail.unpackY(c), "on the deck only to the deck: " + c);
		assertFalse(m.canMove(19, F, 3, 20, G + 5, 3), "no jump of four");
		assertFalse(m.canMove(20, G + 5, 3, 19, F, 3), "no drop of four off the deck edge");
		// the stairs
		assertTrue(m.canMove(15, F, 5, 16, F + 1, 5));
		assertTrue(m.canMove(16, F + 1, 5, 17, F + 2, 5));
		assertTrue(m.canMove(18, F + 3, 5, 19, F + 4, 5) || m.canMove(18, F + 3, 5, 19, G + 5, 5));
		assertTrue(m.canMove(19, G + 5, 5, 20, G + 5, 5), "onto the deck");
	}

	// ---- a basement

	/**
	 * A basement room x 30..36, z 30..36 dug from y 59 to 61 under the grass, plank floor at y 58, and a stair of single steps going down
	 * along z 33 from x 26 (the grass) to x 30. The basement is walked, with 3 blocks of room, and is reached step by step.
	 */
	@Test
	void aBasementIsWalkedAndReachedByItsStairs() {
		FakeBlocks w = field();
		w.fill(30, 58, 30, 36, 58, 36, FakeBlocks.PLANKS).fill(30, 59, 30, 36, 61, 36, BlockInfo.AIR);
		// a stairwell: each column one block deeper, open above
		for (int i = 0; i < 5; i++) w.fill(26 + i, G - i, 33, 26 + i, G, 33, BlockInfo.AIR).fill(26 + i, G - i - 1, 33, 26 + i, G - i - 1, 33, FakeBlocks.STAIRS);
		WalkMap m = w.map();
		assertEquals(Ground.ROAD, m.kind(33, 59, 33), "the basement floor");
		assertEquals(3.0, m.clearance(33, 59, 33));
		assertTrue(m.isCell(33, F, 33), "the grass above it");
		for (int i = 0; i < 5; i++) assertTrue(m.isCell(26 + i, G - i, 33), "step " + i);
		assertTrue(m.canMove(25, F, 33, 26, G, 33), "down the first step");
		for (int i = 0; i < 4; i++) assertTrue(m.canMove(26 + i, G - i, 33, 27 + i, G - i - 1, 33), "down step " + i);
		assertTrue(m.canMove(30, 60, 33, 31, 59, 33), "into the basement");
	}

	// ---- a ladder up to a loft

	@Test
	void aLadderIsClimbedUpToTheLoft() {
		WalkMap m = loft().map();
		// the ladder at (12, 65..68, 12) against the wall at z 11, through a hole in the loft floor at y 68
		assertTrue(m.isCell(12, F, 12), "the foot of the ladder");
		for (int y = F + 1; y <= G + 4; y++) assertEquals(Ground.LADDER, m.kind(12, y, 12), "on the ladder at " + y);
		assertFalse(m.isCell(12, G + 5, 12), "nothing to stand on above the hole");
		assertTrue(m.isCell(13, G + 5, 12), "the loft floor");
		for (int y = F; y < G + 4; y++) {
			assertTrue(m.canMove(12, y, 12, 12, y + 1, 12), "climb up from " + y);
			assertTrue(m.canMove(12, y + 1, 12, 12, y, 12), "climb down to " + y);
		}
		assertTrue(m.canMove(12, G + 4, 12, 13, G + 5, 12), "off the top of the ladder onto the loft");
		assertTrue(m.canMove(13, G + 5, 12, 12, G + 4, 12), "from the loft onto the ladder");
		assertTrue(m.canMove(12, F + 1, 12, 13, F, 12), "off the ladder sideways onto the floor below");
	}

	@Test
	void noSidewaysMoveBetweenTwoLadderCells() {
		FakeBlocks w = field().fill(10, F, 11, 11, F + 4, 11, FakeBlocks.STONE).fill(10, F, 12, 11, F + 3, 12, FakeBlocks.LADDER);
		WalkMap m = w.map();
		assertEquals(Ground.LADDER, m.kind(10, F + 2, 12));
		assertEquals(Ground.LADDER, m.kind(11, F + 2, 12));
		assertFalse(m.canMove(10, F + 2, 12, 11, F + 2, 12));
	}

	// ---- drops

	@Test
	void aStepOfOneIsWalkedAndADropOfTwoIsNot() {
		FakeBlocks w = field();
		w.fill(20, G - 1, 0, 47, G, 23, BlockInfo.AIR).fill(20, G - 2, 0, 47, G - 2, 23, FakeBlocks.GRASS); // two down for x >= 20, z < 24
		w.fill(20, G, 24, 47, G, 47, BlockInfo.AIR).fill(20, G - 1, 24, 47, G - 1, 47, FakeBlocks.GRASS); // one down for z >= 24
		WalkMap m = w.map();
		assertTrue(m.isCell(20, G - 1, 5));
		assertFalse(m.canMove(19, F, 5, 20, G - 1, 5), "a drop of two is not walked");
		assertFalse(m.canMove(20, G - 1, 5, 19, F, 5), "nor jumped up");
		assertTrue(m.canMove(19, F, 30, 20, G, 30), "a drop of one is");
		assertTrue(m.canMove(20, G, 30, 19, F, 30), "a step up of one is");
	}

	// ---- water

	@Test
	void waterIsSwumAtItsTop() {
		FakeBlocks w = field();
		w.fill(20, G - 3, 0, 30, G, 47, FakeBlocks.WATER).fill(20, G - 4, 0, 30, G - 4, 47, FakeBlocks.STONE); // 4 deep
		w.fill(31, G, 0, 35, G, 47, FakeBlocks.WATER); // shallow beside it
		WalkMap m = w.map();
		assertEquals(Ground.WATER, m.kind(25, G, 5), "the top of the water");
		assertFalse(m.isCell(25, G - 1, 5), "under water");
		assertFalse(m.isCell(25, G - 3, 5), "the lake floor is under water");
		assertEquals(Ground.WATER, m.kind(33, G, 5), "shallow water");
		assertTrue(m.canMove(19, F, 5, 20, G, 5), "into the water");
		assertTrue(m.canMove(20, G, 5, 19, F, 5), "out onto the bank");
		assertTrue(m.canMove(25, G, 5, 26, G, 5), "swim");
	}

	@Test
	void aPlankBridgeOverWaterIsABridge() {
		FakeBlocks w = field().fill(20, G - 2, 0, 30, G, 47, FakeBlocks.WATER).fill(19, G, 20, 31, G, 20, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		assertEquals(Ground.BRIDGE, m.kind(25, F, 20));
		assertTrue(m.kind(25, F, 20).isRoad());
		assertEquals(Ground.WATER, m.kind(25, G, 21));
		assertTrue(m.canMove(30, F, 20, 31, F, 20), "straight off the bridge");
		assertFalse(m.canMove(30, F, 20, 31, F, 21), "a dry diagonal never cuts past water");
		assertFalse(m.isCell(25, G - 1, 20), "no room to swim under the bridge");
	}

	// ---- windows

	/** A one-high open window, and one with a glass pane: neither is a way in (no room for the body, a pane is in the way). */
	@Test
	void anOpenWindowIsNotADoor() {
		FakeBlocks w = house();
		w.set(11, F + 1, 10, BlockInfo.AIR); // open window
		w.set(15, F + 1, 10, FakeBlocks.PANE);
		WalkMap m = w.map();
		assertFalse(m.isCell(11, F + 1, 10), "the open window is no cell");
		assertFalse(m.isCell(11, F, 10), "the wall under it");
		assertFalse(m.isCell(15, F + 1, 10), "the pane");
		for (int x = 10; x <= 16; x++) {
			if (x == 13) continue;
			final int fx = x;
			assertTrue(moves(m, x, F, 9).stream().noneMatch(c -> Trail.unpackZ(c) == 10 && Trail.unpackX(c) == fx), "no way in at x " + x);
		}
		assertNotEquals(m.region(13, F, 13), -1);
	}

	@Test
	void leavesAndFireAreInTheWay() {
		FakeBlocks w = field().fill(5, F, 5, 7, F + 1, 7, FakeBlocks.LEAVES).set(10, F, 10, FakeBlocks.FIRE).fill(12, F + 1, 12, 12, F + 1, 12, FakeBlocks.LEAVES);
		WalkMap m = w.map();
		assertFalse(m.isCell(6, F, 6), "in a hedge");
		assertFalse(m.isCell(6, F + 2, 6), "on top of leaves");
		assertFalse(m.isCell(10, F, 10), "in a fire");
		assertFalse(m.isCell(12, F, 12), "a low canopy at the head");
	}

	// ---- regions and updates

	@Test
	void aClosedRoomIsItsOwnRegionAndARoadIsOneToo() {
		FakeBlocks w = house();
		w.set(13, F, 10, FakeBlocks.PLANKS).set(13, F + 1, 10, FakeBlocks.PLANKS); // the door walled up
		WalkMap m = w.map();
		assertNotEquals(m.region(13, F, 13), m.region(5, F, 5), "the shut room");
		FakeBlocks road = field().fill(0, G, 5, 15, G, 5, FakeBlocks.COBBLE);
		WalkMap r = road.map();
		assertEquals(r.region(2, F, 5), r.region(12, F, 5), "the road");
		assertNotEquals(r.region(2, F, 5), r.region(2, F, 8), "the road is priced apart from the grass");
		assertNotEquals(r.region(2, F, 4), r.region(2, F, 8), "a road right across the chunk splits the grass in two");
		assertEquals(r.region(2, F, 8), r.region(14, F, 14), "each side is one region");
	}

	@Test
	void aChangedColumnIsReadAgain() {
		FakeBlocks w = field();
		WalkMap m = w.map();
		assertTrue(m.isCell(5, F, 5));
		w.set(5, F, 5, FakeBlocks.COBBLE);
		w.set(5, F + 1, 5, FakeBlocks.COBBLE);
		assertTrue(m.updateColumn(w, 5, 5));
		assertFalse(m.isCell(5, F, 5));
		assertEquals(Ground.ROAD, m.kind(5, F + 2, 5), "on top of the new pillar");
		assertFalse(m.updateColumn(w, 5, 5), "nothing changed the second time");
		assertTrue(m.isCell(6, F, 5), "the next column is still there");
	}

	@Test
	void aDroppedPieceIsUnknown() {
		WalkMap m = field().map();
		m.drop(0, 0);
		assertFalse(m.known(5, 5));
		assertEquals(Ground.CLOSED, m.kind(5, F, 5));
		assertTrue(m.known(20, 5));
	}

	// ---- road kinds (ported from GroundClassTest and RoadKindsTest)

	@Test
	void aGravelStripThroughGrassIsARoadAndAGravelBeachIsGround() {
		FakeBlocks w = field().fill(0, G, 5, 47, G, 5, FakeBlocks.GRAVEL);
		WalkMap m = w.map();
		for (int x = 0; x < 48; x++) assertEquals(Ground.ROAD, m.kind(x, F, 5), "strip at x " + x);
		assertEquals(Ground.GROUND, m.kind(3, F, 4), "the grass beside it");
		FakeBlocks beach = field().fill(0, G, 0, 47, G, 30, FakeBlocks.GRAVEL);
		WalkMap b = beach.map();
		assertEquals(Ground.GROUND, b.kind(20, F, 10), "a gravel beach");
	}

	@Test
	void differsCountsTheMostCommonBlockAndATieIsCommon() {
		int grass = 1, gravel = 2;
		assertTrue(GroundClass.differs(gravel, new int[] {grass, grass, grass, gravel}, 4));
		assertFalse(GroundClass.differs(gravel, new int[] {gravel, gravel, gravel, grass}, 4));
		assertFalse(GroundClass.differs(gravel, new int[] {gravel, gravel, grass, grass}, 4), "a tie counts as common");
		assertFalse(GroundClass.differs(gravel, new int[] {gravel}, 1), "alone");
	}

	@Test
	void aBridgeAndARoadAreBothRoadAndADoorIsStraightOnly() {
		assertTrue(Ground.ROAD.isRoad());
		assertTrue(Ground.BRIDGE.isRoad());
		assertFalse(Ground.GROUND.isRoad());
		assertFalse(Ground.WATER.isRoad());
		assertFalse(Ground.CLOSED.passable());
		assertTrue(Ground.WATER.passable());
		assertTrue(Ground.DOOR.straightOnly() && Ground.GATE.straightOnly() && Ground.LADDER.straightOnly());
		assertEquals(WalkCosts.hired().price(Ground.ROAD), WalkCosts.hired().price(Ground.DOOR), "a doorway is priced like road");
	}

	@Test
	void anyBuiltBlockIsARoadAndGrassIsNot() {
		FakeBlocks w = field().set(3, G, 3, FakeBlocks.COBBLE).set(4, G, 3, FakeBlocks.STAIRS).set(5, G, 3, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		assertEquals(Ground.ROAD, m.kind(3, F, 3));
		assertEquals(Ground.ROAD, m.kind(4, F, 3));
		assertEquals(Ground.ROAD, m.kind(5, F, 3));
		assertEquals(Ground.GROUND, m.kind(6, F, 3));
	}

	@Test
	void twoBuildingsShareATenBlockRoad() {
		FakeBlocks w = field().fill(2, G, 3, 11, G, 3, FakeBlocks.COBBLE);
		WalkMap m = w.map();
		assertTrue(RoadLinks.anyLinked(m, List.of(new int[] {2, F, 3}, new int[] {11, F, 3}), 2, 10_000));
		assertFalse(RoadLinks.anyLinked(m, List.of(new int[] {2, F, 3}, new int[] {18, F, 3}), 2, 10_000));
	}

	// ---- scenes

	/** The plank house: x 10..16, z 10..16, walls y 65..67, roof y 68, a door at (13, 65..66, 10). */
	static FakeBlocks house() {
		FakeBlocks w = field();
		w.walls(10, 10, 16, 16, F, F + 2, FakeBlocks.PLANKS);
		w.fill(10, F + 3, 10, 16, F + 3, 16, FakeBlocks.PLANKS);
		w.set(13, F, 10, FakeBlocks.DOOR).set(13, F + 1, 10, FakeBlocks.DOOR);
		return w;
	}

	/** A deck at y 68 over x 20..29, z 0..9, on posts at its corners, stairs up its west side along z 5 (x 16..19). */
	static FakeBlocks deck() {
		FakeBlocks w = field();
		w.fill(20, G + 4, 0, 29, G + 4, 9, FakeBlocks.PLANKS);
		for (int x : new int[] {20, 29}) for (int z : new int[] {0, 9}) w.fill(x, F, z, x, G + 3, z, FakeBlocks.PLANKS);
		for (int i = 0; i < 4; i++) w.fill(16 + i, F, 5, 16 + i, F + i, 5, FakeBlocks.STAIRS);
		return w;
	}

	/**
	 * A loft: a plank floor at y 68 over x 10..15, z 10..15 with a hole at (12, 12), a roof at y 71, a stone wall along z 11 from y 65 to 70
	 * under and over x 12, and a ladder at (12, 65..68, 12) on it.
	 */
	static FakeBlocks loft() {
		FakeBlocks w = field();
		w.fill(10, G + 4, 10, 15, G + 4, 15, FakeBlocks.PLANKS);
		w.fill(10, G + 7, 10, 15, G + 7, 15, FakeBlocks.PLANKS);
		w.fill(12, F, 11, 12, G + 6, 11, FakeBlocks.STONE);
		w.set(12, G + 4, 12, BlockInfo.AIR);
		w.fill(12, F, 12, 12, G + 4, 12, FakeBlocks.LADDER);
		return w;
	}
}
