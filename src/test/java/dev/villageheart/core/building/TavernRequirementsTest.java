package dev.villageheart.core.building;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Tier;
import dev.villageheart.core.building.BuildingRules.CheckContext;
import dev.villageheart.core.room.Cell;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.FakeGrid;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.room.RoomContents;
import dev.villageheart.core.room.RoomScan;
import dev.villageheart.core.room.RoomScanner;
import dev.villageheart.core.tavern.TavernTables;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The Tavern (#116): a Village-tier room with floor 16, two tables (a wooden fence with a pressure plate on it), a note block, a jukebox and a light. */
class TavernRequirementsTest {
	private static final CheckContext VILLAGE = new CheckContext(Tier.VILLAGE, null, null, 0);
	private static final Cell STONE = Cell.solid("minecraft:stone");
	private static final Cell FENCE = Cell.solid("minecraft:oak_fence", RoomContents.WOODEN_FENCE, RoomContents.TALL);
	private static final Cell PLATE = Cell.open("minecraft:oak_pressure_plate", RoomContents.PRESSURE_PLATE);
	private static final Cell STONE_PLATE = Cell.open("minecraft:stone_pressure_plate", RoomContents.PRESSURE_PLATE);

	private static Map<String, Integer> full() {
		Map<String, Integer> m = new HashMap<>();
		m.put(RoomContents.TABLE, 2);
		m.put("minecraft:note_block", 1);
		m.put("minecraft:jukebox", 1);
		m.put(RoomContents.LIGHT, 1);
		return m;
	}

	private static Verdict check(int floor, Map<String, Integer> counts, CheckContext c) {
		return BuildingRules.checkRoom(BuildingType.TAVERN, new RoomFacts(true, List.of(), floor, counts), c);
	}

	@Test
	void theTavernIsAVillageRoomWithLogCornersAndBarrelEdges() {
		BuildingType t = BuildingType.TAVERN;
		assertEquals("tavern", t.id());
		assertEquals("Tavern", t.displayName());
		assertEquals(Tier.VILLAGE, t.tier());
		assertEquals(BuildingKind.ROOM, t.kind());
		assertEquals(Ring.uniform("minecraft:oak_log", "minecraft:barrel"), t.ring());
		assertEquals(BuildingType.values().length - 1, t.ordinal(), "appended last");
		assertEquals(16, Balance.TAVERN_MIN_FLOOR);
		assertEquals(2, Balance.TAVERN_MIN_TABLES);
	}

	@Test
	void twoTablesANoteBlockAJukeboxAndALightAreValid() {
		Verdict v = check(16, full(), VILLAGE);
		assertEquals(List.of(), v.reasons());
		assertEquals(BuildingStatus.VALID, v.status());
		assertEquals(0, v.slots(), "nobody is hired into a tavern");
	}

	@Test
	void eachMissingThingIsOneReason() {
		Map<String, Integer> oneTable = full();
		oneTable.put(RoomContents.TABLE, 1);
		assertEquals(List.of("Needs 1 more table"), check(16, oneTable, VILLAGE).reasons().stream().map(Reason::message).toList());
		Map<String, Integer> none = full();
		none.remove(RoomContents.TABLE);
		assertEquals(List.of("Needs 2 more tables"), check(16, none, VILLAGE).reasons().stream().map(Reason::message).toList());
		for (String key : List.of("minecraft:note_block", "minecraft:jukebox", RoomContents.LIGHT)) {
			Map<String, Integer> m = full();
			m.remove(key);
			Verdict v = check(16, m, VILLAGE);
			assertEquals(BuildingStatus.INVALID, v.status(), key);
			assertEquals(1, v.reasons().size(), key + ": " + v.reasons());
		}
		Map<String, Integer> noNote = full();
		noNote.remove("minecraft:note_block");
		assertEquals("Needs 1 more note block", check(16, noNote, VILLAGE).reasons().get(0).message());
		Map<String, Integer> noJukebox = full();
		noJukebox.remove("minecraft:jukebox");
		assertEquals("Needs 1 more jukebox", check(16, noJukebox, VILLAGE).reasons().get(0).message());
	}

	@Test
	void aSmallRoomOrAHamletSaysSo() {
		assertEquals(List.of(Reason.floorTooSmall(15, 16)), check(15, full(), VILLAGE).reasons());
		assertEquals(List.of(Reason.requiresTier(Tier.VILLAGE)), check(16, full(), new CheckContext(Tier.HAMLET, null, null, 0)).reasons());
	}

	@Test
	void aTableIsAWoodenFenceWithAPressurePlateOnIt() {
		Map<String, List<Pos>> contents = new HashMap<>();
		contents.put(RoomContents.WOODEN_FENCE, List.of(new Pos(1, 1, 1), new Pos(4, 1, 1), new Pos(7, 1, 1), new Pos(7, 2, 1), new Pos(9, 1, 1)));
		// a plate on the fence at (1, 1, 1) and on the top of the two-high post at x 7; one beside the fence at x 4; none on x 9
		contents.put(RoomContents.PRESSURE_PLATE, List.of(new Pos(1, 2, 1), new Pos(5, 2, 1), new Pos(7, 3, 1), new Pos(12, 1, 1)));
		assertEquals(List.of(new Pos(1, 1, 1), new Pos(7, 2, 1)), TavernTables.find(contents));
		assertEquals(List.of(), TavernTables.find(Map.of()));
	}

	@Test
	void aScannedRoomCountsItsTables() {
		FakeGrid g = new FakeGrid().hollow(0, 0, 0, 8, 4, 8, STONE).door(4, 1, 0);
		g.set(2, 1, 3, FENCE).set(2, 2, 3, PLATE);
		g.set(5, 1, 5, FENCE).set(5, 2, 5, STONE_PLATE); // any pressure plate
		g.set(6, 1, 2, FENCE); // a fence alone is no table
		g.set(3, 1, 6, PLATE); // nor is a plate on the floor
		RoomScan s = RoomScanner.scanFromMarker(g, new Pos(4, 3, -1), Dir.NORTH);
		assertTrue(s.valid(), s.problems().toString());
		RoomFacts f = RoomFacts.of(s);
		assertEquals(2, f.count(RoomContents.TABLE));
	}
}
