package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Step 2 of the village-walking plan: the map in 16 x 16 chunk pieces. A piece is built, one column is updated, a piece is dropped, and a
 * column with no piece (its chunk is not loaded) counts as ordinary ground at an unknown height.
 */
class WalkMapTest {
	private static final int GRASS = 1, GRAVEL = 2, COBBLE = 3;

	@Test
	void anEmptyMapIsGroundEverywhereAtAnUnknownHeight() {
		WalkMap m = new WalkMap();
		assertEquals(0, m.pieceCount());
		assertFalse(m.known(5, 5));
		assertEquals(Ground.GROUND, m.kind(5, 5));
		assertEquals(WalkGrid.UNKNOWN_Y, m.y(5, 5));
		assertEquals(Ground.GROUND, m.kind(-1000, 2000));
	}

	@Test
	void aBuiltPieceHoldsEachColumnsHeightAndKind() {
		WalkMap m = new WalkMap();
		short[] y = new short[256];
		byte[] top = new byte[256];
		int[] id = new int[256];
		for (int i = 0; i < 256; i++) {
			int lx = i & 15, lz = i >> 4;
			y[i] = (short) (60 + lx); // rises one a block to the east
			top[i] = WalkMap.encode(lz == 3 ? Top.BUILT : Top.NATURAL_PLAIN, false);
			id[i] = lz == 3 ? COBBLE : GRASS;
		}
		top[(9 << 4) | 9] = WalkMap.encode(Top.WATER, false);
		top[(12 << 4) | 2] = WalkMap.encode(Top.CLOSED, false);
		m.putPiece(2, -1, y, top, id);
		assertTrue(m.has(2, -1));
		assertEquals(1, m.pieceCount());
		int x0 = 32, z0 = -16;
		assertTrue(m.known(x0 + 4, z0 + 4));
		assertFalse(m.known(x0 + 16, z0 + 4), "the next chunk east");
		assertFalse(m.known(x0 - 1, z0 + 4), "the next chunk west");
		assertEquals(64, m.y(x0 + 4, z0 + 7));
		assertEquals(75, m.y(x0 + 15, z0 + 7));
		assertEquals(Ground.ROAD, m.kind(x0 + 4, z0 + 3));
		assertEquals(Ground.GROUND, m.kind(x0 + 4, z0 + 4));
		assertEquals(Ground.WATER, m.kind(x0 + 9, z0 + 9));
		assertEquals(Ground.CLOSED, m.kind(x0 + 2, z0 + 12));
		assertEquals(1, m.pieceKeys().length);
		assertEquals(2, WalkMap.keyX(m.pieceKeys()[0]));
		assertEquals(-1, WalkMap.keyZ(m.pieceKeys()[0]));
	}

	@Test
	void oneColumnIsUpdated() {
		WalkMap m = grass(0, 0);
		assertEquals(Ground.GROUND, m.kind(5, 5));
		assertTrue(m.setColumn(5, 5, 66, Top.BUILT, false, COBBLE), "a change");
		assertEquals(Ground.ROAD, m.kind(5, 5));
		assertEquals(66, m.y(5, 5));
		assertEquals(Ground.GROUND, m.kind(6, 5), "only that column");
		assertEquals(65, m.y(6, 5));
		assertFalse(m.setColumn(5, 5, 66, Top.BUILT, false, COBBLE), "the same again is no change");
		assertTrue(m.setColumn(5, 5, 66, Top.BUILT, true, COBBLE), "water under it now");
		assertEquals(Ground.BRIDGE, m.kind(5, 5));
		assertTrue(m.setColumn(5, 5, 65, Top.NATURAL_PLAIN, false, GRASS), "the road dug up");
		assertEquals(Ground.GROUND, m.kind(5, 5));
	}

	@Test
	void aColumnWithNoPieceIsNotUpdated() {
		WalkMap m = grass(0, 0);
		assertFalse(m.setColumn(40, 40, 66, Top.BUILT, false, COBBLE));
		assertFalse(m.known(40, 40));
		assertEquals(Ground.GROUND, m.kind(40, 40));
		assertEquals(WalkGrid.UNKNOWN_Y, m.y(40, 40));
		assertEquals(1, m.pieceCount(), "no piece made for it");
	}

	@Test
	void aChangedTopBlockClassifiesTheSquareAroundItAgain() {
		// gravel at (5, 5) in grass is a road; when gravel covers the 9 x 9 around it, gravel is the most common top and it is ground
		WalkMap m = grass(0, 0);
		m.setColumn(5, 5, 65, Top.NATURAL_ROADLIKE, false, GRAVEL);
		assertEquals(Ground.ROAD, m.kind(5, 5));
		for (int x = 1; x <= 9; x++) for (int z = 1; z <= 9; z++) if (x != 5 || z != 5) m.setColumn(x, z, 65, Top.NATURAL_ROADLIKE, false, GRAVEL);
		assertEquals(Ground.GROUND, m.kind(5, 5), "part of a gravel patch now");
	}

	@Test
	void aPieceIsDroppedAndItsColumnsAreUnknownAgain() {
		WalkMap m = new WalkMap();
		for (int cx = 0; cx <= 1; cx++) m.putPiece(cx, 0, flat(65), tops(Top.BUILT), ids(COBBLE));
		assertEquals(2, m.pieceCount());
		assertEquals(Ground.ROAD, m.kind(20, 4));
		m.drop(1, 0);
		assertEquals(1, m.pieceCount());
		assertFalse(m.has(1, 0));
		assertFalse(m.known(20, 4));
		assertEquals(Ground.GROUND, m.kind(20, 4), "an unloaded column counts as ground");
		assertEquals(WalkGrid.UNKNOWN_Y, m.y(20, 4));
		assertEquals(Ground.ROAD, m.kind(4, 4), "the other piece stays");
		m.drop(1, 0); // dropping it again does nothing
		assertEquals(1, m.pieceCount());
		m.clear();
		assertEquals(0, m.pieceCount());
		assertEquals(Ground.GROUND, m.kind(4, 4));
	}

	@Test
	void aPieceBuiltOrDroppedNextDoorClassifiesTheEdgeAgain() {
		// a gravel strip along the east edge of chunk 0: alone it is a road (grass around it); when the chunk east of it loads with gravel
		// everywhere, gravel is the most common top around the edge and it is ground; when that chunk unloads, a road again
		WalkMap m = grass(0, 0);
		for (int z = 0; z < 16; z++) for (int x = 14; x <= 15; x++) m.setColumn(x, z, 65, Top.NATURAL_ROADLIKE, false, GRAVEL);
		assertEquals(Ground.ROAD, m.kind(15, 8));
		m.putPiece(1, 0, flat(65), tops(Top.NATURAL_ROADLIKE), ids(GRAVEL));
		assertEquals(Ground.GROUND, m.kind(15, 8), "next to a gravel field");
		m.drop(1, 0);
		assertEquals(Ground.ROAD, m.kind(15, 8), "a strip in the grass again");
	}

	@Test
	void anUnknownColumnIsWalkedAtAnyHeight() {
		// the route crosses a chunk that is not loaded (no piece) between two that are, though they are at very different heights
		WalkMap m = new WalkMap();
		m.putPiece(0, 0, flat(65), tops(Top.NATURAL_PLAIN), ids(GRASS));
		m.putPiece(2, 0, flat(80), tops(Top.NATURAL_PLAIN), ids(GRASS));
		RoutePlanner.Plan p = new RoutePlanner().plan(m, 2, 65, 8, 44, 80, 8, WalkCosts.hired(), c -> false);
		assertTrue(p.found(), p.status().toString());
		assertEquals(43, p.steps().size(), "straight across");
	}

	private static WalkMap grass(int cx, int cz) {
		WalkMap m = new WalkMap();
		m.putPiece(cx, cz, flat(65), tops(Top.NATURAL_PLAIN), ids(GRASS));
		return m;
	}

	private static short[] flat(int y) {
		short[] a = new short[256];
		Arrays.fill(a, (short) y);
		return a;
	}

	private static byte[] tops(Top t) {
		byte[] a = new byte[256];
		Arrays.fill(a, WalkMap.encode(t, false));
		return a;
	}

	private static int[] ids(int id) {
		int[] a = new int[256];
		Arrays.fill(a, id);
		return a;
	}
}
