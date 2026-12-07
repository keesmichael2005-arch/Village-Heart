package dev.villageheart.core.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Step 1 of the village-walking plan: the kinds of ground. A gravel strip through grass is a road and a gravel beach is ground; any mix of
 * built blocks is a road; a built block over water or a drop is a bridge; leaves are closed, and a roof is never walked onto because the
 * step up to it is more than one block.
 */
class GroundClassTest {
	private static final int Y = 65;
	private static final int GRASS = 1, GRAVEL = 2, COBBLE = 3, PLANKS = 4, SLAB = 5, LEAVES = 6, WATER = 7, SAND = 8;

	// ---- the rule itself

	@Test
	void eachTopHasItsKind() {
		assertEquals(Ground.ROAD, GroundClass.classify(Top.BUILT, false, false));
		assertEquals(Ground.ROAD, GroundClass.classify(Top.BUILT, false, true));
		assertEquals(Ground.BRIDGE, GroundClass.classify(Top.BUILT, true, false));
		assertEquals(Ground.ROAD, GroundClass.classify(Top.NATURAL_ROADLIKE, false, true));
		assertEquals(Ground.GROUND, GroundClass.classify(Top.NATURAL_ROADLIKE, false, false));
		assertEquals(Ground.GROUND, GroundClass.classify(Top.NATURAL_PLAIN, false, true), "grass is never a road");
		assertEquals(Ground.WATER, GroundClass.classify(Top.WATER, false, false));
		assertEquals(Ground.CLOSED, GroundClass.classify(Top.CLOSED, false, false));
	}

	@Test
	void aBridgeAndARoadAreBothRoad() {
		assertTrue(Ground.ROAD.isRoad());
		assertTrue(Ground.BRIDGE.isRoad());
		assertFalse(Ground.GROUND.isRoad());
		assertFalse(Ground.WATER.isRoad());
		assertFalse(Ground.CLOSED.passable());
		assertTrue(Ground.WATER.passable());
	}

	@Test
	void differsCountsTheMostCommonTopAndATieIsCommon() {
		assertTrue(GroundClass.differs(GRAVEL, new int[] {GRASS, GRASS, GRASS, GRAVEL}, 4));
		assertFalse(GroundClass.differs(GRAVEL, new int[] {GRAVEL, GRAVEL, GRAVEL, GRASS}, 4));
		assertFalse(GroundClass.differs(GRAVEL, new int[] {GRAVEL, GRAVEL, GRASS, GRASS}, 4), "a tie counts as common");
		assertFalse(GroundClass.differs(GRAVEL, new int[] {GRAVEL}, 1), "alone");
	}

	// ---- on the map

	@Test
	void aGravelStripThroughGrassIsARoad() {
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = -10; x <= 25; x++) natural(m, x, 5, GRAVEL);
		for (int x = -10; x <= 25; x++) assertEquals(Ground.ROAD, m.kind(x, 5), "strip at x " + x);
		assertEquals(Ground.GROUND, m.kind(3, 4), "the grass beside it");
		assertEquals(Ground.GROUND, m.kind(3, 6), "the grass beside it");
	}

	@Test
	void aThreeWideSandPathThroughGrassIsARoad() {
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = 0; x <= 15; x++) for (int z = 4; z <= 6; z++) natural(m, x, z, SAND);
		for (int x = 0; x <= 15; x++) for (int z = 4; z <= 6; z++) assertEquals(Ground.ROAD, m.kind(x, z), x + "," + z);
	}

	@Test
	void aGravelBeachIsGround() {
		// a gravel beach 20 wide along the water, grass inland: the inside and the straight edges are ground, not road
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = -16; x < 32; x++) {
			for (int z = -16; z <= -5; z++) m.setColumn(x, z, Y - 1, Top.WATER, false, WATER);
			for (int z = -4; z <= 15; z++) natural(m, x, z, GRAVEL);
		}
		for (int x = -10; x < 26; x++) for (int z = -4; z <= 15; z++) assertEquals(Ground.GROUND, m.kind(x, z), "beach at " + x + "," + z);
	}

	@Test
	void aWideGravelPlainIsGroundAndAGrassStripThroughItIsNotARoad() {
		WalkMap m = field(GRAVEL, Top.NATURAL_ROADLIKE);
		for (int x = -16; x < 32; x++) m.setColumn(x, 5, Y, Top.NATURAL_PLAIN, false, GRASS);
		assertEquals(Ground.GROUND, m.kind(3, 3), "gravel everywhere is ground");
		assertEquals(Ground.GROUND, m.kind(3, 5), "grass is never a road, even where it differs");
	}

	@Test
	void aMixOfCobblePlanksAndSlabsIsARoad() {
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		int[] mix = {COBBLE, PLANKS, SLAB};
		for (int x = 0; x <= 15; x++) for (int z = 4; z <= 5; z++) built(m, x, z, mix[(x + z) % 3], false);
		for (int x = 0; x <= 15; x++) for (int z = 4; z <= 5; z++) assertEquals(Ground.ROAD, m.kind(x, z), x + "," + z);
		// a wide built square is still a road in the middle, though cobble is the most common block there
		for (int x = 0; x <= 15; x++) for (int z = 8; z <= 15; z++) built(m, x, z, COBBLE, false);
		assertEquals(Ground.ROAD, m.kind(8, 12), "a plaza");
	}

	@Test
	void aBuiltBlockOverWaterIsABridge() {
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = 0; x <= 15; x++) for (int z = 0; z <= 15; z++) m.setColumn(x, z, Y - 1, Top.WATER, false, WATER);
		for (int x = 0; x <= 15; x++) built(m, x, 7, PLANKS, true);
		for (int x = 0; x <= 15; x++) assertEquals(Ground.BRIDGE, m.kind(x, 7), "plank at " + x);
		assertEquals(Ground.WATER, m.kind(4, 6));
		assertTrue(m.kind(4, 7).isRoad(), "a bridge counts as road");
	}

	@Test
	void leavesAreClosed() {
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = 3; x <= 6; x++) for (int z = 3; z <= 6; z++) m.setColumn(x, z, Y + 4, Top.CLOSED, false, LEAVES);
		assertEquals(Ground.CLOSED, m.kind(4, 4));
		assertFalse(m.kind(4, 4).passable());
	}

	@Test
	void aRoofIsNeverWalkedOnto() {
		// a 7 x 7 house with a plank roof 4 blocks up stands between the two ends: its top is built (a road) but the step up to it is more
		// than one block, so the route goes round it
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = 4; x <= 10; x++) for (int z = 4; z <= 10; z++) built(m, x, z, PLANKS, false, Y + 4);
		assertEquals(Ground.ROAD, m.kind(7, 7), "the roof's own kind");
		RoutePlanner.Plan p = new RoutePlanner().plan(m, 0, Y, 7, 14, Y, 7, WalkCosts.hired(), c -> false);
		assertTrue(p.found(), p.status().toString());
		for (RoutePlanner.Step s : p.steps()) {
			assertEquals(Y, s.y(), "on the ground at " + s);
			assertFalse(s.x() >= 4 && s.x() <= 10 && s.z() >= 4 && s.z() <= 10, "on the roof at " + s);
		}
	}

	@Test
	void aStepOfOneIsWalkedAndADropOfTwoIsNot() {
		assertEquals(1, Balance.PATH_MAX_DROP, "the 1.0.7 drop rule");
		// a terrace one block up is walked straight over; a ledge two blocks down is not stepped off
		WalkMap m = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = 5; x <= 9; x++) for (int z = -16; z < 32; z++) m.setColumn(x, z, Y + 1, Top.NATURAL_PLAIN, false, GRASS);
		RoutePlanner.Plan up = new RoutePlanner().plan(m, 0, Y, 7, 14, Y, 7, WalkCosts.hired(), c -> false);
		assertTrue(up.found());
		assertEquals(15, up.steps().size(), "straight over the terrace");

		// a ledge two blocks high runs across the whole map at x 8, the goal is below it; the one way down a step at a time is at z 20
		WalkMap ledge = field(GRASS, Top.NATURAL_PLAIN);
		for (int x = 8; x < 32; x++) for (int z = -16; z < 32; z++) ledge.setColumn(x, z, Y - 2, Top.NATURAL_PLAIN, false, GRASS);
		for (int z = 20; z <= 21; z++) ledge.setColumn(8, z, Y - 1, Top.NATURAL_PLAIN, false, GRASS);
		RoutePlanner.Plan down = new RoutePlanner().plan(ledge, 0, Y, 7, 14, Y - 2, 7, WalkCosts.hired(), c -> false);
		assertTrue(down.found());
		for (int i = 1; i < down.steps().size(); i++) {
			assertTrue(down.steps().get(i).y() >= down.steps().get(i - 1).y() - 1, "never a drop of two: " + down.steps().get(i - 1) + " -> " + down.steps().get(i));
		}
		assertTrue(down.steps().stream().anyMatch(s -> s.x() == 8 && s.y() == Y - 1), "down by the step at z 20: " + down.steps());
	}

	/** Three by three chunk pieces (x and z from -16 to 31) of one natural top at walk height {@link #Y}. */
	static WalkMap field(int id, Top top) {
		WalkMap m = new WalkMap();
		short[] y = new short[256];
		byte[] tops = new byte[256];
		int[] ids = new int[256];
		Arrays.fill(y, (short) Y);
		Arrays.fill(tops, WalkMap.encode(top, false));
		Arrays.fill(ids, id);
		for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) m.putPiece(cx, cz, y, tops, ids);
		return m;
	}

	private static void natural(WalkMap m, int x, int z, int id) { m.setColumn(x, z, Y, Top.NATURAL_ROADLIKE, false, id); }

	private static void built(WalkMap m, int x, int z, int id, boolean hollow) { built(m, x, z, id, hollow, Y); }

	private static void built(WalkMap m, int x, int z, int id, boolean hollow, int y) { m.setColumn(x, z, y, Top.BUILT, hollow, id); }
}
