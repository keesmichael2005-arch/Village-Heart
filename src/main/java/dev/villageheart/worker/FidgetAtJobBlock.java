package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.worker.job.IdleFidget;
import dev.villageheart.worker.job.WorkstationStand;
import dev.villageheart.world.VillageTicker;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Waiting out the rain at the workstation ({@link WorkerBrain#RAIN}): the villager fidgets at its stand ({@link IdleFidget}, #94).
 * {@link GoToJobBlock} walks it to the stand and does not start while a fidget step is under way.
 */
final class FidgetAtJobBlock extends Behavior<Villager> {
	FidgetAtJobBlock() {
		super(ImmutableMap.of(), Integer.MAX_VALUE / 4);
	}

	private static boolean fidgets(ServerLevel level, Villager v, long now) {
		if (Workers.tripRunning(v) || Workers.shouldWander(level, v)) return false;
		Optional<BlockPos> block = GoToJobBlock.jobBlockIn(level, v);
		return block.isPresent() && (WorkstationStand.at(v, block.get()) || IdleFidget.busy(v, now));
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager v) { return fidgets(level, v, level.getGameTime()); }

	@Override
	protected boolean canStillUse(ServerLevel level, Villager v, long now) { return fidgets(level, v, now); }

	@Override
	protected void tick(ServerLevel level, Villager v, long now) {
		try (var t = VillageTicker.section()) {
			GoToJobBlock.jobBlockIn(level, v).ifPresent(b -> IdleFidget.tick(level, v, b, now));
		}
	}
}
