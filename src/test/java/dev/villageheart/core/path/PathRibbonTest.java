package dev.villageheart.core.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.room.Pos;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PathRibbonTest {
	@Test
	void cobbleTenByOneThroughGrassIsAPath() {
		FakeGround g = grass(20, 5);
		g.fill(2, 2, 11, 2, GroundKind.PAVED);
		Set<Long> path = PathRibbon.cells(g);
		assertEquals(10, path.size());
		for (int x = 2; x <= 11; x++) assertTrue(path.contains(pack(x, 2)), "cell " + x);
		assertFalse(path.contains(pack(1, 2)));
		assertFalse(path.contains(pack(12, 2)));
		assertFalse(path.contains(pack(6, 1)));
	}

	@Test
	void eightLongIsNotAPath() {
		FakeGround g = grass(20, 5);
		g.fill(2, 2, 9, 2, GroundKind.PAVED);
		assertTrue(PathRibbon.cells(g).isEmpty());
	}

	@Test
	void fourWidePlazaIsNotAPath() {
		FakeGround g = grass(24, 8);
		g.fill(2, 2, 21, 5, GroundKind.PAVED);
		assertTrue(PathRibbon.cells(g).isEmpty());
	}

	@Test
	void grassIsNotAPath() {
		assertTrue(PathRibbon.cells(grass(16, 16)).isEmpty());
	}

	@Test
	void threeWideTenLongIsAPath() {
		FakeGround g = grass(16, 8);
		g.fill(1, 1, 10, 3, GroundKind.PAVED);
		Set<Long> path = PathRibbon.cells(g);
		assertEquals(30, path.size());
	}

	@Test
	void taggedAndStairsCountEvenWhenShort() {
		FakeGround g = grass(8, 8);
		g.set(3, 3, GroundKind.TAGGED);
		g.set(4, 3, GroundKind.STAIRS);
		Set<Long> path = PathRibbon.cells(g);
		assertEquals(Set.of(pack(3, 3), pack(4, 3)), path);
	}

	@Test
	void twoBuildingsShareATenBlockRibbon() {
		FakeGround g = grass(20, 6);
		g.fill(2, 3, 11, 3, GroundKind.PAVED);
		Set<Long> path = PathRibbon.cells(g);
		assertTrue(PathRibbon.buildingsShare(path, new Pos(2, 0, 3), new Pos(11, 0, 3)));
		assertFalse(PathRibbon.buildingsShare(path, new Pos(2, 0, 3), new Pos(18, 0, 3)));
	}

	private static FakeGround grass(int w, int d) {
		return new FakeGround(w, d).fill(0, 0, w - 1, d - 1, GroundKind.NATURAL);
	}

	private static long pack(int x, int z) { return Pos.pack(x, 0, z); }
}
