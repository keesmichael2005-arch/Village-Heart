package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecsTest.*;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorldClaim;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** #146: the packed token of a village whose Heart is being moved: saved flat and optional on the village (RAW_B). */
class VillageStateCodecTest {
	@Test void aPackedVillageReloadsPacked() {
		VillageState v = full().withPackedToken(-4_611_686_018_427_387_904L);
		assertTrue(v.packed());
		JsonElement j = enc(VillageCodecs.VILLAGE_STATE, v);
		assertEquals(-4_611_686_018_427_387_904L, j.getAsJsonObject().get("packed_token").getAsLong(), "a flat key on the village");
		VillageState back = dec(VillageCodecs.VILLAGE_STATE, j);
		assertEquals(v, back);
		assertTrue(back.packed());
		assertEquals(v.packedToken(), back.packedToken());
	}

	@Test void anOldSaveWithNoKeyLoadsNotPacked() {
		JsonObject j = enc(VillageCodecs.VILLAGE_STATE, full()).getAsJsonObject();
		j.remove("packed_token");
		VillageState back = dec(VillageCodecs.VILLAGE_STATE, j);
		assertFalse(back.packed());
		assertEquals(0L, back.packedToken());
		assertEquals(full(), back);
	}

	@Test void aVillageThatIsNotPackedWritesNoKey() {
		assertFalse(keys(enc(VillageCodecs.VILLAGE_STATE, full())).contains("packed_token"), "the key set of an unmoved village stays as it was");
	}

	@Test void aPackedWorldClaimSurvivesTheSaveFile() {
		WorldClaim w = new WorldClaim(Optional.of(full().withPackedToken(99L)));
		WorldClaim back = dec(VillageCodecs.WORLD_CLAIM, enc(VillageCodecs.WORLD_CLAIM, w));
		assertEquals(99L, back.village().orElseThrow().packedToken());
	}

	@Test void everyChangeKeepsTheToken() {
		VillageState v = full().withPackedToken(5L);
		assertEquals(5L, v.withTreasury(3).packedToken());
		assertEquals(5L, v.withTier(dev.villageheart.core.Tier.HAMLET).packedToken());
		assertEquals(5L, v.withPeople(dev.villageheart.core.people.People.EMPTY).packedToken());
		assertEquals(5L, v.withPlayerPlans(java.util.List.of()).packedToken());
		assertEquals(5L, v.withRank(STEW, dev.villageheart.core.Rank.RESIDENT).packedToken());
	}

	@Test void placingMovesTheHeartAndClearsTheToken() {
		HeartLocation next = new HeartLocation(full().heart().dimension(), full().heart().x() + 5, full().heart().y(), full().heart().z());
		VillageState v = full().withPackedToken(5L).withHeart(next).withPackedToken(0L);
		assertEquals(next, v.heart());
		assertFalse(v.packed());
		assertEquals(full().treasury(), v.treasury());
		assertEquals(full().workers(), v.workers());
		assertEquals(full().buildings(), v.buildings());
		assertEquals(full().ranks(), v.ranks());
		assertEquals(full().tier(), v.tier());
	}

	@Test void aPackedVillageHasNoHeartStandingAnywhere() {
		VillageState v = full().withPackedToken(5L);
		assertFalse(v.isHeartAt(v.heart()), "no block is the Heart while it is packed");
		assertTrue(full().isHeartAt(full().heart()));
	}

	@Test void removingABlockAtTheOldSpotDoesNotReleaseAPackedVillage() {
		WorldClaim w = new WorldClaim(Optional.of(full().withPackedToken(5L)));
		assertTrue(w.releaseAt(full().heart()).isEmpty(), "the Heart's removal during packing must not release the village");
		assertTrue(w.village().isPresent());
		assertEquals(WorldClaim.BreakDecision.ALLOWED_UNCLAIMED, w.mayBreakHeart(full().heart(), OWNER), "a block there is not the claimed Heart");
	}
}
