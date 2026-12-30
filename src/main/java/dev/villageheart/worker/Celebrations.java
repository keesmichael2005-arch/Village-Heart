package dev.villageheart.worker;

import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.raid.Celebration;
import dev.villageheart.core.worker.DaySchedule;
import dev.villageheart.raid.VillageBell;
import dev.villageheart.worker.guard.Guards;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * #112: the workers celebrating at the bell after a won raid or a siege that ended ({@link Celebration} has the rules). {@link #start} is
 * called by the raid tracker and the siege when the threat ends, while the sheltering workers are still in their SHELTER activity; it marks
 * those. {@link WorkerBrain#activityFor} then gives them vanilla's CELEBRATE activity, run by {@link CelebrateAtBell}, until the rule
 * says it is over. Runtime only, not saved: a reload in the middle of a celebration sends them back to their day.
 */
public final class Celebrations {
	private static final class Party {
		final long endedAt;
		final BlockPos bell;
		long arrivedAt = Celebration.NOT_YET;
		int jumps;
		int cheers;

		Party(long endedAt, BlockPos bell) {
			this.endedAt = endedAt;
			this.bell = bell;
		}
	}

	private static final Map<UUID, Party> PARTY = new HashMap<>();
	/** The last celebration's counts, kept after it ends, for tests. */
	private static final Map<UUID, int[]> COUNTS = new HashMap<>();

	private Celebrations() {}

	public static void register() {
		// a celebration's firework bursts beside the villagers: it must not hurt anyone (a hurt villager panics and stays out of its work)
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(source.is(net.minecraft.world.damagesource.DamageTypes.FIREWORKS) && source.getEntity() instanceof Villager));
		ServerLifecycleEvents.SERVER_STARTING.register(server -> clear());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
	}

	private static void clear() {
		PARTY.clear();
		COUNTS.clear();
	}

	public static void clearForTests() { clear(); }

	/** A threat ended with the village standing: every loaded hired worker of the village that is sheltering now celebrates. */
	public static void start(MinecraftServer server, ServerLevel level, VillageState village, long now) {
		BlockPos bell = VillageBell.find(level, village).orElse(null);
		for (WorkerRecord w : village.workers()) {
			Villager v = Workers.findLoaded(server, w.villager()).orElse(null);
			if (v == null || v.level() != level || !v.isAlive()) continue;
			if (!Celebration.joins(v.getBrain().isActive(WorkerBrain.SHELTER), Guards.isGuard(v))) continue;
			PARTY.put(v.getUUID(), new Party(now, bell));
			COUNTS.remove(v.getUUID());
		}
		// #118: the unhired villagers that sheltered celebrate too
		for (Villager v : dev.villageheart.worker.shelter.UnhiredShelter.shelteringNow()) {
			if (v.level() != level || !v.isAlive() || !v.getBrain().isActive(WorkerBrain.SHELTER)) continue;
			PARTY.put(v.getUUID(), new Party(now, bell));
			COUNTS.remove(v.getUUID());
		}
	}

	/** True while this worker celebrates. A celebration the rule ends (time up, a new threat, bedtime) is forgotten for good. */
	public static boolean celebrating(Villager v, ServerLevel level, boolean underAttack) {
		return celebrating(v, level, underAttack, DaySchedule.phaseAt(level.getDayTime()));
	}

	/** As above with the villager's own part of the day (a worker's evening at the tavern is not its walk home, #116). */
	public static boolean celebrating(Villager v, ServerLevel level, boolean underAttack, dev.villageheart.core.worker.DayPhase phase) {
		if (PARTY.isEmpty()) return false;
		Party p = PARTY.get(v.getUUID());
		if (p == null) return false;
		boolean on = Celebration.goesOn(p.endedAt, p.arrivedAt, level.getGameTime(), underAttack, phase, v.isSleeping());
		if (!on) PARTY.remove(v.getUUID());
		return on;
	}

	/** True while anybody celebrates. */
	public static boolean any() { return !PARTY.isEmpty(); }

	/** True while this villager has a celebration. */
	public static boolean marked(Villager v) { return PARTY.containsKey(v.getUUID()); }

	/** The bell this worker celebrates at, if the village has one. */
	static Optional<BlockPos> bell(Villager v) {
		Party p = PARTY.get(v.getUUID());
		return p == null ? Optional.empty() : Optional.ofNullable(p.bell);
	}

	static boolean arrived(Villager v) {
		Party p = PARTY.get(v.getUUID());
		return p != null && p.arrivedAt != Celebration.NOT_YET;
	}

	/** The worker reached the bell: its {@code CELEBRATE_TICKS} start now. */
	static void arrive(Villager v, long now) {
		Party p = PARTY.get(v.getUUID());
		if (p != null && p.arrivedAt == Celebration.NOT_YET) p.arrivedAt = now;
	}

	static void jumped(Villager v) { COUNTS.computeIfAbsent(v.getUUID(), k -> new int[2])[0]++; }

	static void cheered(Villager v) { COUNTS.computeIfAbsent(v.getUUID(), k -> new int[2])[1]++; }

	/** Jumps and cheers this worker made in its last celebration (tests read them). */
	public static int jumps(Villager v) { return COUNTS.getOrDefault(v.getUUID(), new int[2])[0]; }

	public static int cheers(Villager v) { return COUNTS.getOrDefault(v.getUUID(), new int[2])[1]; }
}
