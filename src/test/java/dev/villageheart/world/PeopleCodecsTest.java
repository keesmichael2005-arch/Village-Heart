package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The book of people is saved under one flat optional key, {@code people} (#132). Old saves load; a round trip keeps everything. */
class PeopleCodecsTest {
	private static UUID id(int i) { return new UUID(0xB00C_0000L + i, i); }

	static People full() {
		People p = People.EMPTY.start(2).see(id(1), "Ma", 2, true).see(id(2), "Pa", 2, true).see(id(5), "Newcomer", 6, false)
				.withTraits(id(5), Traits.of(Trait.GLUTTON, Trait.CHATTY))
				.born(id(3), "Kid", List.of(id(1), id(2)), 4)
				.withScore(id(1), id(5), -42, 6)
				.tell(id(2), StoryEntry.of(StoryKind.LEVEL_UP, 7, "minecraft:farmer", "2"))
				.see(id(4), "Gone", 3, false).withScore(id(2), id(4), 35, 5);
		return p.died(id(4), "lumberjack", "minecraft:zombie", 8);
	}

	@Test
	void aRoundTripKeepsTheWholeBook() {
		People p = full();
		JsonElement j = PeopleCodecs.PEOPLE.encodeStart(JsonOps.INSTANCE, p).getOrThrow();
		assertEquals(p, PeopleCodecs.PEOPLE.parse(JsonOps.INSTANCE, j).getOrThrow());
	}

	@Test
	void theVillageSavesItUnderOneFlatOptionalKey() {
		VillageState v = VillageCodecsTest.full().withPeople(full());
		JsonElement e = VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, v).getOrThrow();
		assertTrue(e.getAsJsonObject().has("people"), "the key");
		assertEquals(v, VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, e).getOrThrow());
		JsonElement empty = VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, VillageCodecsTest.full()).getOrThrow();
		assertFalse(empty.getAsJsonObject().has("people"), "an empty book is not written");
	}

	@Test
	void anOldSaveWithoutTheKeyLoads() {
		JsonElement old = VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, VillageCodecsTest.full()).getOrThrow();
		VillageState v = VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertEquals(People.EMPTY, v.people());
		assertFalse(v.people().started(), "the first census starts the book");
	}

	@Test
	void aBrokenBookNeverDropsTheVillage() {
		JsonObject e = VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, VillageCodecsTest.full()).getOrThrow().getAsJsonObject();
		e.add("people", JsonParser.parseString("\"nonsense\""));
		VillageState v = VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, e).getOrThrow();
		assertEquals(People.EMPTY, v.people());
	}

	@Test
	void unknownOrBrokenEntriesAreDroppedOrRolledAgain() {
		String json = "{\"living\":[{\"id\":\"" + id(1) + "\",\"name\":\"A\",\"traits\":[99,1],\"story\":[{\"kind\":999,\"day\":1},"
				+ "{\"kind\":2,\"day\":3}]},{\"id\":\"bad\"}],\"since\":2}";
		People p = PeopleCodecs.PEOPLE.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
		assertEquals(1, p.living().size(), "the unreadable villager is dropped");
		assertEquals(Traits.roll(id(1)), p.person(id(1)).orElseThrow().traits(), "an unknown trait: rolled again from the id");
		assertEquals(1, p.person(id(1)).orElseThrow().story().size(), "an unknown story kind is dropped");
		assertEquals(2, p.since());
	}
}
