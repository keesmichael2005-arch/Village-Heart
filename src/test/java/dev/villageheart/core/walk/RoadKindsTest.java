package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Ported from PathRibbonTest (1.0.9 road ribbon). The walk map replaces the ribbon: any built block you can stand on is a road, in any
 * length, width or mix (Kees, village-walking plan), so the old "eight long" and "four-wide plaza" cases are roads now.
 */
class RoadKindsTest {
	private static final int GRASS = 1, COBBLE = 2, STAIRS = 3, PATH = 4;

	@Test
	void cobbleTenByOneThroughGrassIsARoad() {
		WalkMap m = grass();
		for (int x = 2; x <= 11; x++) built(m, x, 2, COBBLE);
		for (int x = 2; x <= 11; x++) assertEquals(Ground.ROAD, m.kind(x, 2), "cell " + x);
		assertEquals(Ground.GROUND, m.kind(1, 2));
		assertEquals(Ground.GROUND, m.kind(12, 2));
		assertEquals(Ground.GROUND, m.kind(6, 1));
	}

	@Test
	void eightLongIsARoadNow() {
		WalkMap m = grass();
		for (int x = 2; x <= 9; x++) built(m, x, 2, COBBLE);
		for (int x = 2; x <= 9; x++) assertEquals(Ground.ROAD, m.kind(x, 2));
	}

	@Test
	void fourWidePlazaIsARoadNow() {
		WalkMap m = grass();
		for (int x = 2; x <= 13; x++) for (int z = 2; z <= 5; z++) built(m, x, z, COBBLE);
		assertEquals(Ground.ROAD, m.kind(7, 3));
	}

	@Test
	void grassIsNotARoad() {
		WalkMap m = grass();
		for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) assertEquals(Ground.GROUND, m.kind(x, z));
	}

	@Test
	void threeWideTenLongIsARoad() {
		WalkMap m = grass();
		for (int x = 1; x <= 10; x++) for (int z = 1; z <= 3; z++) built(m, x, z, COBBLE);
		int roads = 0;
		for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (m.kind(x, z).isRoad()) roads++;
		assertEquals(30, roads);
	}

	@Test
	void pathAndStairsCountEvenWhenShort() {
		WalkMap m = grass();
		built(m, 3, 3, PATH);
		built(m, 4, 3, STAIRS);
		assertEquals(Ground.ROAD, m.kind(3, 3));
		assertEquals(Ground.ROAD, m.kind(4, 3));
		assertEquals(Ground.GROUND, m.kind(5, 3));
	}

	@Test
	void twoBuildingsShareATenBlockRoad() {
		WalkMap m = grass();
		for (int x = 2; x <= 11; x++) built(m, x, 3, COBBLE);
		assertTrue(RoadLinks.anyLinked(m, List.of(new int[] {2, 3}, new int[] {11, 3}), 2, 10_000));
		assertFalse(RoadLinks.anyLinked(m, List.of(new int[] {2, 3}, new int[] {18, 3}), 2, 10_000));
	}

	/** One chunk piece of grass at walk height 65, plus its neighbours so no column is unknown. */
	private static WalkMap grass() {
		WalkMap m = new WalkMap();
		short[] y = new short[256];
		byte[] top = new byte[256];
		int[] id = new int[256];
		java.util.Arrays.fill(y, (short) 65);
		java.util.Arrays.fill(top, WalkMap.encode(Top.NATURAL_PLAIN, false));
		java.util.Arrays.fill(id, GRASS);
		for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) m.putPiece(cx, cz, y, top, id);
		return m;
	}

	private static void built(WalkMap m, int x, int z, int id) { m.setColumn(x, z, 65, Top.BUILT, false, id); }
}
