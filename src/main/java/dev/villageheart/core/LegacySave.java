package dev.villageheart.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Ids that old saves may still name but the game no longer has (#61: the Rancher took the Hunter's place). Jobs and buildings are saved
 * by id, never by ordinal, so retiring one shifts nothing: what names a retired id is dropped when the village loads, with one WARN.
 *
 * <ul>
 *   <li>A hired Hunter's record goes: the villager stays in the village, jobless, and can be hired as a Rancher. Its worker data fails
 *   to read (an unknown job), so it is an ordinary villager when its entity loads; a Hunter that was away on a trip (hidden: Invisible,
 *   Invulnerable, Silent, NoAI) comes back up at the spot it left from ({@code AwayTrips}).</li>
 *   <li>Hunting Lodge and Hunting Flag records go. Their marker blocks load as air (unknown blocks); the fletching tables stay as plain
 *   vanilla blocks.</li>
 * </ul>
 */
public final class LegacySave {
	private LegacySave() {}

	public static final Set<String> RETIRED_JOBS = Set.of("hunter");
	public static final Set<String> RETIRED_BUILDINGS = Set.of("hunting_lodge", "hunting_ground");

	public static boolean retiredJob(String jobId) { return RETIRED_JOBS.contains(jobId); }

	public static boolean retiredBuilding(String typeId) { return RETIRED_BUILDINGS.contains(typeId); }

	/** The worker records that still name a job the game has (a retired job's records are dropped). */
	public static List<WorkerRecord> workers(List<WorkerRecord> in) {
		List<WorkerRecord> out = new ArrayList<>(in.size());
		for (WorkerRecord w : in) if (!retiredJob(w.jobId())) out.add(w);
		return out;
	}

	/** The building records that still name a building the game has. */
	public static List<BuildingRecord> buildings(List<BuildingRecord> in) {
		List<BuildingRecord> out = new ArrayList<>(in.size());
		for (BuildingRecord b : in) if (!retiredBuilding(b.typeId())) out.add(b);
		return out;
	}
}
