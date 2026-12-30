package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.villageheart.core.WorldClaim;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Old saves must load. {@code old_saves/world_claim_pre_139.json} is a full world claim (village, people, appeal, deaths, payroll, market,
 * growth, guide, caravan) written by the codecs of 7e0dda8a, the commit before the village kept a history (#139). Never regenerate it with
 * newer code: it stands for the saves players have.
 */
class OldSaveTest {
	static JsonObject pre139() {
		try (InputStream in = OldSaveTest.class.getResourceAsStream("/old_saves/world_claim_pre_139.json")) {
			assertNotNull(in, "the old save is on the classpath");
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	@Test
	void theOldSaveHoldsEveryPartOfTheClaim() {
		JsonObject o = pre139();
		assertEquals(Set.of("schema", "village", "reserved_job_blocks", "last_dinner_day", "payroll", "market", "growth", "guide", "caravan"), o.keySet());
		assertTrue(o.getAsJsonObject("village").keySet().containsAll(Set.of("heart", "owner", "owner_name", "claimed_at", "ranks", "known_players",
				"treasury", "tier", "buildings", "workers", "death_log", "people", "appeal", "packed_token")), o.getAsJsonObject("village").keySet().toString());
	}

	@Test
	void anOldSaveLoadsAndIsWrittenBackTheSame() {
		JsonObject o = pre139();
		WorldClaim w = VillageCodecsTest.dec(VillageCodecs.WORLD_CLAIM, o);
		assertEquals(1234, w.village().orElseThrow().treasury());
		assertEquals(o, VillageCodecsTest.enc(VillageCodecs.WORLD_CLAIM, w), "every key where it was, and no new one");
	}

	/** #133: a save from before mood: everyone starts in the middle, and the first mood adds its own key and touches no other. */
	@Test
	void anOldSaveStartsEveryoneAtFifty() {
		JsonObject o = pre139();
		WorldClaim w = VillageCodecsTest.dec(VillageCodecs.WORLD_CLAIM, o);
		assertTrue(w.mood().isEmpty());
		assertEquals(50, w.mood().of(new java.util.UUID(1, 1)).score());
		w.setMood(MoodCodecsTest.some());
		JsonObject now = VillageCodecsTest.enc(VillageCodecs.WORLD_CLAIM, w).getAsJsonObject();
		assertEquals(w, VillageCodecsTest.dec(VillageCodecs.WORLD_CLAIM, now));
		assertNotNull(now.remove("mood"), "saved under its own key");
		assertEquals(o, now);
	}
}
