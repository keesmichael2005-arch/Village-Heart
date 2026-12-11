package dev.villageheart.core.ranch;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.building.Reason;
import dev.villageheart.core.room.Cell;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.FakeGrid;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.room.RoomContents;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** #61: the Pen. Its area and limit, one kind of animal, at least two of them, and the fence that closes it with no gaps. */
class PenRulesTest {
	private static final Cell STONE = Cell.solid("minecraft:stone");
	private static final Cell FENCE = Cell.solid("minecraft:oak_fence", RoomContents.TALL);
	private static final Cell GATE = Cell.solid("minecraft:oak_fence_gate", RoomContents.TALL);

	private static PenFacts pen(int area, Object... kindCount) {
		java.util.Map<AnimalKind, Integer> m = new java.util.EnumMap<>(AnimalKind.class);
		for (int i = 0; i < kindCount.length; i += 2) m.put((AnimalKind) kindCount[i], (Integer) kindCount[i + 1]);
		return new PenFacts(true, area, m);
	}

	private static List<String> messages(PenFacts f) { return PenRules.reasons(f).stream().map(Reason::message).toList(); }

	@Test
	void theLimitIsOneAnimalPerFourBlocksBetweenTwoAndTwelve() {
		assertEquals(2, PenRules.limit(1));
		assertEquals(2, PenRules.limit(8));
		assertEquals(2, PenRules.limit(11));
		assertEquals(3, PenRules.limit(12));
		assertEquals(8, PenRules.limit(32));
		assertEquals(9, PenRules.limit(36));
		assertEquals(12, PenRules.limit(48));
		assertEquals(12, PenRules.limit(Balance.PEN_MAX_AREA));
	}

	@Test
	void reasons() {
		assertEquals(List.of(), messages(pen(36, AnimalKind.COW, 2)));
		assertEquals(List.of(), messages(pen(36, AnimalKind.CHICKEN, 12)));
		assertEquals(List.of("Not fenced in"), messages(PenFacts.notFenced()));
		assertEquals(List.of("Not fenced in"), messages(null));
		assertEquals(List.of("Mixed animals: cows and sheep"), messages(pen(36, AnimalKind.COW, 3, AnimalKind.SHEEP, 1)));
		assertEquals(List.of("Mixed animals: cows, sheep and pigs"), messages(pen(36, AnimalKind.PIG, 1, AnimalKind.SHEEP, 1, AnimalKind.COW, 1)));
		assertEquals(List.of("Needs at least 2 animals"), messages(pen(36, AnimalKind.PIG, 1)));
		assertEquals(List.of("Needs at least 2 animals"), messages(pen(36)));
	}

	@Test
	void oneKindOnly() {
		assertEquals(java.util.Optional.of(AnimalKind.SHEEP), PenRules.kind(pen(9, AnimalKind.SHEEP, 4)));
		assertTrue(PenRules.kind(pen(9, AnimalKind.SHEEP, 4, AnimalKind.PIG, 1)).isEmpty());
		assertTrue(PenRules.kind(pen(9)).isEmpty());
		assertEquals(0, new PenFacts(true, 9, Map.of(AnimalKind.COW, 0)).animals().size(), "a zero count is no kind");
	}

	@Test
	void theFourKindsAndTheirFeed() {
		assertEquals(List.of("minecraft:wheat"), AnimalKind.COW.feeds());
		assertEquals(List.of("minecraft:wheat"), AnimalKind.SHEEP.feeds());
		assertEquals(List.of("minecraft:carrot", "minecraft:potato", "minecraft:beetroot"), AnimalKind.PIG.feeds());
		assertEquals(List.of("minecraft:wheat_seeds", "minecraft:beetroot_seeds", "minecraft:melon_seeds", "minecraft:pumpkin_seeds"),
				AnimalKind.CHICKEN.feeds());
		assertTrue(AnimalKind.byEntity("minecraft:mooshroom").isEmpty(), "a mooshroom is not a cow");
		assertTrue(AnimalKind.byEntity("minecraft:goat").isEmpty());
		assertEquals(AnimalKind.CHICKEN, AnimalKind.byEntity("minecraft:chicken").orElseThrow());
	}

	// ---- the fence ----------------------------------------------------------------------------------

	/** Stone ground at y 0; a fence ring at y 1 around x 0..w+1, z 0..d+1 (floor w x d); the marker on the north fence, facing north. */
	private static FakeGrid fenced(int w, int d, Cell wall) {
		FakeGrid g = new FakeGrid().box(-20, 0, -20, w + 21, 0, d + 21, STONE);
		for (int x = 0; x <= w + 1; x++) {
			g.set(x, 1, 0, wall);
			g.set(x, 1, d + 1, wall);
		}
		for (int z = 0; z <= d + 1; z++) {
			g.set(0, 1, z, wall);
			g.set(w + 1, 1, z, wall);
		}
		return g;
	}

	private static final Pos MARKER = new Pos(3, 1, -1);

	@Test
	void aFencedPenIsFoundBehindTheMarker() {
		PenScanner.PenScan s = PenScanner.scan(fenced(6, 6, FENCE), MARKER, Dir.NORTH);
		assertTrue(s.fencedIn());
		assertEquals(36, s.area());
		assertTrue(s.holds(1, 1, 1));
		assertTrue(s.holds(6, 2, 6), "an animal standing a little higher, on a slab or jumping");
		assertFalse(s.holds(3, 1, -2), "the marker's side of the fence");
		assertTrue(s.holds(0, 2, 3), "a calf pushed up onto the fence is still in the pen");
		assertFalse(s.holds(-1, 1, 3), "outside the fence");
		assertFalse(s.holds(3, 1, -1), "the marker in front of the fence");
		assertEquals(9, PenRules.limit(s.area()));
	}

	@Test
	void aMarkerHungInsideTheFenceFindsTheSamePen() {
		PenScanner.PenScan s = PenScanner.scan(fenced(6, 6, FENCE), new Pos(3, 1, 1), Dir.SOUTH);
		assertTrue(s.fencedIn());
		assertEquals(36, s.area());
	}

	@Test
	void anyGapLetsTheAnimalsOut() {
		FakeGrid g = fenced(6, 6, FENCE);
		g.clear(7, 1, 4);
		assertFalse(PenScanner.scan(g, MARKER, Dir.NORTH).fencedIn());
	}

	@Test
	void gatesWallsAndTwoHighBlocksCloseIt() {
		FakeGrid gate = fenced(6, 6, FENCE);
		gate.set(4, 1, 7, GATE);
		assertTrue(PenScanner.scan(gate, MARKER, Dir.NORTH).fencedIn(), "a fence gate");
		FakeGrid wall = fenced(6, 6, Cell.solid("minecraft:cobblestone_wall", RoomContents.TALL));
		assertTrue(PenScanner.scan(wall, MARKER, Dir.NORTH).fencedIn(), "a wall");
		FakeGrid stone2 = fenced(6, 6, FENCE);
		for (int z = 1; z <= 6; z++) {
			stone2.set(7, 1, z, STONE);
			stone2.set(7, 2, z, STONE);
		}
		assertTrue(PenScanner.scan(stone2, MARKER, Dir.NORTH).fencedIn(), "solid blocks two high");
		FakeGrid stone1 = fenced(6, 6, FENCE);
		for (int z = 1; z <= 6; z++) stone1.set(7, 1, z, STONE);
		assertFalse(PenScanner.scan(stone1, MARKER, Dir.NORTH).fencedIn(), "one block high: an animal jumps it");
	}

	@Test
	void aPenBiggerThan256BlocksIsNotFencedIn() {
		assertTrue(PenScanner.scan(fenced(16, 16, FENCE), new Pos(8, 1, -1), Dir.NORTH).fencedIn(), "256 blocks");
		assertEquals(256, PenScanner.scan(fenced(16, 16, FENCE), new Pos(8, 1, -1), Dir.NORTH).area());
		assertFalse(PenScanner.scan(fenced(16, 17, FENCE), new Pos(8, 1, -1), Dir.NORTH).fencedIn(), "272 blocks");
	}

	@Test
	void anUnloadedAreaOutsideTheFenceDoesNotMatter() {
		PenScanner.PenScan s = PenScanner.scan(fenced(6, 6, FENCE).unloadedBeyondX(12), new Pos(3, 1, 1), Dir.SOUTH);
		assertTrue(s.fencedIn(), "the outside side runs into it, the pen side does not");
		PenScanner.PenScan cut = PenScanner.scan(fenced(6, 6, FENCE).unloadedBeyondX(4), MARKER, Dir.NORTH);
		assertFalse(cut.fencedIn());
		assertNotNull(cut.notLoaded(), "no verdict while the pen cannot be seen");
	}

	@Test
	void aDropOffTheEdgeIsAWayOut() {
		FakeGrid g = new FakeGrid().box(-2, 0, -4, 6, 0, 10, STONE); // the ground ends east of the pen floor: a cliff
		for (int x = 0; x <= 7; x++) {
			g.set(x, 1, 0, FENCE);
			g.set(x, 1, 7, FENCE);
		}
		for (int z = 0; z <= 7; z++) g.set(0, 1, z, FENCE);
		assertFalse(PenScanner.scan(g, MARKER, Dir.NORTH).fencedIn(), "no east fence: the animals fall off");
		for (int z = 0; z <= 7; z++) g.set(7, 1, z, FENCE);
		assertTrue(PenScanner.scan(g, MARKER, Dir.NORTH).fencedIn(), "fenced on every side");
	}

	@Test
	void aMarkerOnAFenceInTheOpenIsNotAPen() {
		FakeGrid g = new FakeGrid().box(-30, 0, -30, 30, 0, 30, STONE);
		g.set(3, 1, 0, FENCE);
		assertFalse(PenScanner.scan(g, MARKER, Dir.NORTH).fencedIn());
	}
}
