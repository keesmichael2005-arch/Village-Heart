package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.LegacySave;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.heart.ActivityKind;
import dev.villageheart.core.mine.AwayState;
import dev.villageheart.core.room.RoomProblem;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * #61: the Hunter is retired. A save written before it loads: the Hunter's records and its two buildings are dropped, the villager is an
 * ordinary jobless one (its worker data does not read), an away Hunter's trip still reads so it can be brought back up, and no ordinal
 * another save or packet relies on moved.
 */
class LegacySaveTest {
	static final String LOC = "{\"dim\":\"minecraft:overworld\",\"x\":1,\"y\":2,\"z\":3}";
	static final String LOC2 = "{\"dim\":\"minecraft:overworld\",\"x\":5,\"y\":2,\"z\":3}";
	static final String LOC3 = "{\"dim\":\"minecraft:overworld\",\"x\":9,\"y\":2,\"z\":3}";
	static final String BASE = "\"heart\":{\"dim\":\"minecraft:overworld\",\"x\":1,\"y\":2,\"z\":3},"
			+ "\"owner\":\"11111111-1111-1111-1111-111111111111\",\"owner_name\":\"a\",\"claimed_at\":4";
	static final String HUNTER = "44444444-4444-4444-4444-444444444444";
	static final String FARMER = "55555555-5555-5555-5555-555555555555";

	@Test
	void anOldVillageWithAHunterLoadsWithoutIt() {
		String json = "{" + BASE
				+ ",\"buildings\":[{\"type\":\"hunting_lodge\",\"marker\":" + LOC + ",\"status\":\"valid\"},"
				+ "{\"type\":\"hunting_ground\",\"marker\":" + LOC2 + ",\"status\":\"valid\",\"link\":" + LOC + "},"
				+ "{\"type\":\"farmhouse\",\"marker\":" + LOC3 + "}]"
				+ ",\"workers\":[{\"villager\":\"" + HUNTER + "\",\"job\":\"hunter\",\"building\":" + LOC + ",\"job_block\":" + LOC2 + "},"
				+ "{\"villager\":\"" + FARMER + "\",\"job\":\"farmer\",\"building\":" + LOC3 + ",\"job_block\":" + LOC3 + "}]}";
		var parsed = VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
		assertTrue(parsed.result().isPresent(), "the village still loads: " + parsed.error());
		VillageState v = parsed.getOrThrow();
		assertEquals(List.of("farmer"), v.workers().stream().map(WorkerRecord::jobId).toList(), "the Hunter's record is gone, the farmer stays");
		assertEquals(List.of("farmhouse"), v.buildings().stream().map(BuildingRecord::typeId).toList(), "Lodge and Flag records are gone");
	}

	@Test
	void aHuntersWorkerDataDoesNotReadSoTheVillagerIsJobless() {
		String hunter = "{\"job\":\"hunter\",\"building\":" + LOC + ",\"job_block\":" + LOC2 + ",\"level\":2,\"xp\":40}";
		var r = WorkerCodecs.WORKER_DATA.parse(JsonOps.INSTANCE, JsonParser.parseString(hunter));
		assertTrue(r.result().isEmpty(), "the attachment is dropped (Fabric skips it with a WARN)");
		assertTrue(r.error().orElseThrow().message().contains("Retired job hunter"), r.error().orElseThrow().message());
		String rancher = hunter.replace("hunter", "rancher");
		assertEquals(JobType.RANCHER, WorkerCodecs.WORKER_DATA.parse(JsonOps.INSTANCE, JsonParser.parseString(rancher)).getOrThrow().job());
	}

	@Test
	void anAwayHuntersTripStillReadsSoItCanBeBroughtBack() {
		String away = "{\"trip\":{\"job\":\"hunter\",\"site\":" + LOC2 + ",\"surface\":{\"x\":4,\"y\":2,\"z\":3},\"hold\":{\"x\":5,\"y\":2,\"z\":4},"
				+ "\"since\":100,\"prior\":{}},\"rolls\":3,\"done_day\":2,\"done_today\":1}";
		AwayState st = AwayCodecs.AWAY_STATE.parse(JsonOps.INSTANCE, JsonParser.parseString(away)).getOrThrow();
		assertTrue(st.trip().isPresent(), "the trip reads: AwayTrips gives the villager its flags back when it loads");
		assertEquals("hunter", st.trip().get().jobId());
		assertFalse(st.trip().get().prior().invisible() || st.trip().get().prior().noAi() || st.trip().get().prior().invulnerable(),
				"the flags it had before the trip are the vanilla ones");
	}

	@Test
	void retiredIdsAreGoneEverywhere() {
		assertTrue(JobType.byId("hunter").isEmpty());
		assertTrue(BuildingType.byId("hunting_lodge").isEmpty());
		assertTrue(BuildingType.byId("hunting_ground").isEmpty());
		assertTrue(LegacySave.retiredJob("hunter"));
		assertTrue(LegacySave.retiredBuilding("hunting_lodge") && LegacySave.retiredBuilding("hunting_ground"));
		for (JobType j : JobType.values()) assertFalse(LegacySave.retiredJob(j.id()), j.id());
		for (BuildingType t : BuildingType.values()) assertFalse(LegacySave.retiredBuilding(t.id()), t.id());
	}

	/** Packets send these by ordinal: the new values are appended after the old last one, nothing before them moved. */
	@Test
	void ordinalCodedEnumsOnlyGrewAtTheEnd() {
		ActivityKind[] a = ActivityKind.values();
		// #116 appended AT_TAVERN and CHEERFUL after NEEDS_FEED, #52 NO_BOW after them
		assertEquals(ActivityKind.NO_BOW, a[a.length - 1]);
		assertEquals(ActivityKind.NEEDS_FEED.ordinal() + 1, ActivityKind.AT_TAVERN.ordinal());
		assertEquals(ActivityKind.AT_TAVERN.ordinal() + 1, ActivityKind.CHEERFUL.ordinal());
		assertEquals(ActivityKind.CHEERFUL.ordinal() + 1, ActivityKind.NO_BOW.ordinal());
		assertEquals(ActivityKind.NEEDS_CHEST.ordinal() + 1, ActivityKind.NEEDS_FEED.ordinal());
		assertEquals(41, ActivityKind.NEEDS_CHEST.ordinal(), "NEEDS_CHEST keeps its index");
		WorkerStatus[] s = WorkerStatus.values();
		assertEquals(WorkerStatus.NEEDS_FEED, s[s.length - 1]);
		assertEquals(WorkerStatus.NEEDS_CHEST.ordinal() + 1, WorkerStatus.NEEDS_FEED.ordinal());
		assertEquals(17, WorkerStatus.NEEDS_CHEST.ordinal(), "NEEDS_CHEST keeps its index");
		RoomProblem.Kind[] k = RoomProblem.Kind.values();
		assertEquals(RoomProblem.Kind.NOT_ENCLOSED, k[k.length - 1]);
		assertEquals(7, RoomProblem.Kind.SHARED.ordinal());
	}
}
