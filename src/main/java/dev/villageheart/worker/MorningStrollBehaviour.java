package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.worker.MorningStroll;
import dev.villageheart.world.VillageTicker;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * The morning stroll of a hired worker in IDLE, the wake-up hour before work (#29, {@link MorningStroll}): a stroll spot vanilla's land
 * stroll finds within 8 blocks of the worker, taken only when it lies within {@link dev.villageheart.core.Balance#MORNING_STROLL_RADIUS} of
 * the job block (else of its bed, with no job block in this level); a worker farther off strolls back to a spot half the radius from it first
 * (on the way, never the job block itself: that walk belongs to work). It replaces
 * vanilla's village-bound stroll, whose random walk over the whole village drifted workers 40 blocks and more from their workplace.
 */
final class MorningStrollBehaviour extends Behavior<Villager> {
	private static final float SPEED = 0.5F;
	/** How many stroll spots are tried for one inside the radius. */
	private static final int TRIES = 6;

	MorningStrollBehaviour() {
		super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT));
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		return anchor(level, villager).isPresent();
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			Optional<BlockPos> anchor = anchor(level, villager);
			if (anchor.isEmpty()) return;
			Vec3 a = Vec3.atBottomCenterOf(anchor.get());
			if (MorningStroll.tooFar(a.x, a.z, villager.getX(), villager.getZ())) {
				// a spot on the way back, never the job block itself: work has not begun (WorkerGameTests.workerWalksToJobBlockInWorkHours)
				double[] back = MorningStroll.backTowards(a.x, a.z, villager.getX(), villager.getZ());
				villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new Vec3(back[0], a.y, back[1]), SPEED, 1));
				return;
			}
			for (int i = 0; i < TRIES; i++) {
				Vec3 p = LandRandomPos.getPos(villager, 8, 6);
				if (p != null && MorningStroll.allowed(a.x, a.z, p.x, p.z)) {
					villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(p, SPEED, 0));
					return;
				}
			}
		}
	}

	/** The job block in this level, else the worker's bed in this level. */
	private static Optional<BlockPos> anchor(ServerLevel level, Villager villager) {
		Optional<BlockPos> block = GoToJobBlock.jobBlockIn(level, villager);
		if (block.isPresent()) return block;
		return villager.getBrain().getMemory(MemoryModuleType.HOME).filter(h -> h.dimension().equals(level.dimension())).map(GlobalPos::pos);
	}
}
