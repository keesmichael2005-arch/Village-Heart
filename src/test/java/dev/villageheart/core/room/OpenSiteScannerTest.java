package dev.villageheart.core.room;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.building.BuildingType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * #61: open job sites. A barn with big open doors and a fenced camp register; a gap of 3 blocks counts as closed, 4 does not; a job block
 * with nothing around it does not; House and Barracks still need a closed room; every room that is valid today stays valid.
 */
class OpenSiteScannerTest {
	private static final Cell STONE = Cell.solid("minecraft:stone");
	private static final Cell FENCE = Cell.solid("minecraft:oak_fence", RoomContents.TALL);
	private static final Cell TROUGH = Cell.solid("villageheart:feed_trough");
	private static final Cell CHOPPING = Cell.solid("villageheart:chopping_block");
	private static final Cell CHEST = Cell.solid("minecraft:chest", RoomContents.CHEST);

	/** Flat stone ground at y 0 well past the scanned area (feet at y 1), so an open yard really runs off to the edge. */
	private static FakeGrid ground() {
		return new FakeGrid().box(-32, 0, -32, 42, 0, 42, STONE);
	}

	/**
	 * A barn: stone walls x 0..8, z 0..6, y 1..4, a roof at y 5, and a 4-wide doorway with no door in the front (north) wall at x 3..6,
	 * y 1..3. A Feed Trough and a chest inside. The marker hangs on the front wall at (1, 3, -1), facing north.
	 */
	static FakeGrid barn() {
		FakeGrid g = ground();
		for (int x = 0; x <= 8; x++) for (int z = 0; z <= 6; z++) {
			g.set(x, 5, z, STONE);
			boolean wall = x == 0 || x == 8 || z == 0 || z == 6;
			for (int y = 1; y <= 4; y++) if (wall) g.set(x, y, z, STONE);
		}
		for (int x = 3; x <= 6; x++) for (int y = 1; y <= 3; y++) g.clear(x, y, 0);
		g.set(1, 1, 4, TROUGH);
		g.set(7, 1, 4, CHEST);
		return g;
	}

	static final Pos BARN_MARKER = new Pos(1, 3, -1);

	/** A fence ring x 0..10, z 0..10 at y 1 with a {@code gap}-wide opening in the south side from x 4; the marker on the north fence. */
	static FakeGrid camp(int gap) {
		FakeGrid g = ground();
		for (int i = 0; i <= 10; i++) {
			g.set(i, 1, 0, FENCE);
			g.set(i, 1, 10, FENCE);
			g.set(0, 1, i, FENCE);
			g.set(10, 1, i, FENCE);
		}
		for (int x = 4; x < 4 + gap; x++) g.clear(x, 1, 10);
		g.set(3, 1, 3, CHOPPING);
		g.set(7, 1, 3, CHEST);
		g.set(5, 1, -4, CHEST); // outside the camp: not counted
		return g;
	}

	static final Pos CAMP_MARKER = new Pos(5, 1, -1);

	@Test
	void barnWithOpenDoorsIsValid() {
		FakeGrid g = barn();
		assertFalse(RoomScanner.scanFromMarker(g, BARN_MARKER, Dir.NORTH).enclosed(), "no door: the old room rule refuses it");
		RoomScan s = OpenSiteScanner.scan(g, BARN_MARKER, Dir.NORTH);
		assertTrue(s.valid(), s.problems().toString());
		assertEquals(1, s.count("villageheart:feed_trough"));
		assertEquals(1, s.count(RoomContents.CHEST));
		assertTrue(s.floorArea() >= 35, "the barn floor: " + s.floorArea());
		assertTrue(s.contains(new Pos(4, 1, 3)), "inside the barn");
		assertTrue(s.contains(new Pos(4, 1, 0)), "the doorway, under the lintel");
		assertFalse(s.contains(new Pos(4, 1, -3)), "the yard beyond the open doors is not part of the site");
		assertFalse(s.contains(new Pos(12, 1, 3)), "nor is the ground beside the barn");
		assertTrue(s.occupies(new Pos(0, 2, 2)), "the walls are its shell");
	}

	@Test
	void fencedCampWithAThreeWideGateIsValid() {
		RoomScan s = OpenSiteScanner.scan(camp(3), CAMP_MARKER, Dir.NORTH);
		assertTrue(s.valid(), s.problems().toString());
		assertEquals(1, s.count("villageheart:chopping_block"));
		assertEquals(1, s.count(RoomContents.CHEST), "the chest outside the fence is not the camp's");
		assertTrue(s.floorArea() >= 81, "the camp floor: " + s.floorArea());
		assertTrue(s.contains(new Pos(5, 1, 5)));
		assertTrue(s.contains(new Pos(5, 1, 10)), "the gate itself");
		assertFalse(s.contains(new Pos(5, 1, 13)), "beyond the gate");
		assertFalse(s.contains(new Pos(5, 1, -2)), "in front of the marker");
	}

	@Test
	void aFourWideGapIsNotClosed() {
		RoomScan s = OpenSiteScanner.scan(camp(4), CAMP_MARKER, Dir.NORTH);
		assertFalse(s.valid());
		assertEquals(List.of(new RoomProblem(RoomProblem.Kind.NOT_ENCLOSED, CAMP_MARKER)), s.problems());
	}

	@Test
	void gapsUpToThreeAreClosedFourIsNot() {
		for (int gap = 1; gap <= 3; gap++) assertTrue(OpenSiteScanner.scan(camp(gap), CAMP_MARKER, Dir.NORTH).valid(), "gap " + gap);
		for (int gap = 4; gap <= 6; gap++) assertFalse(OpenSiteScanner.scan(camp(gap), CAMP_MARKER, Dir.NORTH).valid(), "gap " + gap);
	}

	/** A camp on a platform: the ground beyond it drops away. A drop is a way out, so it does not close the camp in. */
	@Test
	void aCliffDoesNotCloseACamp() {
		FakeGrid three = camp(3);
		FakeGrid four = camp(4);
		for (FakeGrid g : List.of(three, four)) {
			for (int x = -32; x <= 42; x++) for (int z = -32; z <= 42; z++) {
				if (x < -3 || x > 13 || z < -6 || z > 14) g.clear(x, 0, z);
			}
		}
		assertTrue(OpenSiteScanner.scan(three, CAMP_MARKER, Dir.NORTH).valid(), "a 3-wide gate on a platform");
		RoomScan s = OpenSiteScanner.scan(four, CAMP_MARKER, Dir.NORTH);
		assertEquals(RoomProblem.Kind.NOT_ENCLOSED, s.problems().get(0).kind(), "a 4-wide gap on a platform: " + s.problems());
	}

	@Test
	void aLoneJobBlockFailsWithTheReason() {
		FakeGrid g = ground();
		g.set(5, 1, 0, FENCE); // the post the marker hangs on
		g.set(5, 1, 2, CHOPPING);
		g.set(6, 1, 2, CHEST);
		RoomScan s = OpenSiteScanner.scan(g, CAMP_MARKER, Dir.NORTH);
		assertFalse(s.valid());
		assertEquals(RoomProblem.Kind.NOT_ENCLOSED, s.problems().get(0).kind());
		assertEquals("Needs walls, fences or a roof around it", s.problems().get(0).message());
	}

	@Test
	void aRoofOnPostsIsASite() {
		FakeGrid g = ground();
		for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) g.set(x, 4, z, STONE);
		for (int[] c : new int[][] {{0, 0}, {6, 0}, {0, 6}, {6, 6}}) for (int y = 1; y <= 3; y++) g.set(c[0], y, c[1], FENCE);
		g.set(2, 1, 2, CHOPPING);
		g.set(4, 1, 2, CHEST);
		RoomScan s = OpenSiteScanner.scan(g, new Pos(0, 2, -1), Dir.NORTH);
		assertTrue(s.valid(), s.problems().toString());
		assertEquals(1, s.count("villageheart:chopping_block"));
		assertFalse(s.contains(new Pos(3, 1, -2)), "the open ground in front of the shelter");
	}

	@Test
	void houseAndBarracksStillNeedAClosedRoom() {
		for (BuildingType t : new BuildingType[] {BuildingType.HOUSE, BuildingType.BARRACKS}) {
			RoomScan s = OpenSiteScanner.scanFor(t, barn(), BARN_MARKER, Dir.NORTH);
			assertFalse(s.enclosed(), t + " in an open barn");
			assertEquals(RoomProblem.Kind.NO_DOOR, s.problems().get(0).kind(), t.toString());
			assertFalse(OpenSiteScanner.scanFor(t, camp(3), CAMP_MARKER, Dir.NORTH).enclosed(), t + " in a fenced camp");
		}
		for (BuildingType t : BuildingType.values()) {
			if (!t.mayBeOpen()) continue;
			assertTrue(OpenSiteScanner.scanFor(t, barn(), BARN_MARKER, Dir.NORTH).valid(), t.toString());
		}
	}

	/** The fixtures of RoomScannerTest that pass there: the open scan gives exactly the same scan (the room rule comes first). */
	@Test
	void everyRoomThatPassesTodayStillPasses() {
		List<FakeGrid> rooms = new ArrayList<>();
		List<Pos> markers = new ArrayList<>();
		rooms.add(FakeGrid.room5x5x3());
		markers.add(FakeGrid.MARKER);
		FakeGrid gable = new FakeGrid();
		for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) {
			int top = 4 + Math.min(x, 6 - x);
			gable.set(x, top, z, STONE);
			gable.set(x, 0, z, STONE);
			if (x == 0 || x == 6 || z == 0 || z == 6) for (int y = 1; y < top; y++) gable.set(x, y, z, STONE);
		}
		gable.door(3, 1, 0);
		rooms.add(gable);
		markers.add(FakeGrid.MARKER);
		FakeGrid walls = FakeGrid.room5x5x3();
		walls.set(0, 2, 3, Cell.solid("minecraft:oak_fence"));
		walls.set(0, 2, 4, Cell.solid("minecraft:glass"));
		walls.door(6, 1, 3);
		rooms.add(walls);
		markers.add(FakeGrid.MARKER);
		FakeGrid contents = FakeGrid.room5x5x3();
		contents.set(1, 1, 1, CHEST).set(5, 1, 5, Cell.open("minecraft:torch", "#light")).set(0, 2, 3, Cell.solid("minecraft:barrel"));
		rooms.add(contents);
		markers.add(FakeGrid.MARKER);
		FakeGrid mezz = new FakeGrid().hollow(0, 0, 0, 6, 6, 6, STONE).door(3, 1, 0);
		mezz.box(1, 3, 1, 2, 3, 5, STONE);
		rooms.add(mezz);
		markers.add(FakeGrid.MARKER);
		FakeGrid big = new FakeGrid().hollow(0, 0, 0, 17, 17, 17, STONE).door(8, 1, 0);
		rooms.add(big);
		markers.add(new Pos(8, 3, -1));
		FakeGrid grounded = FakeGrid.room5x5x3();
		grounded.box(-30, -1, -30, 36, -1, 36, STONE);
		rooms.add(grounded);
		markers.add(FakeGrid.MARKER);
		for (Pos m : List.of(new Pos(2, 2, -1), new Pos(4, 2, -1), new Pos(2, 1, -1), new Pos(4, 3, -1))) {
			rooms.add(FakeGrid.room5x5x3());
			markers.add(m);
		}
		for (int i = 0; i < rooms.size(); i++) {
			RoomScan room = RoomScanner.scanFromMarker(rooms.get(i), markers.get(i), Dir.NORTH);
			assertTrue(room.valid(), "fixture " + i + " passes the room scan: " + room.problems());
			assertEquals(room, OpenSiteScanner.scan(rooms.get(i), markers.get(i), Dir.NORTH), "fixture " + i);
		}
	}

	@Test
	void anUnloadedAreaGivesNoVerdictOnlyWhenTheSiteReachesIt() {
		RoomScan cut = OpenSiteScanner.scan(camp(3).unloadedBeyondX(8), CAMP_MARKER, Dir.NORTH);
		assertFalse(cut.valid());
		assertEquals(RoomProblem.Kind.NOT_LOADED, cut.problems().get(0).kind(), "the camp itself runs into the unloaded area");
		RoomScan yard = OpenSiteScanner.scan(camp(3).unloadedBeyondX(14), CAMP_MARKER, Dir.NORTH);
		assertTrue(yard.valid(), "only the open yard outside reaches it: " + yard.problems());
		assertEquals(OpenSiteScanner.scan(camp(3), CAMP_MARKER, Dir.NORTH).interior(), yard.interior());
	}

	@Test
	void scanIsDeterministic() {
		assertEquals(OpenSiteScanner.scan(barn(), BARN_MARKER, Dir.NORTH), OpenSiteScanner.scan(barn(), BARN_MARKER, Dir.NORTH));
		assertEquals(OpenSiteScanner.scan(camp(3), CAMP_MARKER, Dir.NORTH), OpenSiteScanner.scan(camp(3), CAMP_MARKER, Dir.NORTH));
	}
}
