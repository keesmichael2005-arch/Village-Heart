package dev.villageheart.worker;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.SiteView;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.core.worker.WorkplaceRebind;
import dev.villageheart.economy.Wages;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageSystem;
import dev.villageheart.world.VillageTicker;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerDataHolder;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Keeps the village registry and the villager entities consistent (DESIGN section 12). Every 20 ticks (a {@link VillageSystem}):
 * a worker whose building is gone is rebound onto a free workplace of their job, or left hired and waiting; a worker whose
 * brain is not the worker brain gets it back; a record without its
 * attachment gets it back. Entity events: a villager that loads (queued, handled at the end of the tick, with or without a claim) with the
 * attachment but no record is restored to vanilla; one that loads claiming a reserved job block loses the claim; a dead or converted worker
 * loses its record, and a zombie villager never keeps a mod profession.
 */
public final class WorkerSystem implements VillageSystem {
	public static final WorkerSystem INSTANCE = new WorkerSystem();
	private static final int INTERVAL = 20;

	private final Set<Villager> loaded = new LinkedHashSet<>();
	/** Test hook: villagers made workers without a record (framework tests) are not treated as orphans. */
	private final Set<java.util.UUID> exemptFromOrphanSweep = new java.util.HashSet<>();

	private WorkerSystem() {}

	public static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager v) INSTANCE.loaded.add(v);
		});
		ServerTickEvents.END_SERVER_TICK.register(INSTANCE::processLoaded);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % INTERVAL != 0) return;
			try (var t = VillageTicker.section()) {
				JobSiteReservations.processPending(server);
			}
		});
		LevelUpFeedback.register();
		dev.villageheart.worker.pocket.PocketScreens.register();
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> WorkXp.clear());
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof Villager v && v.level() instanceof ServerLevel level) dev.villageheart.worker.pocket.Pockets.onDeath(level, v);
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Villager v && v.level() instanceof ServerLevel level) {
				dev.villageheart.worker.pocket.Pockets.onDeath(level, v);
				dev.villageheart.worker.smith.SmithJob.dropCarried(level, v);
				dev.villageheart.worker.job.AwayTrips.onDeath(level, v);
				Workers.fireById(level.getServer(), v.getUUID());
			}
		});
		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, context) -> {
			if (previous instanceof Villager v && v.level() instanceof ServerLevel level) {
				dev.villageheart.worker.pocket.Pockets.onDeath(level, v);
				dev.villageheart.worker.smith.SmithJob.dropCarried(level, v);
				dev.villageheart.worker.job.AwayTrips.onDeath(level, v);
				Workers.fireById(level.getServer(), v.getUUID());
			}
			// unconditional on the namespace, no record lookup: the result of a conversion never keeps a mod profession
			if (converted instanceof VillagerDataHolder holder && ModProfessions.isModProfession(holder.getVillagerData().profession())) {
				// level 1 too: the level badge of a worker (M15) must not survive as a vanilla level on the cured villager
				holder.setVillagerData(holder.getVillagerData().withProfession(converted.level().registryAccess(), VillagerProfession.NONE).withLevel(1));
			}
		});
	}

	public static void exemptFromOrphanSweepForTest(java.util.UUID id) { INSTANCE.exemptFromOrphanSweep.add(id); }

	public static void clearOrphanExemptionsForTest() { INSTANCE.exemptFromOrphanSweep.clear(); }

	/** The loaded villager with this UUID in any level, or null. */
	static Villager findLoaded(MinecraftServer server, java.util.UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(id) instanceof Villager v && !v.isRemoved()) return v;
		}
		return null;
	}

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		if (server.getTickCount() % INTERVAL != 0) return;
		dev.villageheart.worker.pocket.Pockets.migrate(server, village);
		JobSiteSource source = Workers.jobSites();
		village = rebind(server, village, source);
		for (WorkerRecord rec : List.copyOf(village.workers())) {
			Villager v = findLoaded(server, rec.villager());
			if (v == null || !(v.level() instanceof ServerLevel level)) continue;
			dev.villageheart.worker.job.WorkerUnstick.rescue(level, v);
			if (!WorkerAttachments.isWorker(v)) {
				// back at the level the registry recorded (M12), not at level 1
				JobType.byId(rec.jobId()).ifPresent(job -> Workers.install(level, v,
						WorkerData.hired(job, rec.building(), rec.jobBlock()).withProgress(rec.level(), 0).withChest(rec.chest().orElse(null))));
			} else {
				Optional<JobType> job = JobType.byId(rec.jobId());
				if (job.isPresent() && !v.getVillagerData().profession().equals(ModProfessions.holder(job.get()))) {
					v.setVillagerData(v.getVillagerData().withProfession(ModProfessions.holder(job.get())));
				}
				// a worker still emptying the pockets of its last job runs the clean-out brain until it is done (#117)
				if (!v.isBaby() && !WorkerBrain.isWorkerBrain(v) && !CleanOut.pending(v)) v.refreshBrain(level);
				WorkXp.pass(level, v, village.tier());
				// the wage bill of a worker that is away reads this mirror (M12); M15's paths write it at once, this repairs a lag or a direct write
				WorkerData now = v.getAttached(WorkerAttachments.WORKER);
				if (now != null && (!now.building().equals(rec.building()) || !now.jobBlock().equals(rec.jobBlock()))) {
					now = now.withWorkplace(rec.building(), rec.jobBlock());
					v.setAttached(WorkerAttachments.WORKER, now);
				}
				if (now != null && now.level() != rec.level()) Wages.mirrorLevel(server, rec.villager(), now.level());
			}
		}
		// #33: every other villager in the claim, unhired or a baby, that is suffocating in a block is moved out as well (a trunk grown round
		// it, a block put where it stood): it died there. One riding something stays put (its seat moves it). The census is one scan, once a
		// second.
		for (Villager v : dev.villageheart.world.VillageCensus.of(server, village)) {
			if (WorkerAttachments.isWorker(v) || v.isPassenger() || !(v.level() instanceof ServerLevel level)) continue;
			dev.villageheart.worker.job.WorkerUnstick.rescueSuffocating(level, v);
		}
	}

	/**
	 * Move workers whose building record is gone onto a free workplace of their own job. A building that is still registered,
	 * including a red one, is left alone. A worker with nowhere to go keeps the old location and stays hired.
	 */
	private static VillageState rebind(MinecraftServer server, VillageState village, JobSiteSource source) {
		Set<HeartLocation> registered = new HashSet<>();
		for (BuildingRecord b : village.buildings()) registered.add(b.marker());
		Map<String, List<SiteView>> sites = new LinkedHashMap<>();
		for (JobType job : JobType.values()) sites.put(job.id(), source.sites(server, job));
		List<WorkerRecord> before = village.workers();
		List<WorkerRecord> next = WorkplaceRebind.apply(before, registered, sites);
		if (next.equals(before)) return village;
		for (int i = 0; i < next.size(); i++) {
			WorkerRecord now = next.get(i), was = before.get(i);
			if (!now.building().equals(was.building()) || !now.jobBlock().equals(was.jobBlock())) {
				VillageHeart.LOG.info("Worker {} moved from {} to {} at {}", now.villager(), was.building(), now.building(), now.jobBlock());
			}
		}
		VillageClaims.data(server).update(s -> s.withWorkers(next));
		return VillageClaims.current(server).orElse(village);
	}

	/** Entities that loaded this tick: orphan workers back to vanilla, vanilla claimants of reserved blocks evicted. */
	private void processLoaded(MinecraftServer server) {
		if (loaded.isEmpty()) return;
		List<Villager> batch = new ArrayList<>(loaded);
		loaded.clear();
		try (var t = VillageTicker.section()) {
			Optional<VillageState> village = VillageClaims.current(server);
			Set<HeartLocation> held = null, desired = null;
			for (Villager v : batch) {
				if (v.isRemoved() || !(v.level() instanceof ServerLevel level)) continue;
				WorkerData data = v.getAttached(WorkerAttachments.WORKER);
				if (data != null) {
					boolean registered = village.flatMap(s -> s.worker(v.getUUID())).isPresent();
					if (!registered && !exemptFromOrphanSweep.contains(v.getUUID())) {
						VillageHeart.LOG.info("Villager {} carried worker data but has no record: back to vanilla", v.getUUID());
						// fired while it was not loaded (#117): it empties its pockets as a loaded one does; a released village has no Storage
						if (village.isPresent()) Workers.handBack(server, v);
						Workers.restoreVanilla(level, v);
					}
					continue;
				}
				if (village.isEmpty()) continue;
				if (!hasJobSiteMemory(v)) continue;
				if (held == null) {
					held = VillageClaims.data(server).reservedJobBlocks();
					desired = new LinkedHashSet<>(Workers.jobSites().reservable(server));
				}
				evictOnLoad(level, v, held, desired);
			}
		}
	}

	private static boolean hasJobSiteMemory(Villager v) {
		return v.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE) || v.getBrain().hasMemoryValue(MemoryModuleType.POTENTIAL_JOB_SITE);
	}

	/**
	 * A returning vanilla villager whose job-site memory names a held or about-to-be-held block loses the claim. If the block is
	 * only desired (not yet held) the villager may own the ticket, so it is released once; if it is held the ticket is ours.
	 */
	private static void evictOnLoad(ServerLevel level, Villager v, Set<HeartLocation> held, Set<HeartLocation> desired) {
		for (MemoryModuleType<GlobalPos> m : List.of(MemoryModuleType.JOB_SITE, MemoryModuleType.POTENTIAL_JOB_SITE)) {
			Optional<GlobalPos> gp = v.getBrain().getMemory(m);
			if (gp.isEmpty()) continue;
			HeartLocation loc = new HeartLocation(gp.get().dimension().identifier().toString(), gp.get().pos().getX(), gp.get().pos().getY(), gp.get().pos().getZ());
			boolean isHeld = held.contains(loc);
			if (!isHeld && !desired.contains(loc)) continue;
			v.getBrain().eraseMemory(m);
			if (!isHeld) {
				ServerLevel target = level.getServer().getLevel(gp.get().dimension());
				if (target != null && target.isLoaded(gp.get().pos())) {
					PoiManager poi = target.getPoiManager();
					if (poi.getType(gp.get().pos()).isPresent()) poi.release(gp.get().pos());
				}
			}
		}
	}
}
