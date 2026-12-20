package dev.villageheart.core.appeal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.walk.FakeBlocks;
import dev.villageheart.core.walk.WalkMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * #134: the dawn survey of the outdoors over the walk map: road and ground cells and their light, buildings linked by road, flowers and trees
 * near a road. Spread over steps; the claim is a sphere around the Heart.
 */
class OutdoorSurveyTest {
	private static final int G = 64;
	private static final int F = G + 1;

	/** A field with a cobble road along z 10 from x 2 to 20, and a tree trunk at (8, 13) and at (30, 30) (solid to the top of the map: no cell on it). */
	private static WalkMap scene() {
		FakeBlocks w = new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G).fill(2, G, 10, 20, G, 10, FakeBlocks.COBBLE);
		w.fill(8, F, 13, 8, 79, 13, FakeBlocks.PLANKS).fill(30, F, 30, 30, 79, 30, FakeBlocks.PLANKS);
		return w.map();
	}

	private static long key(int x, int y, int z) { return WalkMap.cell(x, y, z); }

	private static final class View implements OutdoorSurvey.View {
		final Map<Long, Integer> light = new HashMap<>();
		final Set<Long> flowers = new HashSet<>();
		final Set<Long> trees = new HashSet<>();

		@Override public int blockLight(int x, int y, int z) { return light.getOrDefault(key(x, y, z), 0); }

		@Override public boolean flower(int x, int y, int z) { return flowers.contains(key(x, y, z)); }

		@Override public boolean treeBase(int x, int y, int z) { return trees.contains(key(x, y, z)); }
	}

	private static View view() {
		View v = new View();
		for (int x = 2; x <= 10; x++) v.light.put(key(x, F, 10), 10); // nine lit road cells
		v.light.put(key(11, F, 10), 7); // a road cell with some light, but not enough
		v.light.put(key(40, F, 40), 3); // a dim ground cell far off
		v.flowers.add(key(5, F, 12)); // two from the road
		v.flowers.add(key(5, F, 20)); // ten from it
		v.trees.add(key(8, F, 13)); // three from it
		v.trees.add(key(30, F, 30)); // far
		return v;
	}

	private static final List<int[]> BUILDINGS = List.of(new int[] {2, F, 10}, new int[] {20, F, 10});

	private static OutdoorFacts run(OutdoorSurvey s) {
		int guard = 0;
		while (!s.step()) assertTrue(++guard < 100_000, "the survey ends");
		return s.result();
	}

	@Test
	void countsRoadsLightAndGreenery() {
		OutdoorFacts f = run(new OutdoorSurvey(scene(), 24, F, 24, 80, BUILDINGS, view(), 100, 100_000, 100_000));
		assertEquals(2, f.buildings());
		assertEquals(2, f.linked(), "the two buildings share the road");
		assertEquals(19, f.roadCells());
		assertEquals(9, f.litRoadCells(), "light 7 is not lit");
		assertEquals(48 * 48 - 2, f.groundCells(), "every cell but the two trunks");
		assertEquals(11, f.litGroundCells(), "any block light counts on the ground");
		assertEquals(2, f.greenery(), "the flower and the tree near the road, once each");
	}

	@Test
	void aSmallBudgetTakesManyStepsAndFindsTheSame() {
		OutdoorSurvey big = new OutdoorSurvey(scene(), 24, F, 24, 80, BUILDINGS, view(), 100, 100_000, 100_000);
		OutdoorSurvey small = new OutdoorSurvey(scene(), 24, F, 24, 80, BUILDINGS, view(), 1, 3, 1);
		int steps = 0;
		while (!small.step()) steps++;
		assertTrue(steps >= 9, "one piece a step: at least the nine pieces, " + steps);
		assertEquals(run(big), small.result());
	}

	@Test
	void onlyTheClaimIsSurveyed() {
		OutdoorFacts f = run(new OutdoorSurvey(scene(), 24, F, 24, 10, List.of(), view(), 100, 100_000, 100_000));
		int inside = 0;
		for (int x = 0; x < 48; x++) for (int z = 0; z < 48; z++) if ((x - 24) * (x - 24) + (z - 24) * (z - 24) <= 100 && !(x == 30 && z == 30)) inside++; // the trunk at (30, 30) has no cell
		assertEquals(inside, f.groundCells());
		assertEquals(0, f.roadCells(), "the road is outside");
		assertEquals(0, f.buildings());
		assertEquals(0, f.greenery());
	}

	@Test
	void noRoadNoGreenery() {
		WalkMap bare = new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G).map();
		OutdoorFacts f = run(new OutdoorSurvey(bare, 24, F, 24, 80, BUILDINGS, view(), 100, 100_000, 100_000));
		assertEquals(0, f.roadCells());
		assertEquals(0, f.linked());
		assertEquals(0, f.greenery(), "flowers count only near a road or path");
	}

	@Test
	void aTrunkHiddenUnderLowLeavesIsStillFound() {
		// leaves one block over the ground all around the trunk at (8, 13): no cell within two blocks of it
		FakeBlocks w = new FakeBlocks(0, 56, 0, 48, 24, 48).ground(G).fill(2, G, 10, 20, G, 10, FakeBlocks.COBBLE);
		w.fill(6, F + 1, 11, 10, F + 1, 15, FakeBlocks.LEAVES).fill(8, F, 13, 8, 79, 13, FakeBlocks.PLANKS);
		WalkMap m = w.map();
		org.junit.jupiter.api.Assertions.assertFalse(m.isCell(9, F, 13), "the trunk's neighbour is under the leaves: no cell");
		View v = new View();
		v.trees.add(key(8, F, 13));
		OutdoorFacts f = run(new OutdoorSurvey(m, 24, F, 24, 80, List.of(), v, 100, 100_000, 100_000));
		assertEquals(1, f.greenery());
	}
}
