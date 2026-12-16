package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.walk.MeetingSpots;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.walk.WalkMaps;
import dev.villageheart.worker.job.WorkstationStand;
import dev.villageheart.world.VillageTicker;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The meeting: walk to this villager's own spot round the bell and stay there (#79 phase 3: {@link MeetingSpots}, given out by the order of
 * the village's workers, so the meeting does not push and shove for one cell beside the bell). Without a walk map round the bell yet, the
 * first open side of the bell, as before. A deposit trip owns the walk while it runs, and a villager who is already asleep is not in this
 * activity.
 */
public final class MeetAtBell extends Behavior<Villager> {
	private final WalkTo walk = new WalkTo();
	/** This villager's spot, worked out again every {@link #SPOT_TICKS} (the map round the bell may change). */
	private BlockPos spot;
	private BlockPos spotBell;
	private long spotAt = Long.MIN_VALUE;
	private static final int SPOT_TICKS = 200;

	MeetAtBell() {
		super(ImmutableMap.of(), 20 * 60 * 10);
	}

	private static Optional<BlockPos> bell(ServerLevel level, Villager villager) {
		Optional<GlobalPos> mem = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
		if (mem.isEmpty() || !mem.get().dimension().equals(level.dimension())) return Optional.empty();
		return Optional.of(mem.get().pos());
	}

	/** This villager's spot at the meeting: its own cell round the bell, else the first open side of the bell (or the bell itself). */
	private BlockPos spot(ServerLevel level, Villager villager, BlockPos bell, long now) {
		if (spot != null && bell.equals(spotBell) && now - spotAt < SPOT_TICKS) return spot;
		spotBell = bell;
		spotAt = now;
		long cell = MeetingSpots.spot(WalkMaps.map(level), bell.getX(), bell.getY(), bell.getZ(), index(level, villager));
		spot = cell == WalkMap.NONE ? WorkstationStand.spot(level, bell, villager.position())
				: new BlockPos(Trail.unpackX(cell), Trail.unpackY(cell), Trail.unpackZ(cell));
		return spot;
	}

	/** The villager's place in the order of the village's workers (by id): which spot round the bell is its own. */
	private static int index(ServerLevel level, Villager villager) {
		return dev.villageheart.world.VillageClaims.current(level.getServer()).map(v -> {
			java.util.List<java.util.UUID> ids = new java.util.ArrayList<>();
			for (var w : v.workers()) ids.add(w.villager());
			ids.sort(null);
			return Math.max(0, ids.indexOf(villager.getUUID()));
		}).orElse(0);
	}

	/** At the spot: in its cell (beside the bell when the spot is a side of it). */
	private static boolean at(Villager villager, BlockPos spot, BlockPos bell) {
		if (spot.equals(bell)) return WorkstationStand.at(villager, bell);
		return villager.blockPosition().getX() == spot.getX() && villager.blockPosition().getZ() == spot.getZ()
				&& Math.abs(villager.getY() - spot.getY()) < 1.0;
	}

	private static double reach(BlockPos spot, BlockPos bell) { return spot.equals(bell) ? 1.5 : WorkstationStand.REACH; }

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		if (Workers.tripRunning(villager) || villager.isSleeping()) return false;
		Optional<BlockPos> bell = bell(level, villager);
		return bell.isPresent() && !at(villager, spot(level, villager, bell.get(), level.getGameTime()), bell.get());
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			bell(level, villager).ifPresent(b -> {
				BlockPos s = spot(level, villager, b, gameTime);
				walk.begin(s, reach(s, b), gameTime).keepTrying().purpose("bell");
			});
		}
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
		// the meeting only: a bell that cannot be reached must not hold the walk home, or the next day's work
		if (!villager.getBrain().isActive(net.minecraft.world.entity.schedule.Activity.MEET)) return false;
		if (Workers.tripRunning(villager) || villager.isSleeping()) return false;
		Optional<BlockPos> bell = bell(level, villager);
		return bell.isPresent() && !at(villager, spot(level, villager, bell.get(), gameTime), bell.get());
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			if (Workers.tripRunning(villager)) {
				walk.release(villager);
				return;
			}
			Optional<BlockPos> bell = bell(level, villager);
			if (bell.isEmpty()) return;
			BlockPos s = spot(level, villager, bell.get(), gameTime);
			if (!walk.active() || !walk.target().equals(s)) walk.begin(s, reach(s, bell.get()), gameTime).keepTrying().purpose("bell");
			walk.tick(villager, gameTime);
			walk.showStall(villager);
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long gameTime) {
		walk.release(villager);
	}
}
