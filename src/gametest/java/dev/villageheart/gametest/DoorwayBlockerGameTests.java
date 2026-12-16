package dev.villageheart.gametest;

import static dev.villageheart.gametest.VillageWalkGameTests.WALK_YARD;
import static dev.villageheart.gametest.VillageWalkGameTests.fill;
import static dev.villageheart.gametest.VillageWalkGameTests.finish;
import static dev.villageheart.gametest.VillageWalkGameTests.floor;
import static dev.villageheart.gametest.VillageWalkGameTests.rel;
import static dev.villageheart.gametest.VillageWalkGameTests.ring;
import static dev.villageheart.gametest.VillageWalkGameTests.startScene;
import static dev.villageheart.gametest.VillageWalkGameTests.walker;
import static dev.villageheart.gametest.Walk3dGameTests.door;
import static dev.villageheart.gametest.Walk3dGameTests.walls;

import com.google.common.collect.ImmutableList;
import dev.villageheart.gametest.VillageWalkGameTests.Leg;
import dev.villageheart.worker.job.WalkTo;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.InteractWithDoor;
import net.minecraft.world.entity.ai.behavior.Swim;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Layer 2 (#26): an iron golem or a wandering trader standing still in a hired walker's doorway steps aside for it, as an idle villager
 * does. Before #26 only a plain villager was asked: a golem in front of the door or a trader in the doorway jammed the walker until its
 * walk gave up.
 *
 * <p>The scene: a plank room (x 38..46, z 30..38, walls to y 3, roof at y 4) on the ringed walk yard, its only way in a closed oak door in
 * the north wall at (42, 0, 30). The walker (a plain villager walked as a hired one, opening doors) starts outside at (42, 0, 12) and walks
 * into the room, to (42, 0, 34). The blocker has its own goals removed and is held on its spot every tick, standing still, until something
 * gives it a path (its navigation is no longer idle): an idler that would stand there longer than the walker's stall limit, as in
 * {@code LumberjackGameTests.idlerInTheDoorwayStepsAside}. From then on it is left alone: it must walk off by itself.
 */
public class DoorwayBlockerGameTests {
	/** Ticks from the walk's start to its arrival, with a blocker asked to step aside once the walker has stood still for a jam period. */
	static final int BOUND = 900;

	/** An iron golem right in front of the door (its body, 1.4 wide, covers the door's front cell and both cells beside it). */
	@GameTest(environment = "villageheart-gametest:walk_doorway_golem", structure = WALK_YARD, skyAccess = true, maxTicks = 2000)
	public void golemInFrontOfTheDoorStepsAside(GameTestHelper h) {
		run(h, "golem", EntityType.IRON_GOLEM, new Vec3(42.5, 0, 29.3));
	}

	/** A wandering trader standing in the doorway itself, in the door's block. */
	@GameTest(environment = "villageheart-gametest:walk_doorway_trader", structure = WALK_YARD, skyAccess = true, maxTicks = 2000)
	public void traderInTheDoorwayStepsAside(GameTestHelper h) {
		run(h, "trader", EntityType.WANDERING_TRADER, new Vec3(42.5, 0, 30.4));
	}

	private static void run(GameTestHelper h, String what, EntityType<? extends Mob> type, Vec3 spot) {
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		Mob[] blocker = new Mob[1];
		long[] t0 = {0}, took = {-1}, askedAt = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			walls(h, 38, 30, 46, 38, 0, 3, Blocks.OAK_PLANKS);
			fill(h, 38, 4, 30, 46, 4, 38, Blocks.OAK_PLANKS);
			door(h, 42, 0, 30, Direction.NORTH);
		});
		seq = seq.thenExecute(() -> {
			h.getLevel().setDayTime(1000);
			Vec3 at = h.absoluteVec(spot);
			Mob b = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
			b.snapTo(at.x, at.y, at.z, 0, 0);
			((dev.villageheart.mixin.MobGoalsAccessor) b).villageheart$goalSelector().removeAllGoals(g -> true);
			h.getLevel().addFreshEntity(b);
			blocker[0] = b;
			v[0] = hiredLike(walker(h, new BlockPos(42, 0, 12)));
			t0[0] = h.getLevel().getGameTime();
			walk.begin(h.absolutePos(new BlockPos(42, 0, 34)), 1.5, t0[0]);
		});
		seq = seq.thenWaitUntil(() -> {
			long now = h.getLevel().getGameTime();
			Mob b = blocker[0];
			if (askedAt[0] < 0) {
				if (!b.getNavigation().isDone()) askedAt[0] = now; // given a path: asked to step aside, left alone from now on
				else {
					Vec3 at = h.absoluteVec(spot);
					b.teleportTo(at.x, at.y, at.z);
					b.setDeltaMovement(Vec3.ZERO);
				}
			}
			WalkTo.State st = walk.tick(v[0], now);
			leg.observe(h, v[0], st, walk);
			h.assertTrue(leg.gaveUp.isEmpty(), what + ": gave up " + leg.gaveUp + "; the blocker " + (askedAt[0] < 0 ? "was never asked to step aside" : "was asked"));
			if (st == WalkTo.State.ARRIVED && took[0] < 0) took[0] = now - t0[0];
			h.assertTrue(st == WalkTo.State.ARRIVED, what + ": walking, at " + rel(h, v[0]) + " after " + (now - t0[0]) + " ticks; the blocker "
					+ (askedAt[0] < 0 ? "was never asked to step aside" : "was asked after " + (askedAt[0] - t0[0]) + " ticks"));
		});
		seq.thenExecute(() -> {
			dev.villageheart.VillageHeart.LOG.info("[doorway] {}: asked after {} ticks, arrived after {} ticks (bound {}), blocker now at {}", what,
					askedAt[0] - t0[0], took[0], BOUND, VillageTestSupport.rel(h, blocker[0].blockPosition()));
			h.assertTrue(askedAt[0] >= 0, what + ": the blocker was asked to step aside");
			h.assertTrue(leg.any(p -> p.getX() == 42 && p.getY() == 0 && p.getZ() == 30), what + ": in at the door: " + leg.range());
			h.assertTrue(took[0] >= 0 && took[0] <= BOUND, what + ": arrived after " + took[0] + " ticks, bound " + BOUND);
			blocker[0].discard();
			finish(h);
		});
	}

	/** The walker opens wooden doors on its path and floats, as every hired villager does ({@code Walk3dGameTests}). */
	private static Villager hiredLike(Villager v) {
		v.getBrain().addActivity(Activity.CORE, 0, ImmutableList.<net.minecraft.world.entity.ai.behavior.BehaviorControl<? super Villager>>of(InteractWithDoor.create(), new Swim<Villager>(0.8F)));
		return v;
	}
}
