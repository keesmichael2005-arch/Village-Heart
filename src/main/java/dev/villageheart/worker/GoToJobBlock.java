package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkstationStand;
import dev.villageheart.world.VillageTicker;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * While WORK (or the rain stand) is active: when the worker has no walk target and is not standing beside its job block, walk to an open
 * neighbour of it with {@link WalkTo} (the morning walk to the job block plans its route over the village map like every hired walk).
 * Backs off for 100 ticks after the walk stalls (no re-path every tick), and does nothing when the job block is in another dimension.
 * Beside it, {@code StandAtJobBlock} stamps {@code LAST_WORKED_AT_POI} (vanilla golem gossip reads it).
 */
final class GoToJobBlock extends Behavior<Villager> {
	private static final int UNREACHABLE_BACKOFF_TICKS = 100;

	private final WalkTo walk = new WalkTo();

	GoToJobBlock() {
		super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT,
				MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, MemoryStatus.REGISTERED,
				MemoryModuleType.LAST_WORKED_AT_POI, MemoryStatus.REGISTERED), Integer.MAX_VALUE / 4);
	}

	/** The worker's job block when it is in this level and loaded data says so, else empty. */
	static Optional<BlockPos> jobBlockIn(ServerLevel level, Villager villager) {
		WorkerData data = villager.getAttached(WorkerAttachments.WORKER);
		if (data == null) return Optional.empty();
		HeartLocation b = data.jobBlock();
		if (!b.dimension().equals(level.dimension().identifier().toString())) return Optional.empty();
		return Optional.of(new BlockPos(b.x(), b.y(), b.z()));
	}

	static double distanceTo(Villager villager, BlockPos block) {
		return villager.position().distanceTo(Vec3.atBottomCenterOf(block));
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		try (var t = VillageTicker.section()) {
			if (Workers.shouldWander(level, villager)) return false; // a stroll owns the walk; do not head for the job block
			if (Workers.tripRunning(villager)) return false; // a deposit trip owns the walk target
			if (dev.villageheart.worker.job.IdleFidget.busy(villager, level.getGameTime())) return false; // a fidget step near the stand (#94)
			Optional<BlockPos> block = jobBlockIn(level, villager);
			if (block.isEmpty()) return false;
			if (WorkstationStand.at(villager, block.get())) return false;
			BlockPos spot = WorkstationStand.spot(level, block.get(), villager.position());
			if (spot.equals(block.get()) && distanceTo(villager, block.get()) <= Balance.JOB_BLOCK_REACH) return false;
			Optional<Long> since = villager.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
			return since.isEmpty() || level.getGameTime() - since.get() >= UNREACHABLE_BACKOFF_TICKS;
		}
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
		return walk.active() && !Workers.shouldWander(level, villager) && !Workers.tripRunning(villager)
				&& !villager.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET);
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			jobBlockIn(level, villager).ifPresent(block -> {
				villager.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
				BlockPos spot = WorkstationStand.spot(level, block, villager.position());
				walk.begin(spot, spot.equals(block) ? Balance.JOB_BLOCK_REACH : WorkstationStand.REACH, gameTime).purpose("job block");
			});
		}
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			WalkTo.State state = walk.tick(villager, gameTime);
			if (state == WalkTo.State.UNREACHABLE) villager.getBrain().setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, gameTime);
			if (state != WalkTo.State.WALKING) walk.release(villager);
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long gameTime) {
		walk.release(villager);
	}
}
