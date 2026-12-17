package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.Balance;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkstationStand;
import dev.villageheart.world.VillageTicker;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.MoveToSkySeeingSpot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

/**
 * #112: a worker celebrating a threat that is over. It walks to its own spot round the village bell on the route planner (beside the bell
 * when that spot cannot be reached, and where it stands when neither can); once within
 * {@link Balance#MEET_RADIUS} of the bell its {@code CELEBRATE_TICKS} begin and it celebrates as vanilla villagers do after a raid: it jumps,
 * cheers (the villager's celebrate sound) and now and then lets off a firework under open sky. With no bell it celebrates where it stands.
 */
public final class CelebrateAtBell extends Behavior<Villager> {
	private final WalkTo walk = new WalkTo();
	/** 0 before the first walk, 1 on the way to its own spot, 2 on the way to the side of the bell. */
	private int tries;

	public CelebrateAtBell() {
		super(ImmutableMap.of(), Integer.MAX_VALUE / 2);
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) { return true; }

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
		return villager.getBrain().isActive(Activity.CELEBRATE);
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			Optional<BlockPos> bell = Celebrations.bell(villager);
			if (bell.isEmpty()) {
				Celebrations.arrive(villager, gameTime);
			} else {
				if (!walk.active() && tries == 0) {
					tries = 1;
					walk.begin(MeetAtBell.ownSpot(level, villager, bell.get()), MeetAtBell.ARRIVE_REACH, gameTime).purpose("celebrate");
				}
				WalkTo.State state = walk.active() ? walk.tick(villager, gameTime) : WalkTo.State.ARRIVED;
				if (state == WalkTo.State.UNREACHABLE) {
					walk.release(villager);
					// its own spot cannot be reached: beside the bell, and failing that where it stands
					if (tries++ == 1) walk.begin(WorkstationStand.spot(level, bell.get(), villager.position()), 1.5, gameTime).purpose("celebrate");
					else Celebrations.arrive(villager, gameTime);
				}
				if (MeetAtBell.nearBell(villager, bell.get())) Celebrations.arrive(villager, gameTime);
				if (state == WalkTo.State.ARRIVED) villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(bell.get()));
			}
			if (Celebrations.arrived(villager)) cheer(level, villager);
		}
	}

	/** Vanilla's celebration after a raid (CelebrateVillagersSurvivedRaid), with a jump. */
	private static void cheer(ServerLevel level, Villager villager) {
		RandomSource random = villager.getRandom();
		if (villager.onGround() && random.nextInt(Balance.CELEBRATE_JUMP_ONE_IN) == 0) {
			villager.getJumpControl().jump();
			Celebrations.jumped(villager);
		}
		if (random.nextInt(Balance.CELEBRATE_SOUND_ONE_IN) == 0) {
			villager.playCelebrateSound();
			Celebrations.cheered(villager);
		}
		if (random.nextInt(Balance.CELEBRATE_FIREWORK_ONE_IN) == 0 && MoveToSkySeeingSpot.hasNoBlocksAbove(level, villager, villager.blockPosition())) {
			ItemStack rocket = firework(Util.getRandom(DyeColor.values(), random), random.nextInt(3));
			level.addFreshEntity(new FireworkRocketEntity(level, villager, villager.getX(), villager.getEyeY(), villager.getZ(), rocket));
		}
	}

	private static ItemStack firework(DyeColor color, int flight) {
		ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
		stack.set(DataComponents.FIREWORKS, new Fireworks(flight, List.of(new FireworkExplosion(FireworkExplosion.Shape.BURST,
				IntList.of(color.getFireworkColor()), IntList.of(), false, false))));
		return stack;
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long gameTime) {
		walk.release(villager);
		tries = 0;
	}
}
