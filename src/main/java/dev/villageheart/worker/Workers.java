package dev.villageheart.worker;

import dev.villageheart.core.ClaimGeometry;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.job.XpChange;
import dev.villageheart.core.worker.HireDecision;
import dev.villageheart.core.worker.HireRefusal;
import dev.villageheart.core.worker.JobSlots;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.world.VillageClaims;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** Server-thread operations on workers. The registry-aware hire / fire API (with slot checks) is built on these two primitives. */
public final class Workers {
	private static JobSiteSource jobSites = JobSiteSource.DEFAULT;

	private Workers() {}

	/** The building registry seam (M5), or the fixed source a GameTest installed. */
	public static JobSiteSource jobSites() { return jobSites; }

	/** Test hook: swap the source; pass the previous one (or {@code JobSiteSource.DEFAULT}) back to restore. */
	public static JobSiteSource setJobSiteSourceForTest(JobSiteSource source) {
		JobSiteSource previous = jobSites;
		jobSites = source == null ? JobSiteSource.DEFAULT : source;
		return previous;
	}

	/** The loaded level named by a stored location, or null. Never loads anything. */
	public static ServerLevel levelOf(MinecraftServer server, HeartLocation loc) {
		return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(loc.dimension())));
	}

	/**
	 * Adds XP to a worker (M15): the level follows the XP within the village tier's cap (XP beyond the cap is banked), the vanilla level
	 * badge follows the level, and {@link WorkerLevels} listeners hear a level-up or a capped notice. Empty for a non-worker or with no
	 * village; {@code amount} 0 changes nothing. Server thread only. Jobs call {@link WorkXp#award} instead.
	 */
	public static Optional<XpChange> addXp(Villager villager, int amount) { return WorkXp.addXp(villager, amount); }

	/** Sets the level of a worker (XP unchanged) and its badge; no listeners. For tests and admin writes: levels are earned through {@link #addXp}. */
	public static void setLevel(MinecraftServer server, Villager villager, int level) { WorkXp.setLevel(villager, level); }


	/**
	 * Hires {@code entity} (a command can name anything) for {@code job}. Refusals in order: no village, not a villager (or dead),
	 * baby, nitwit, outside the claim sphere, then {@link JobSlots#decide} (already employed, tier, preferred building, no free slot).
	 * On success the record is appended (hiring order) and the villager becomes a worker (see {@link #install}). Server thread only.
	 */
	/** Test seam: lets the tests that are not about the night rule hire a guard whatever the clock says (moving the clock back and forth upsets the villagers). */
	public static boolean nightGuardHireForTests;

	public static HireResult hire(ServerLevel level, Entity entity, JobType job, Optional<HeartLocation> preferredBuilding) {
		MinecraftServer server = level.getServer();
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return new HireResult.Refused(HireRefusal.NO_VILLAGE);
		if (!(entity instanceof Villager villager) || !villager.isAlive()) return new HireResult.Refused(HireRefusal.NOT_A_VILLAGER);
		if (villager.isBaby()) return new HireResult.Refused(HireRefusal.NOT_ADULT);
		if (villager.getVillagerData().profession().is(VillagerProfession.NITWIT)) return new HireResult.Refused(HireRefusal.NITWIT);
		VillageState v = village.get();
		if (!ClaimGeometry.inClaim(v.heart(), VillageClaims.locate(level, villager.blockPosition()))) {
			return new HireResult.Refused(HireRefusal.OUTSIDE_CLAIM);
		}
		// a guard is hired by day: one that fell at night is replaced the next morning (M18 r3)
		if (job == JobType.GUARD && !nightGuardHireForTests && !dev.villageheart.core.guard.GuardTraining.mayHire(level.getDayTime())) return new HireResult.Refused(HireRefusal.GUARD_AT_NIGHT);
		HireDecision decision = JobSlots.decide(jobSites.sites(server, job), v.workers(), v.tier(), villager.getUUID(), job, preferredBuilding);
		if (decision instanceof HireDecision.Refused r) return new HireResult.Refused(r.reason());
		HireDecision.Hired hired = (HireDecision.Hired) decision;
		Optional<HeartLocation> chest = dev.villageheart.worker.pocket.Pockets.nearestFree(server, hired.site().building(), hired.jobBlock(), v.workers());
		if (chest.isEmpty()) return new HireResult.Refused(HireRefusal.NO_FREE_CHEST); // a free job block but no chest of its own (#88)
		WorkerData data = WorkerData.hired(job, hired.site().building(), hired.jobBlock()).withChest(chest.get());
		WorkerRecord record = new WorkerRecord(villager.getUUID(), job.id(), data.building(), data.jobBlock()).withChest(chest.get());
		VillageClaims.data(server).update(s -> s.withWorker(record));
		// the first day is paid at once or the worker strikes from its first tick (M12), so the needs below already know
		dev.villageheart.economy.Wages.onHired(server, record);
		// a hungry villager stays hungry when hired, and an unhoused one starts unhoused (M11)
		data = data.withNeeds(dev.villageheart.needs.NeedsSystem.needsFor(server, v, villager, data, record));
		install(level, villager, data);
		dev.villageheart.people.PeopleBook.tell(villager, dev.villageheart.core.people.StoryKind.HIRED, job.id()); // #132
		return new HireResult.Hired(record);
	}

	/**
	 * Moves a worker to another building of its own job (#132): the record and the attachment get the new workplace (job, level, XP and pay
	 * stay), a free chest of the new building becomes its own, and the job's runtime state at the old building is forgotten. Its tool and
	 * pockets stay with it. Empty when moved, else why not.
	 */
	public static Optional<dev.villageheart.core.worker.MoveRefusal> move(ServerLevel level, java.util.UUID villager, HeartLocation building) {
		MinecraftServer server = level.getServer();
		Optional<VillageState> village = VillageClaims.current(server);
		Optional<WorkerRecord> rec = village.flatMap(v -> v.worker(villager));
		if (rec.isEmpty()) return Optional.of(dev.villageheart.core.worker.MoveRefusal.NOT_A_WORKER);
		Optional<JobType> job = JobType.byId(rec.get().jobId());
		if (job.isEmpty()) return Optional.of(dev.villageheart.core.worker.MoveRefusal.NOT_A_WORKER);
		var decision = JobSlots.move(jobSites.sites(server, job.get()), village.get().workers(), villager, building);
		if (decision instanceof dev.villageheart.core.worker.MoveDecision.Refused r) return Optional.of(r.reason());
		var moved = (dev.villageheart.core.worker.MoveDecision.Moved) decision;
		java.util.List<WorkerRecord> others = new java.util.ArrayList<>();
		for (WorkerRecord w : village.get().workers()) if (!w.villager().equals(villager)) others.add(w);
		Optional<HeartLocation> chest = dev.villageheart.worker.pocket.Pockets.nearestFree(server, moved.site().building(), moved.jobBlock(), others);
		if (chest.isEmpty()) return Optional.of(dev.villageheart.core.worker.MoveRefusal.NO_FREE_CHEST);
		WorkerRecord next = rec.get().withPlace(moved.site().building(), moved.jobBlock()).withChest(chest.get());
		Villager v = findLoaded(server, villager).orElse(null);
		forgetJobState(server, villager, v);
		// in place: the hiring order stays
		VillageClaims.data(server).update(s -> {
			java.util.List<WorkerRecord> list = new java.util.ArrayList<>(s.workers());
			list.replaceAll(w -> w.villager().equals(villager) ? next : w);
			return s.withWorkers(list);
		});
		if (v != null) {
			WorkerData d = v.getAttached(WorkerAttachments.WORKER);
			if (d != null) v.setAttached(WorkerAttachments.WORKER, d.withWorkplace(next.building(), next.jobBlock()).withChest(chest.get()));
			String type = village.get().building(building).map(dev.villageheart.core.BuildingRecord::typeId).orElse("");
			dev.villageheart.people.PeopleBook.tell(v, dev.villageheart.core.people.StoryKind.MOVED, type);
		}
		return Optional.empty();
	}

	/** The job's runtime state of a worker (its claims at its building) is let go: before a move (#132). */
	private static void forgetJobState(MinecraftServer server, java.util.UUID id, @org.jetbrains.annotations.Nullable Villager v) {
		dev.villageheart.worker.job.WorkerStatuses.clear(id);
		dev.villageheart.worker.lumber.LumberJob.forget(server, id);
		dev.villageheart.worker.farm.FarmJob.forget(server, id);
		dev.villageheart.worker.mine.MinerJob.forget(id);
		dev.villageheart.worker.ranch.RancherJob.forget(id);
		dev.villageheart.worker.cook.CookJob.forget(server, id);
		dev.villageheart.worker.gear.SelfCraftJob.forget(server, id);
	}

	/**
	 * Fires a loaded worker: record and attachment removed, vanilla brain back. Its tool goes back into its own chest, and a villager that still
	 * carries anything walks to Storage and empties its pockets first ({@link CleanOut}, #117). False when it was neither registered nor attached.
	 */
	public static boolean fire(ServerLevel level, Villager villager) {
		MinecraftServer server = level.getServer();
		Optional<WorkerRecord> was = VillageClaims.current(server).flatMap(v -> v.worker(villager.getUUID()));
		boolean registered = was.isPresent();
		if (registered) VillageClaims.data(server).update(s -> s.withoutWorker(villager.getUUID()));
		if (registered && villager.isAlive()) dev.villageheart.people.PeopleBook.tell(villager, dev.villageheart.core.people.StoryKind.FIRED, was.get().jobId()); // #132
		boolean attached = WorkerAttachments.isWorker(villager);
		dev.villageheart.worker.job.WorkerStatuses.clear(villager.getUUID());
		WorkXp.forget(villager.getUUID());
		dev.villageheart.worker.lumber.LumberJob.forget(server, villager.getUUID());
		dev.villageheart.build.BuildJobs.onWorkerRemoved(server, villager.getUUID(), villager);
		dev.villageheart.worker.farm.FarmJob.forget(server, villager.getUUID());
		dev.villageheart.worker.mine.MinerJob.forget(villager.getUUID());
		dev.villageheart.worker.ranch.RancherJob.forget(villager.getUUID());
		dev.villageheart.market.MerchantJob.forget(villager.getUUID());
		dev.villageheart.worker.cook.CookJob.forget(server, villager.getUUID());
		dev.villageheart.worker.smith.SmithJob.handIn(level, villager);
		dev.villageheart.worker.smith.SmithJob.forget(server, villager.getUUID());
		dev.villageheart.worker.gear.SelfCraftJob.forget(server, villager.getUUID());
		if (attached || registered) {
			handBack(server, villager);
			restoreVanilla(level, villager);
		}
		return attached || registered;
	}

	/**
	 * A worker leaving its job by the player's hand (#117): the tool goes back into its own chest (while the attachment still names it; a full
	 * chest leaves it in the pocket), and a villager that still carries anything is marked to empty its pockets at Storage. Call before
	 * {@link #restoreVanilla}, whose brain rebuild then installs the clean-out brain.
	 */
	static void handBack(MinecraftServer server, Villager villager) {
		dev.villageheart.worker.pocket.Pockets.returnTool(server, villager);
		CleanOut.markIfCarrying(villager);
	}

	/** The loaded villager with this UUID in any level, or empty. Never loads anything. */
	public static Optional<Villager> findLoaded(MinecraftServer server, UUID id) {
		return Optional.ofNullable(WorkerSystem.findLoaded(server, id));
	}

	/** Fires the worker of {@code record}, loaded or not. */
	static void fireRecord(MinecraftServer server, WorkerRecord record) {
		Villager v = WorkerSystem.findLoaded(server, record.villager());
		if (v != null && v.level() instanceof ServerLevel level) fire(level, v);
		else fireById(server, record.villager());
	}

	/** After the village was released: every worker that is loaded goes back to vanilla (unloaded ones are restored when they load). */
	public static void restoreAfterRelease(MinecraftServer server, java.util.List<WorkerRecord> workers) {
		for (WorkerRecord w : workers) {
			Villager v = WorkerSystem.findLoaded(server, w.villager());
			if (v != null && v.level() instanceof ServerLevel level) restoreVanilla(level, v);
		}
	}

	/** Villager -> game time the running trip last ticked. */
	private static final java.util.Map<Villager, Long> TRIPS = new WeakHashMap<>();
	/** A trip ticks every game tick; a flag older than this belongs to a behaviour that was dropped without its stop (a brain rebuilt mid-trip). */
	private static final long TRIP_STALE_TICKS = 100;

	/**
	 * True while a deposit trip runs for this worker: nothing else may take its walk target, and no second trip may start. The flag carries the
	 * time of the trip's last tick: when the brain is rebuilt during a trip the behaviour never stops, and a flag that stayed set would keep the
	 * worker out of work for good (no job ticks while a trip "runs"), silently.
	 */
	public static boolean tripRunning(Villager v) {
		Long at = TRIPS.get(v);
		if (at == null) return false;
		if (v.level().getGameTime() - at > TRIP_STALE_TICKS) {
			TRIPS.remove(v);
			dev.villageheart.VillageHeart.LOG.warn("[trip] stale trip flag cleared for worker {} (no trip tick for {} ticks)", v.getUUID(), v.level().getGameTime() - at);
			return false;
		}
		return true;
	}

	/** A trip flag with no trip behind it, as a dropped behaviour leaves it (tests). */
	public static void markTripRunningForTest(Villager v) { setTripRunning(v, true); }

	/** The caravan owns this villager's walk while it leaves (#91): its job block does not call it back. Refreshed every tick it walks. */
	public static void holdForCaravan(Villager v, boolean hold) { setTripRunning(v, hold); }

	static void setTripRunning(Villager v, boolean running) {
		if (running) TRIPS.put(v, v.level().getGameTime()); else TRIPS.remove(v);
	}
	private static final Map<UUID, WorkerStatus> TRIP_STATUS = new HashMap<>();

	/** Transient result of the worker's last deposit trip (null clears it). Not saved. */
	static void setTripStatus(UUID villager, WorkerStatus status) {
		if (status == null) TRIP_STATUS.remove(villager); else TRIP_STATUS.put(villager, status);
	}

	/** The result of the worker's last deposit trip (STORAGE_FULL, STORAGE_UNREACHABLE) or null. */
	public static WorkerStatus tripStatus(UUID villager) { return TRIP_STATUS.get(villager); }

	public static WorkerStatus status(MinecraftServer server, WorkerRecord record) {
		WorkerStatus trip = TRIP_STATUS.get(record.villager());
		WorkerStatus slot = slotStatus(server, record);
		if (slot != WorkerStatus.OK) return slot;
		if (dev.villageheart.worker.pocket.Pockets.chestMissing(server, record)
				|| dev.villageheart.worker.pocket.Pockets.waitingOnChest(server, record)) return WorkerStatus.NEEDS_CHEST;
		if (dev.villageheart.economy.Wages.onStrike(server, record.villager())
				&& dev.villageheart.core.worker.JobType.byId(record.jobId()).map(dev.villageheart.core.economy.StrikeRules::mayStrike).orElse(true)) return WorkerStatus.ON_STRIKE;
		if (tooHungry(server, record)) return WorkerStatus.TOO_HUNGRY;
		if (trip != null) return trip;
		WorkerStatus job = dev.villageheart.worker.job.WorkerStatuses.get(record.villager());
		return job == null ? WorkerStatus.OK : job;
	}

	/** Two missed dinners: the worker stops working until it has eaten (M11). Read from the loaded worker's needs. */
	private static boolean tooHungry(MinecraftServer server, WorkerRecord record) {
		Villager v = WorkerSystem.findLoaded(server, record.villager());
		if (v == null) return false;
		WorkerData d = v.getAttached(WorkerAttachments.WORKER);
		return d != null && d.needs().hungryDays() >= 2;
	}

	/**
	 * During the work day, a worker with no valid workplace and an unpaid striker wander inside the claim instead of working.
	 * A guard wanders only while off duty and awake.
	 */
	public static boolean shouldWander(net.minecraft.server.level.ServerLevel level, Villager villager) {
		MinecraftServer server = level.getServer();
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return false;
		Optional<WorkerRecord> rec = village.get().worker(villager.getUUID());
		if (rec.isEmpty()) return false;
		boolean workplaceValid = slotStatus(server, rec.get()) == WorkerStatus.OK;
		boolean strike = dev.villageheart.economy.Wages.onStrike(server, rec.get().villager())
				&& JobType.byId(rec.get().jobId()).map(dev.villageheart.core.economy.StrikeRules::mayStrike).orElse(true);
		if (dev.villageheart.worker.guard.Guards.isGuard(villager)) {
			boolean offAndAwake = dev.villageheart.worker.guard.Guards.phaseOf(villager, level) == dev.villageheart.core.guard.GuardPhase.OFF;
			return dev.villageheart.core.worker.ClaimWander.guard(offAndAwake, workplaceValid, strike);
		}
		return dev.villageheart.core.worker.ClaimWander.duringWork(
				dev.villageheart.core.worker.DaySchedule.phaseAt(level.getDayTime()), workplaceValid, strike);
	}

	private static WorkerStatus slotStatus(MinecraftServer server, WorkerRecord record) {
		Optional<JobType> job = JobType.byId(record.jobId());
		Optional<VillageState> village = VillageClaims.current(server);
		if (job.isEmpty() || village.isEmpty()) return WorkerStatus.WORKPLACE_INVALID;
		return JobSlots.holdsSlot(jobSites.sites(server, job.get()), village.get().workers(), record)
				? WorkerStatus.OK : WorkerStatus.WORKPLACE_INVALID;
	}

	/** Fires a worker that may be unloaded: only the record can be removed now (the attachment is cleaned when it loads). */
	public static boolean fireById(MinecraftServer server, UUID villager) {
		if (VillageClaims.current(server).flatMap(v -> v.worker(villager)).isEmpty()) return false;
		VillageClaims.data(server).update(s -> s.withoutWorker(villager));
		dev.villageheart.worker.job.WorkerStatuses.clear(villager);
		WorkXp.forget(villager);
		dev.villageheart.worker.lumber.LumberJob.forget(server, villager);
		dev.villageheart.build.BuildJobs.onWorkerRemoved(server, villager, null);
		dev.villageheart.worker.farm.FarmJob.forget(server, villager);
		dev.villageheart.worker.mine.MinerJob.forget(villager);
		dev.villageheart.worker.ranch.RancherJob.forget(villager);
		dev.villageheart.market.MerchantJob.forget(villager);
		dev.villageheart.worker.cook.CookJob.forget(server, villager);
		dev.villageheart.worker.smith.SmithJob.forget(server, villager);
		dev.villageheart.worker.gear.SelfCraftJob.forget(server, villager);
		return true;
	}

	/**
	 * Turns {@code villager} into a worker with {@code data}: drops its job-site claims (while the old profession is still set, because
	 * the POI release predicate uses it), takes the mod profession (which clears trades), and rebuilds the brain (the mixin installs the
	 * worker brain). Does not touch the village registry.
	 */
	public static void install(ServerLevel level, Villager villager, WorkerData data) {
		villager.releasePoi(MemoryModuleType.JOB_SITE);
		villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
		if (villager.isTrading()) villager.setTradingPlayer(null);
		villager.setAttached(WorkerAttachments.WORKER, data);
		dev.villageheart.worker.job.WorkerStatuses.clear(villager.getUUID());
		villager.setVillagerData(villager.getVillagerData().withProfession(ModProfessions.holder(data.job())).withLevel(Math.max(1, data.level())));
		villager.setVillagerXp(0);
		villager.refreshBrain(level);
		if (data.job() == JobType.GUARD) dev.villageheart.worker.guard.Guards.onHired(level, villager);
	}

	/** Turns a worker back into an ordinary unemployed vanilla villager (no profession, no attachment, vanilla brain). */
	public static void restoreVanilla(ServerLevel level, Villager villager) {
		dev.villageheart.worker.job.AwayTrips.release(level, villager); // a hidden miner comes up first (M16)
		if (dev.villageheart.worker.guard.Guards.isGuard(villager)) dev.villageheart.worker.guard.Guards.strip(level, villager);
		villager.removeAttached(WorkerAttachments.WORKER);
		villager.setVillagerData(villager.getVillagerData()
				.withProfession(level.registryAccess(), VillagerProfession.NONE).withLevel(1));
		villager.setVillagerXp(0);
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
		villager.refreshBrain(level);
	}
}
