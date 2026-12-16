package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.WorldClaim;
import dev.villageheart.core.market.AwayVillager;
import dev.villageheart.core.market.CaravanClock;
import dev.villageheart.core.market.CaravanState;
import dev.villageheart.core.market.Cargo;
import dev.villageheart.core.market.ExportRule;
import dev.villageheart.core.market.ExportRules;
import dev.villageheart.core.market.Listing;
import dev.villageheart.core.market.LivingPrices;
import dev.villageheart.core.market.Reserves;
import dev.villageheart.core.market.TownEvent;
import dev.villageheart.core.market.TownListings;
import dev.villageheart.core.market.Trip;
import dev.villageheart.core.market.TripResult;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Caravans step 5: the {@code caravan} key on the claim (#91). Old worlds load; a broken entry drops only itself. */
class CaravanCodecTest {
	static final UUID M = new UUID(5, 1), G = new UUID(5, 2), M2 = new UUID(5, 3);
	static final HeartLocation CHEST = new HeartLocation("minecraft:overworld", 10, 64, 12);
	static final HeartLocation SPOT = new HeartLocation("minecraft:overworld", 140, 70, 12);

	static CaravanState full() {
		Listing a = new Listing(0, "Ashford", "minecraft:andesite", 64, 3), b = new Listing(1, "Brindlemere", "minecraft:glass", 32, 2);
		LivingPrices prices = new LivingPrices(4, Map.of("minecraft:oak_log", -0.25), Map.of("minecraft:wheat", 0.1),
				List.of(new TownEvent("Ashford", "minecraft:wheat", TownEvent.Kind.GLUT, 0.7)), List.of(new TownEvent("Ironvale", "minecraft:coal", TownEvent.Kind.SHORTAGE, 1.4)));
		Trip trip = new Trip(4, SPOT, List.of(new Cargo(CHEST, "minecraft:oak_log", 90)), 90, 10, List.of(b), 2, false, 1);
		TripResult last = new TripResult(3, 120, 14, List.of(a), 3, true, false, List.of(b));
		return new CaravanState(new CaravanClock(CaravanClock.Phase.AWAY, 41, 1, 4),
				ExportRules.EMPTY.with("minecraft:sand", ExportRule.NEVER).with("minecraft:dirt", ExportRule.SELL_ALL).with("minecraft:oak_log", ExportRule.keep(10)),
				List.of(1, 0), false, prices, new TownListings(4, List.of(a)), Optional.of(trip),
				List.of(new AwayVillager(M, AwayVillager.Role.MERCHANT, Optional.of("{UUID:[I;0,5,0,1],Health:20.0f}")),
						new AwayVillager(G, AwayVillager.Role.GUARD, Optional.empty())),
				Optional.of(last), 0.375);
	}

	static JsonElement enc(CaravanState c) { return CaravanCodecs.CARAVAN.encodeStart(JsonOps.INSTANCE, c).getOrThrow(); }

	static CaravanState dec(JsonElement j) { return CaravanCodecs.CARAVAN.parse(JsonOps.INSTANCE, j).getOrThrow(); }

	@Test
	void roundTrip() {
		CaravanState c = full();
		assertEquals(c, dec(enc(c)));
		assertEquals(CaravanState.initial(), dec(enc(CaravanState.initial())));
		WorldClaim w = new WorldClaim();
		w.setCaravan(c);
		WorldClaim back = VillageCodecs.WORLD_CLAIM.parse(JsonOps.INSTANCE, VillageCodecs.WORLD_CLAIM.encodeStart(JsonOps.INSTANCE, w).getOrThrow()).getOrThrow();
		assertEquals(c, back.caravan());
		// through NBT too (the real save format), with the villager's SNBT intact
		var nbt = CaravanCodecs.CARAVAN.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, c).getOrThrow();
		assertEquals(c, CaravanCodecs.CARAVAN.parse(net.minecraft.nbt.NbtOps.INSTANCE, nbt).getOrThrow());
	}

	@Test
	void aWorldWithoutCaravansLoadsWithItsMerchantAndReserves() {
		String old = "{\"schema\":1,\"village\":{\"heart\":{\"dim\":\"minecraft:overworld\",\"x\":0,\"y\":64,\"z\":0},\"owner\":\"" + new UUID(9, 9)
				+ "\",\"owner_name\":\"kees\",\"claimed_at\":5,\"treasury\":12,\"tier\":\"village\",\"workers\":[{\"villager\":\"" + M + "\",\"job\":\"merchant\","
				+ "\"building\":{\"dim\":\"minecraft:overworld\",\"x\":4,\"y\":64,\"z\":4},\"job_block\":{\"dim\":\"minecraft:overworld\",\"x\":5,\"y\":64,\"z\":5},\"level\":2}]},"
				+ "\"market\":{\"food_reserve_days\":5,\"item_reserve\":96,\"ledger\":{\"day\":7,\"by_merchant\":[{\"villager\":\"" + M + "\",\"sold\":4}]}}}";
		WorldClaim w = VillageCodecs.WORLD_CLAIM.parse(JsonOps.INSTANCE, JsonParser.parseString(old)).getOrThrow();
		assertEquals(CaravanState.initial(), w.caravan());
		assertEquals("merchant", w.village().orElseThrow().workers().get(0).jobId());
		assertEquals(new Reserves(5, 96), w.market().reserves(), "the old reserves are the default export rules");
		assertEquals(ExportRule.keep(96), w.caravan().rules().ruleFor("minecraft:cobblestone", false, false, w.market().reserves()));
		assertEquals(ExportRule.foodDays(5), w.caravan().rules().ruleFor("minecraft:bread", false, true, w.market().reserves()));
		// and a fresh caravan is not written, so the old key set stays
		JsonObject again = VillageCodecs.WORLD_CLAIM.encodeStart(JsonOps.INSTANCE, w).getOrThrow().getAsJsonObject();
		assertFalse(again.has("caravan"));
	}

	@Test
	void aBrokenEntryDropsOnlyItself() {
		JsonObject o = enc(full()).getAsJsonObject();
		JsonArray away = o.getAsJsonArray("away");
		away.get(0).getAsJsonObject().addProperty("villager", "not-a-uuid");
		o.getAsJsonObject("listings").getAsJsonArray("listings").get(0).getAsJsonObject().addProperty("count", 0);
		o.getAsJsonObject("rules").getAsJsonArray("items").get(0).getAsJsonObject().addProperty("kind", "DANCE");
		CaravanState c = dec(o);
		assertEquals(1, c.away().size(), "the other away villager is kept");
		assertEquals(G, c.away().get(0).villager());
		assertTrue(c.listings().listings().isEmpty());
		assertEquals(2, c.rules().byItem().size(), "the other rules are kept");
		assertEquals(full().trip(), c.trip());
		assertEquals(full().prices(), c.prices());

		// a broken trip drops the trip, never the claim
		JsonObject t = enc(full()).getAsJsonObject();
		t.getAsJsonObject("trip").remove("spot");
		CaravanState noTrip = dec(t);
		assertTrue(noTrip.trip().isEmpty());
		assertEquals(full().away(), noTrip.away());

		// a broken caravan key reads as a fresh caravan and the village survives
		JsonObject claim = VillageCodecs.WORLD_CLAIM.encodeStart(JsonOps.INSTANCE, new WorldClaim()).getOrThrow().getAsJsonObject();
		claim.addProperty("caravan", 7);
		assertEquals(CaravanState.initial(), VillageCodecs.WORLD_CLAIM.parse(JsonOps.INSTANCE, claim).getOrThrow().caravan());
	}

	@Test
	void rulesOutOfRangeAreClamped() {
		JsonObject o = enc(full()).getAsJsonObject();
		o.getAsJsonObject("rules").getAsJsonArray("items").get(2).getAsJsonObject().addProperty("keep", 1_000_000);
		assertEquals(ExportRule.keep(dev.villageheart.core.Balance.MAX_ITEM_RESERVE), dec(o).rules().byItem().get("minecraft:oak_log"));
	}

	@Test
	void theClaimClearsTheCaravanWithTheVillage() {
		WorldClaim w = new WorldClaim();
		w.setCaravan(full());
		w.clear();
		assertEquals(CaravanState.initial(), w.caravan());
		assertEquals(List.of(M, M2).size(), 2);
	}
}
