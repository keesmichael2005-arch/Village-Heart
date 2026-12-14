package dev.villageheart.sim;

import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.sim.BlockingContacts;
import dev.villageheart.core.sim.SimClock;
import dev.villageheart.core.sim.WalkLog;
import dev.villageheart.core.sim.WalkLog.Pos;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.walk.WalkLogger;
import dev.villageheart.world.VillageClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The walk log's sim-side lines (#77, {@link WalkLog}): every {@link #TRACK_TICKS} ticks each loaded hired villager's position, walk mode,
 * goal and whether it is in water; at day time 13000 and 18000 every hired villager not asleep in its bed. Also ends the walks nobody ticks
 * any more ({@link WalkLogger#sweep}) and flushes the file. Every tick it also counts blocking contacts between hired walkers
 * ({@link BlockingContacts}).
 */
final class SimWalkWatch {
	static final int TRACK_TICKS = 20;
	static final long[] NIGHT_CHECKS = {13000, 18000};

	private final MinecraftServer server;
	private final ServerLevel level;
	private final long g0;
	private long lastDayTime = -1;
	private final BlockingContacts contacts = new BlockingContacts();

	SimWalkWatch(MinecraftServer server, ServerLevel level, long g0) {
		this.server = server;
		this.level = level;
		this.g0 = g0;
	}

	void tick(long now) {
		long dayTime = level.getDayTime() % SimClock.DAY_TICKS;
		if (lastDayTime >= 0 && lastDayTime != dayTime) {
			for (long check : NIGHT_CHECKS) {
				// crossed (the clock may jump when the day time is set, so a passed check counts once)
				boolean crossed = lastDayTime < dayTime ? lastDayTime < check && check <= dayTime : lastDayTime < check || check <= dayTime;
				if (crossed) nightCheck(now, check);
			}
		}
		lastDayTime = dayTime;
		var village = VillageClaims.current(server);
		countContacts(now, village);
		if (now % TRACK_TICKS != 0) return;
		if (village.isPresent()) {
			for (WorkerRecord w : village.get().workers()) {
				Villager v = Workers.findLoaded(server, w.villager()).orElse(null);
				if (v == null || v.level() != level) continue;
				WalkLogger.Session s = WalkLogger.current(v.getUUID(), now, TRACK_TICKS);
				String mode;
				BlockPos goal;
				String purpose;
				String route = s == null ? null : s.route();
				if (s != null) {
					mode = s.mode();
					goal = s.goal();
					purpose = s.purpose();
				} else if (!v.getNavigation().isDone()) {
					mode = "VANILLA"; // the vanilla brain walks it (a stroll, a vanilla go-home, a meeting)
					goal = v.getNavigation().getTargetPos();
					purpose = null;
				} else {
					mode = v.isSleeping() ? "ASLEEP" : "IDLE";
					goal = null;
					purpose = null;
				}
				WalkLogger.write(WalkLog.track(now, v.getUUID().toString(), w.jobId(), pos(v.blockPosition()), mode, pos(goal), purpose, v.isInWater(), route));
			}
		}
		WalkLogger.sweep(now);
	}

	/** Every loaded hired villager of this level this tick; walking means a walk of ours ticked it this tick or the one before. */
	private void countContacts(long now, java.util.Optional<dev.villageheart.core.VillageState> village) {
		if (village.isEmpty()) return;
		java.util.List<BlockingContacts.Walker> ws = new java.util.ArrayList<>();
		for (WorkerRecord w : village.get().workers()) {
			Villager v = Workers.findLoaded(server, w.villager()).orElse(null);
			if (v == null || v.level() != level) continue;
			boolean walking = WalkLogger.current(v.getUUID(), now, 1) != null;
			ws.add(new BlockingContacts.Walker(v.getUUID().toString(), v.getX(), v.getY(), v.getZ(), walking));
		}
		for (BlockingContacts.Contact c : contacts.tick(now, ws)) {
			WalkLogger.write(WalkLog.contact(now, c.a(), c.b(), new Pos((int) Math.floor(c.x()), (int) Math.floor(c.y()), (int) Math.floor(c.z()))));
		}
	}

	private void nightCheck(long now, long dayTime) {
		var village = VillageClaims.current(server);
		if (village.isEmpty()) return;
		int day = (int) Math.max(1, (now - g0) / SimClock.DAY_TICKS + 1);
		int loaded = 0, asleep = 0;
		for (WorkerRecord w : village.get().workers()) {
			Villager v = Workers.findLoaded(server, w.villager()).orElse(null);
			if (v == null) continue;
			loaded++;
			if (v.isSleeping()) {
				asleep++;
				continue;
			}
			BlockPos bed = dev.villageheart.needs.Housing.home(v).map(g -> g.pos()).orElse(null);
			WalkLogger.Session s = WalkLogger.current(v.getUUID(), now, 40);
			WalkLogger.write(WalkLog.night(now, day, dayTime, v.getUUID().toString(), w.jobId(), pos(v.blockPosition()), pos(bed),
					s == null ? null : pos(s.goal()), s == null ? null : s.purpose()));
		}
		WalkLogger.write(WalkLog.nightCheck(now, day, dayTime, village.get().workers().size(), loaded, asleep));
		WalkLogger.flush();
	}

	private static Pos pos(BlockPos p) { return p == null ? null : new Pos(p.getX(), p.getY(), p.getZ()); }
}
