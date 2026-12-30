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
import dev.villageheart.core.history.HistoryRow;
import dev.villageheart.core.history.Series;
import dev.villageheart.core.history.VillageHistory;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

/** The village's history (#139) is saved under one flat optional key of the claim, {@code history}. Old saves load, and a gap never reads as 0. */
class HistoryCodecsTest {
	static VillageHistory three() {
		Map<Series, Integer> all = new EnumMap<>(Series.class);
		for (Series s : Series.values()) all.put(s, 10 + s.ordinal());
		Map<Series, Integer> zeros = new EnumMap<>(Series.class);
		for (Series s : Series.values()) zeros.put(s, 0);
		return new VillageHistory(List.of(new HistoryRow(3, false, false, Map.of(Series.POPULATION, 5)), new HistoryRow(4, true, false, all),
				new HistoryRow(6, false, true, zeros)), Optional.of(new VillageHistory.Marks(12, 7, 30, -1)));
	}

	private static JsonObject saved() { return enc(HistoryCodecs.HISTORY, three()).getAsJsonObject(); }

	private static WorldClaim oldClaim() { return dec(VillageCodecs.WORLD_CLAIM, OldSaveTest.pre139()); }

	@Test void aRoundTripKeepsEverything() {
		assertEquals(three(), dec(HistoryCodecs.HISTORY, saved()));
		var nbt = HistoryCodecs.HISTORY.encodeStart(NbtOps.INSTANCE, three()).getOrThrow();
		assertEquals(three(), HistoryCodecs.HISTORY.parse(NbtOps.INSTANCE, nbt).getOrThrow());
		assertEquals(VillageHistory.EMPTY, dec(HistoryCodecs.HISTORY, enc(HistoryCodecs.HISTORY, VillageHistory.EMPTY)));
	}

	@Test void anOldSaveLoadsWithAnEmptyHistory() {
		assertEquals(VillageHistory.EMPTY, oldClaim().history());
	}

	/** Every key an old save has stays where it was: the history only adds its own. */
	@Test void theHistoryAddsOneKeyAndTouchesNoOther() {
		WorldClaim w = oldClaim();
		w.setHistory(three());
		JsonObject o = enc(VillageCodecs.WORLD_CLAIM, w).getAsJsonObject();
		assertEquals(w, dec(VillageCodecs.WORLD_CLAIM, o));
		assertEquals(three(), dec(VillageCodecs.WORLD_CLAIM, o).history());
		assertNotNull(o.remove("history"), "saved under its own key");
		assertEquals(OldSaveTest.pre139(), o);
	}

	/** A series added in a later version has no column in this save. */
	@Test void aMissingColumnIsNotRecordedNeverZero() {
		JsonObject o = saved();
		o.getAsJsonObject("series").remove("treasury");
		VillageHistory h = dec(HistoryCodecs.HISTORY, o);
		assertEquals(3, h.rows().size());
		for (HistoryRow r : h.rows()) assertTrue(r.value(Series.TREASURY).isEmpty(), "day " + r.day());
		assertEquals(5, h.rows().get(0).value(Series.POPULATION).orElseThrow(), "the others are untouched");
		assertEquals(0, h.rows().get(2).value(Series.WORKERS).orElseThrow(), "a recorded 0 stays 0");
	}

	@Test void aShortColumnLinesUpWithTheNewestDays() {
		JsonObject o = saved();
		JsonArray one = new JsonArray();
		one.add(77);
		o.getAsJsonObject("series").add("treasury", one);
		VillageHistory h = dec(HistoryCodecs.HISTORY, o);
		assertTrue(h.rows().get(0).value(Series.TREASURY).isEmpty());
		assertTrue(h.rows().get(1).value(Series.TREASURY).isEmpty());
		assertEquals(77, h.rows().get(2).value(Series.TREASURY).orElseThrow());
	}

	@Test void anUnknownSeriesIsSkipped() {
		JsonObject o = saved();
		JsonArray c = new JsonArray();
		for (int i = 0; i < 3; i++) c.add(50);
		o.getAsJsonObject("series").add("reputation", c);
		assertEquals(three(), dec(HistoryCodecs.HISTORY, o));
	}

	@Test void aBrokenColumnLosesOnlyItself() {
		JsonObject o = saved();
		o.getAsJsonObject("series").add("treasury", new JsonPrimitive("broken"));
		VillageHistory h = dec(HistoryCodecs.HISTORY, o);
		for (HistoryRow r : h.rows()) assertTrue(r.value(Series.TREASURY).isEmpty());
		assertEquals(11, h.rows().get(1).value(Series.WORKERS).orElseThrow());
	}

	@Test void aBrokenHistoryLosesOnlyTheHistory() {
		JsonObject o = OldSaveTest.pre139();
		o.add("history", new JsonPrimitive("broken"));
		WorldClaim w = dec(VillageCodecs.WORLD_CLAIM, o);
		assertEquals(oldClaim(), w, "the village and everything else load");
		JsonObject noDays = saved();
		noDays.remove("days");
		o.add("history", noDays);
		assertEquals(oldClaim(), dec(VillageCodecs.WORLD_CLAIM, o));
	}

	@Test void aNewVillageStartsWithoutTheOldOnesHistory() {
		HeartLocation at = new HeartLocation("minecraft:overworld", 1, 64, 1);
		WorldClaim w = new WorldClaim();
		w.setHistory(three());
		assertEquals(ClaimRules.Result.CLAIMED, w.claim(at, new UUID(1, 1), "O", 5, 0));
		assertTrue(w.history().isEmpty(), "claimed");
		w.setHistory(three());
		assertTrue(w.releaseAt(at).isPresent());
		assertTrue(w.history().isEmpty(), "released");
		w.setHistory(three());
		w.clear();
		assertTrue(w.history().isEmpty(), "cleared");
	}
}
