package dev.villageheart.market;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.market.CaravanState;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkerStatuses;
import dev.villageheart.worker.job.WorkstationStand;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * The merchant in work hours (caravans #91). At home it stands at its stall (the caravan's chest work is done by {@link Caravans}). On
 * departure day, while it is on the caravan's leaving list, it walks out: through the gate nearest the Market when the village has gates
 * (the village walker), then in hops toward the leaving spot past the claim edge. {@link Caravans} takes it out of the world at the spot or
 * when its time is up. Transient state only.
 */
public final class MerchantJob {
	private static final Map<UUID, State> STATES = new HashMap<>();
	private static final int HOP = 16;

	private MerchantJob() {}

	private static final class State {
		final WalkTo walk = new WalkTo();
		boolean throughGate;
		boolean gateDone;
		long nextHop;
		int awayTicks;
	}

	public static void forget(UUID villager) { STATES.remove(villager); }

	static void clearAll() { STATES.clear(); }

	private static State state(UUID id) { return STATES.computeIfAbsent(id, k -> new State()); }

	static Optional<BlockPos> stallIn(ServerLevel level, WorkerData data) {
		HeartLocation b = data.jobBlock();
		if (!b.dimension().equals(level.dimension().identifier().toString())) return Optional.empty();
		return Optional.of(new BlockPos(b.x(), b.y(), b.z()));
	}

	public static void tick(ServerLevel level, Villager v, long now) {
		WorkerData data = v.getAttached(WorkerAttachments.WORKER);
		if (data == null) return;
		if (Caravans.isLeaving(level.getServer(), v.getUUID())) {
			leave(level, v, now);
			return;
		}
		Optional<BlockPos> stall = stallIn(level, data);
		if (stall.isEmpty()) return;
		State s = state(v.getUUID());
		double dist = v.position().distanceTo(Vec3.atBottomCenterOf(stall.get()));
		if (dist > Balance.JOB_BLOCK_REACH && !WorkstationStand.at(v, stall.get())) {
			if (++s.awayTicks == Balance.MERCHANT_STALL_PATIENCE) {
				VillageHeart.LOG.info("Merchant {} cannot reach its stall at {}: it is at {}", v.getUUID(), stall.get().toShortString(), v.position());
			}
			if (s.awayTicks >= Balance.MERCHANT_STALL_PATIENCE) WorkerStatuses.set(v.getUUID(), WorkerStatus.SITE_UNREACHABLE);
			return;
		}
		s.awayTicks = 0;
		if (WorkerStatuses.get(v.getUUID()) == WorkerStatus.SITE_UNREACHABLE) WorkerStatuses.set(v.getUUID(), null);
	}

	/** One tick of the walk out. */
	static void leave(ServerLevel level, Villager v, long now) {
		CaravanState cs = Caravans.state(level.getServer());
		if (cs.trip().isEmpty()) return;
		State s = state(v.getUUID());
		Workers.holdForCaravan(v, true);
		WorkerStatuses.set(v.getUUID(), null);
		HeartLocation spotLoc = cs.trip().get().spot();
		BlockPos spot = new BlockPos(spotLoc.x(), spotLoc.y(), spotLoc.z());
		if (!s.gateDone) {
			HeartLocation gate = dev.villageheart.world.VillageClaims.current(level.getServer()).map(vs -> {
				for (var d : vs.defences()) if (d.blueprintId().contains("gate")) return Caravans.exitOf(level.getServer(), vs);
				return null;
			}).orElse(null);
			if (gate == null) {
				s.gateDone = true;
			} else {
				if (!s.walk.active()) s.walk.begin(new BlockPos(gate.x(), gate.y(), gate.z()), 3.0, now).purpose("caravan");
				WalkTo.State st = s.walk.tick(v, now);
				if (st == WalkTo.State.WALKING) return;
				s.walk.release(v);
				s.gateDone = true;
			}
		}
		if (now < s.nextHop) return;
		s.nextHop = now + 40;
		Vec3 at = v.position();
		double dx = spot.getX() + 0.5 - at.x, dz = spot.getZ() + 0.5 - at.z;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1e-3) return;
		double step = Math.min(HOP, len);
		int tx = (int) Math.floor(at.x + dx / len * step), tz = (int) Math.floor(at.z + dz / len * step);
		int ty = level.getChunkSource().getChunkNow(tx >> 4, tz >> 4) != null
				? level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz) : v.getBlockY();
		v.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new BlockPos(tx, ty, tz), 0.6F, 1));
	}

	static void stop(Villager v) {
		WorkerStatus st = WorkerStatuses.get(v.getUUID());
		if (st != null && st != WorkerStatus.STORAGE_FULL) WorkerStatuses.set(v.getUUID(), null);
		State s = STATES.get(v.getUUID());
		if (s != null) s.awayTicks = 0;
	}
}
