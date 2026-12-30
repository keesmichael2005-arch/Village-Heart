package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecsTest.dec;
import static dev.villageheart.world.VillageCodecsTest.enc;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.villageheart.core.ClaimRules;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.WorldClaim;
import dev.villageheart.core.job.WorkSpeed;
import dev.villageheart.core.mood.Home;
import dev.villageheart.core.mood.MoodBook;
import dev.villageheart.core.mood.MoodEvent;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodRecord;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

/** Mood (#133) is saved under one flat optional key of the claim, {@code mood}. Bad mood data costs a mood, never the claim. */
class MoodCodecsTest {
	private static final HeartLocation HOUSE = new HeartLocation("minecraft:overworld", 5, 64, 5);
	private static final UUID ANN = new UUID(3, 1), BO = new UUID(3, 2), CY = new UUID(3, 3);

	static MoodBook some() {
		return MoodBook.EMPTY
				.with(ANN, new MoodRecord(72, List.of(List.of("minecraft:bread", "minecraft:cooked_beef"), List.of(), List.of("minecraft:potato")), Home.HOUSE,
						Optional.of(HOUSE), 11, List.of(new MoodEvent(MoodKind.FRIEND_DIED, 10, "Di"), new MoodEvent(MoodKind.RAID_WON, 9, "")), 12))
				.with(BO, new MoodRecord(8, List.of(List.of()), Home.NONE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN, List.of(), 12))
				.with(CY, MoodRecord.NEW.with(new MoodEvent(MoodKind.NEW_BABY, 12, "Kid")));
	}

	private static JsonObject saved() { return enc(MoodCodecs.MOOD, some()).getAsJsonObject(); }

	private static JsonObject ann(JsonObject saved) {
		for (var e : saved.getAsJsonArray("villagers")) if (e.getAsJsonObject().get("id").getAsString().equals(ANN.toString())) return e.getAsJsonObject();
		throw new AssertionError("Ann is saved: " + saved);
	}

	private static WorldClaim oldClaim() { return dec(VillageCodecs.WORLD_CLAIM, OldSaveTest.pre139()); }

	@Test void aRoundTripKeepsEverything() {
		assertEquals(3, some().villagers().size());
		assertEquals(some(), dec(MoodCodecs.MOOD, saved()));
		var nbt = MoodCodecs.MOOD.encodeStart(NbtOps.INSTANCE, some()).getOrThrow();
		assertEquals(some(), MoodCodecs.MOOD.parse(NbtOps.INSTANCE, nbt).getOrThrow());
	}

	/** Raw facts only: a new number in Balance must apply at once. */
	@Test void noPointsAreSaved() {
		assertFalse(saved().toString().contains("points"), saved().toString());
		assertFalse(saved().toString().contains("target"));
	}

	@Test void aVillageWithNoMoodWritesNoKey() {
		assertFalse(enc(VillageCodecs.WORLD_CLAIM, oldClaim()).getAsJsonObject().has("mood"));
	}

	@Test void aBrokenMoodCostsOnlyTheMood() {
		for (var broken : List.of(new JsonPrimitive("broken"), new JsonPrimitive(7), new JsonArray(), brokenList())) {
			JsonObject o = OldSaveTest.pre139();
			o.add("mood", broken);
			assertEquals(oldClaim(), dec(VillageCodecs.WORLD_CLAIM, o), "the village and everything else load: " + broken);
		}
	}

	private static JsonObject brokenList() {
		JsonObject o = new JsonObject();
		o.addProperty("villagers", "broken");
		return o;
	}

	@Test void aBrokenVillagerCostsOnlyItself() {
		JsonObject o = saved();
		ann(o).addProperty("id", "nobody");
		MoodBook b = dec(MoodCodecs.MOOD, o);
		assertEquals(some().villagers().size() - 1, b.villagers().size());
		assertEquals(some().of(BO), b.of(BO));
	}

	@Test void aBrokenValueCostsOnlyItself() {
		JsonObject o = saved();
		ann(o).addProperty("score", "broken");
		ann(o).addProperty("home", "igloo");
		ann(o).getAsJsonArray("events").get(0).getAsJsonObject().addProperty("kind", "won_the_lottery");
		MoodRecord r = dec(MoodCodecs.MOOD, o).of(ANN);
		assertEquals(50, r.score());
		assertEquals(Home.UNKNOWN, r.home());
		assertEquals(List.of(new MoodEvent(MoodKind.RAID_WON, 9, "")), r.events());
		assertEquals(some().of(ANN).dinners(), r.dinners(), "the others are untouched");
		JsonObject ordinary = saved();
		ann(ordinary).getAsJsonArray("events").get(1).getAsJsonObject().addProperty("kind", "tavern");
		assertEquals(1, dec(MoodCodecs.MOOD, ordinary).of(ANN).events().size(), "a kind that is no event");
	}

	@Test void aScoreOutOfRangeIsClamped() {
		JsonObject o = saved();
		ann(o).addProperty("score", 400);
		assertEquals(100, dec(MoodCodecs.MOOD, o).of(ANN).score());
	}

	@Test void aNewVillageStartsWithoutTheOldOnesMoods() {
		HeartLocation at = new HeartLocation("minecraft:overworld", 1, 64, 1);
		WorldClaim w = new WorldClaim();
		w.setMood(some());
		assertEquals(ClaimRules.Result.CLAIMED, w.claim(at, new UUID(1, 1), "O", 5, 0));
		assertTrue(w.mood().isEmpty(), "claimed");
		w.setMood(some());
		assertTrue(w.releaseAt(at).isPresent());
		assertTrue(w.mood().isEmpty(), "released");
		w.setMood(some());
		w.clear();
		assertTrue(w.mood().isEmpty(), "cleared");
	}
}
