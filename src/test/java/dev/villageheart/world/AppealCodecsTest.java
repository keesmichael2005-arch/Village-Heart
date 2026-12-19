package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecsTest.*;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorldClaim;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.appeal.OutdoorFacts;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** #134: the village's appeal, saved flat and optional on the village (key {@code appeal} on RAW_B). Old saves load without it. */
class AppealCodecsTest {
	private static final HeartLocation A = new HeartLocation("minecraft:overworld", 10, 64, 10);
	private static final HeartLocation B = new HeartLocation("minecraft:overworld", 30, 64, 10);

	private static VillageState scored() {
		AppealBook book = AppealBook.EMPTY.withHouse(A, new HouseFacts(20, 14, 1, 3, 2)).withHouse(B, new HouseFacts(81, 81, 2, 12, 6))
				.withOutdoor(new OutdoorFacts(4, 2, 300, 40, 12000, 400, 9));
		return full().withBuilding(new BuildingRecord("house", A)).withBuilding(new BuildingRecord("house", B)).withAppeal(book);
	}

	@Test
	void aScoredVillageReloadsWithItsAppeal() {
		VillageState v = scored();
		JsonElement j = enc(VillageCodecs.VILLAGE_STATE, v);
		assertTrue(keys(j).contains("appeal"), "a flat key on the village");
		VillageState back = dec(VillageCodecs.VILLAGE_STATE, j);
		assertEquals(v.appeal(), back.appeal());
		assertEquals(v, back);
		assertEquals(v.appeal().village(), back.appeal().village(), "the same score after a reload");
	}

	@Test
	void anOldSaveWithNoKeyLoadsAndItsHousesAreNotScoredYet() {
		JsonObject j = enc(VillageCodecs.VILLAGE_STATE, scored()).getAsJsonObject();
		j.remove("appeal");
		VillageState back = dec(VillageCodecs.VILLAGE_STATE, j);
		assertEquals(AppealBook.EMPTY, back.appeal());
		assertTrue(back.appeal().house(A).isEmpty(), "not scored yet, until its next check");
		assertTrue(back.appeal().village().isEmpty(), "and no village score until the next dawn");
		assertEquals(scored().buildings(), back.buildings(), "everything else loads");
	}

	@Test
	void aVillageNeverScoredWritesNoKey() {
		assertFalse(keys(enc(VillageCodecs.VILLAGE_STATE, full())).contains("appeal"), "an old save's key set stays as it was");
	}

	@Test
	void aBrokenAppealReadsAsNotScoredAndTheVillageStays() {
		JsonObject j = enc(VillageCodecs.VILLAGE_STATE, scored()).getAsJsonObject();
		j.addProperty("appeal", "nonsense");
		VillageState back = dec(VillageCodecs.VILLAGE_STATE, j);
		assertEquals(AppealBook.EMPTY, back.appeal());
		assertEquals(scored().buildings(), back.buildings());
	}

	@Test
	void aBrokenHouseEntryIsDroppedAndTheRestKept() {
		JsonObject j = enc(VillageCodecs.VILLAGE_STATE, scored()).getAsJsonObject();
		JsonArray houses = j.getAsJsonObject("appeal").getAsJsonArray("houses");
		houses.get(0).getAsJsonObject().remove("marker");
		VillageState back = dec(VillageCodecs.VILLAGE_STATE, j);
		assertEquals(1, back.appeal().houses().size());
		assertTrue(back.appeal().house(B).isPresent());
		assertNotNull(back.appeal().outdoor());
	}

	@Test
	void theWorldClaimSurvivesTheSaveFile() {
		WorldClaim w = new WorldClaim(Optional.of(scored()));
		WorldClaim back = dec(VillageCodecs.WORLD_CLAIM, enc(VillageCodecs.WORLD_CLAIM, w));
		assertEquals(scored().appeal(), back.village().orElseThrow().appeal());
	}

	@Test
	void everyChangeKeepsTheAppealAndARemovedBuildingTakesItsOwn() {
		VillageState v = scored();
		assertEquals(v.appeal(), v.withTreasury(3).appeal());
		assertEquals(v.appeal(), v.withPackedToken(5L).appeal());
		assertEquals(v.appeal(), v.withPeople(dev.villageheart.core.people.People.EMPTY).appeal());
		VillageState gone = v.withoutBuilding(A);
		assertTrue(gone.appeal().house(A).isEmpty());
		assertTrue(gone.appeal().house(B).isPresent());
	}
}
