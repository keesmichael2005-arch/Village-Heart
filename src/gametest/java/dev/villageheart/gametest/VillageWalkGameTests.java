package dev.villageheart.gametest;

import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;
import static dev.villageheart.gametest.WorkerTestSupport.spawnVillager;

import dev.villageheart.core.walk.BlockedSpots;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.walk.WalkMaps;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 2: village walking (docs/plans/village-walking.md, steps 4 to 6). A hired walk plans one route over the live walk map: roads and
 * bridges win, water and caves are kept out of, a hop that cannot be walked is gone round, and a walker below the surface backs out along
 * its trail. Each scene is built in code on the empty {@code walk_yard} structure (96 x 24 x 80), in its own environment, because the walk
 * map, its blocked spots and the route seam are shared by the whole level.
 *
 * <p>The walkers are plain villagers walked as hired ones by the test seam ({@link WalkTo#setRouteAllForTest}): the same {@link WalkTo}
 * every job walks with, the route over the map, the hops and the water price. A hired villager's own brain would choose its own targets.
 * Their vanilla behaviours are removed so an idle stroll does not pull them off the walk.
 */
public class VillageWalkGameTests {
	public static final String WALK_YARD = "villageheart-gametest:walk_yard";

	private static String env(String name) { return "villageheart-gametest:walk_" + name; }

	// ---- the lumberjack: down the hill, over the bridge, never in a cave ----------------------------------------------------------------

	/**
	 * A plateau (walk height 7) to the west ends in a cliff 7 high. The only way down is a ramp at z 58 to 61, off the straight line. A
	 * cave runs on the straight line: stairs from beside the start down into a tunnel through the hill that comes out at the foot of the
	 * cliff. A river 6 wide (x 50 to 55) crosses the whole yard; its only bridge is at z 66 and 67, 34 blocks off the line. The tree is at
	 * (78, 0, 32).
	 *
	 * <p>The lumberjack walks from the plateau to the tree and back. On the way out and back they never have a foot in the water, are
	 * never below the surface (the tunnel), cross on the bridge and come down the ramp, arrive, and come back the way they went (the same
	 * ramp and bridge, and within 8 blocks of the way out).
	 */
	@GameTest(environment = "villageheart-gametest:walk_bridge_hill", structure = WALK_YARD, skyAccess = true, maxTicks = 7000)
	public void lumberjackTakesTheBridgeDownTheHill(GameTestHelper h) {
		BlockPos start = new BlockPos(2, 7, 27);
		BlockPos tree = new BlockPos(78, 0, 32);
		Leg out = new Leg(), back = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 8);
			// the plateau, x 1 to 19: stone up to y 5, grass on top (walk height 7); the cliff is its east face
			fill(h, 1, 0, 1, 19, 5, 78, Blocks.STONE);
			fill(h, 1, 6, 1, 19, 6, 78, Blocks.GRASS_BLOCK);
			// the ramp down, z 58 to 61: one block a column from walk height 6 at x 20 to walk height 1 at x 25
			for (int x = 20; x <= 25; x++) {
				int top = 25 - x;
				fill(h, x, 0, 58, x, top, 61, Blocks.STONE);
				fill(h, x, top, 58, x, top, 61, Blocks.GRASS_BLOCK);
			}
			// the cave on the straight line: stairs down eastward from beside the start (x 5 to 10), then a tunnel to the cliff face
			for (int x = 5; x <= 10; x++) {
				int feet = 11 - x; // walk height 6 at x 5 ... 1 at x 10: open to the sky at x 5 and 6, under the plateau from x 7
				fill(h, x, feet, 27, x, feet + 1, 28, Blocks.AIR);
				fill(h, x, feet - 1, 27, x, feet - 1, 28, Blocks.STONE);
			}
			fill(h, 11, 0, 27, 19, 1, 28, Blocks.AIR);
			river(h, 50, 55, 1, 78);
			bridge(h, 50, 55, 66, 67);
		});
		seq = seq.thenExecute(() -> {
			v[0] = walker(h, start);
			walk.begin(h.absolutePos(tree), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			out.observe(h, v[0], st, walk);
			h.assertTrue(out.gaveUp.isEmpty(), "gave up " + out.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "walking out, at " + rel(h, v[0]));
		});
		seq = seq.thenExecute(() -> {
			out.assertDryAndOnTheSurface(h, "out");
			h.assertTrue(out.any(p -> p.getX() >= 50 && p.getX() <= 55 && p.getZ() >= 66 && p.getZ() <= 67), "crossed on the bridge: " + out.range());
			h.assertTrue(out.any(p -> p.getX() >= 20 && p.getX() <= 25 && p.getZ() >= 57 && p.getZ() <= 62), "came down the ramp: " + out.range());
			walk.begin(h.absolutePos(start), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			back.observe(h, v[0], st, walk);
			h.assertTrue(back.gaveUp.isEmpty(), "gave up " + back.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "walking back, at " + rel(h, v[0]));
		});
		seq.thenExecute(() -> {
			back.assertDryAndOnTheSurface(h, "back");
			h.assertTrue(back.any(p -> p.getX() >= 50 && p.getX() <= 55 && p.getZ() >= 66 && p.getZ() <= 67), "back over the bridge");
			h.assertTrue(back.any(p -> p.getX() >= 20 && p.getX() <= 25 && p.getZ() >= 57 && p.getZ() <= 62), "back up the ramp");
			// over open ground several routes cost the same (straight then diagonal, or diagonal then straight): between the ramp foot and
			// the bridge they lie up to 8 blocks apart. The other ways (the tunnel, a swim) are more than 20 blocks off.
			double same = back.shareNear(out, 8);
			h.assertTrue(same >= 0.9, "came back the same way: " + Math.round(same * 100) + "% of the way back within 8 blocks of the way out; out "
					+ out.where(p -> true) + "; back " + back.where(p -> true));
			finish(h);
		});
	}

	// ---- below the surface: back out along the trail ------------------------------------------------------------------------------------

	/**
	 * A hill (x 20 to 60, z 15 to 45, walk height 8) with a tunnel into its west face (z 30 and 31, x 20 to 50). The walker came into the
	 * tunnel from the west (its trail) and stands at the far end. Its next walk is to (78, 0, 30), east of the hill, only 29 blocks away but
	 * through solid stone. Below the surface no route starts, so it walks back along its trail out of the tunnel, plans from there round
	 * the hill, and arrives. Minecraft's own walker alone cannot find a way: it would stand at the end of the tunnel and give up.
	 */
	@GameTest(environment = "villageheart-gametest:walk_cave", structure = WALK_YARD, skyAccess = true, maxTicks = 4000)
	public void walkerBacksOutOfACave(GameTestHelper h) {
		BlockPos inside = new BlockPos(49, 0, 30);
		BlockPos target = new BlockPos(78, 0, 30);
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			fill(h, 20, 0, 15, 60, 6, 45, Blocks.STONE);
			fill(h, 20, 7, 15, 60, 7, 45, Blocks.GRASS_BLOCK);
			fill(h, 20, 0, 30, 50, 1, 31, Blocks.AIR);
		});
		seq = seq.thenExecute(() -> {
			v[0] = walker(h, inside);
			// the trail it came by: from the open ground west of the hill, one block at a time, into the tunnel
			var trail = WalkTo.trail(v[0]);
			trail.clear();
			for (int x = 8; x <= 49; x++) {
				BlockPos p = h.absolutePos(new BlockPos(x, 0, 30));
				trail.record(p.getX(), p.getY(), p.getZ());
			}
			walk.begin(h.absolutePos(target), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			leg.observe(h, v[0], st, walk);
			h.assertTrue(leg.gaveUp.isEmpty(), "gave up " + leg.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "walking, at " + rel(h, v[0]));
		});
		seq.thenExecute(() -> {
			h.assertTrue(leg.any(p -> p.getX() < 20), "backed out of the tunnel to the west: " + leg.range());
			h.assertTrue(leg.wet == 0, "ticks in the water: " + leg.wet);
			finish(h);
		});
	}

	// ---- a hop that cannot be walked ---------------------------------------------------------------------------------------------------

	/**
	 * The walk from (10, 0, 10) to (40, 0, 10) is planned straight over open grass. Once it is under way, a stone wall 3 high goes up across
	 * the ringed yard at x 20, in the walker's way, with its only gap far off the line, at z 72 and 73, beyond the usual search box. The
	 * route the walker is on runs into the wall: that hop cannot be walked, so the stretch ahead of the walker (the wall's column on the
	 * line included) is marked blocked at the first failure, and the route is planned again, in the widest box, round by the gap. The walker
	 * arrives and never gives up or stands at the wall.
	 *
	 * <p>This used to be an iron door the column map read as a way through. The 3D map knows an iron door is a wall, so a walker never plans
	 * through one; a wall built after the plan is what a map cannot see in advance, and it proves the same thing: a hop that cannot be
	 * walked is gone round.
	 */
	@GameTest(environment = "villageheart-gametest:walk_blocked_hop", structure = WALK_YARD, skyAccess = true, maxTicks = 4000)
	public void blockedHopPlansAgain(GameTestHelper h) {
		BlockPos start = new BlockPos(10, 0, 10);
		BlockPos target = new BlockPos(40, 0, 10);
		BlockPos onTheLine = new BlockPos(20, 0, 10);
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		boolean[] walled = {false};
		boolean[] lineBlocked = {false};
		/** Whether the first spots marked blocked (the first failed hop) include the wall's column on the line. */
		Boolean[] firstBlockedHasLine = {null};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 58, 78);
			ring(h, 0, 0, 59, 79, 1);
		});
		seq = seq.thenExecute(() -> {
			v[0] = walker(h, start);
			walk.begin(h.absolutePos(target), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			long now = h.getLevel().getGameTime();
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], now);
			leg.observe(h, v[0], st, walk);
			if (!walled[0] && rel(h, v[0]).getX() >= 12) {
				// the route is planned and walked: now the wall goes up across it (each block reaches the map through the block-change hook)
				h.assertTrue(rel(h, v[0]).getX() < 17, "the wall goes up before the walker reaches it: " + rel(h, v[0]));
				walled[0] = true;
				fill(h, 20, 0, 1, 20, 2, 78, Blocks.STONE);
				fill(h, 20, 0, 72, 20, 2, 73, Blocks.AIR);
			}
			BlockPos d = h.absolutePos(onTheLine);
			BlockedSpots spots = WalkMaps.blocked(h.getLevel());
			if (spots.blocked(BlockedSpots.column(d.getX(), d.getZ()), now)) lineBlocked[0] = true;
			if (firstBlockedHasLine[0] == null && spots.size() > 0) firstBlockedHasLine[0] = lineBlocked[0];
			h.assertTrue(leg.gaveUp.isEmpty(), "gave up " + leg.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "walking, at " + rel(h, v[0]));
		});
		seq.thenExecute(() -> {
			h.assertTrue(walled[0], "the wall went up on the way");
			h.assertTrue(Boolean.TRUE.equals(firstBlockedHasLine[0]), "the first failed hop marked the wall on the line blocked: " + firstBlockedHasLine[0]);
			h.assertTrue(leg.any(p -> p.getX() == 20 && p.getZ() >= 72 && p.getZ() <= 73), "went through the gap: " + leg.range());
			finish(h);
		});
	}

	/** Measured (#80, with the walk owning the navigation): 76 to 78 ticks for the 10 blocks, in 5 runs; about twice that for a busy server. */
	static final int FOREIGN_PATH_BOUND = 140;

	/**
	 * #80: a walk owns the walker's navigation. Minecraft's navigation re-plans to the last spot anything asked it the way to whenever a
	 * block near the walker changes (a door shuts behind it), even after it was stopped; vanilla's look for a free bed asks the way to beds
	 * far off, so a worker that had just stopped found itself on a path to a bed 37 blocks away. A new walk waited for that path to end before
	 * planning its own: in CI a lumberjack crossed the yard and back that way before crafting its axe, up to three times (the self-craft
	 * test's 3080 ticks for a bound of 3000). Here the walker is put on such a path, 30 blocks east, and then walks 10 blocks west: it must
	 * turn west at once.
	 */
	@GameTest(environment = "villageheart-gametest:walk_foreign_path", structure = WALK_YARD, skyAccess = true, maxTicks = 1000)
	public void walkTakesTheNavigationBackFromAPathItDidNotStart(GameTestHelper h) {
		BlockPos start = new BlockPos(20, 0, 20);
		BlockPos far = new BlockPos(50, 0, 20);
		BlockPos target = new BlockPos(10, 0, 20);
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] began = new long[1];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 58, 78);
			ring(h, 0, 0, 59, 79, 1);
		});
		// on the ground first: Minecraft's navigation plans nothing for a villager still falling
		seq = seq.thenExecute(() -> v[0] = walker(h, start)).thenIdle(5);
		seq = seq.thenExecute(() -> {
			BlockPos f = h.absolutePos(far);
			h.assertTrue(v[0].getNavigation().moveTo(f.getX() + 0.5, f.getY(), f.getZ() + 0.5, 0.5), "the walker is on the path east");
			began[0] = h.getLevel().getGameTime();
			walk.begin(h.absolutePos(target), 1.5, began[0]);
		});
		seq = seq.thenWaitUntil(() -> {
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			leg.observe(h, v[0], st, walk);
			h.assertTrue(leg.gaveUp.isEmpty(), "gave up " + leg.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "walking, at " + rel(h, v[0]));
		});
		seq.thenExecute(() -> {
			long took = h.getLevel().getGameTime() - began[0];
			h.assertTrue(leg.all(p -> p.getX() <= start.getX() + 1), "the walker followed the path east first: " + leg.where(p -> p.getX() > start.getX() + 1));
			h.assertTrue(took <= FOREIGN_PATH_BOUND, "the walk took " + took + " ticks, bound " + FOREIGN_PATH_BOUND);
			finish(h);
		});
	}

	// ---- roads -----------------------------------------------------------------------------------------------------------------------

	/**
	 * The two ends are 16 blocks apart on grass; a cobblestone road 3 wide joins them by going 32 blocks north, across and back: 80 blocks,
	 * five times the straight line. The walker follows the road to its far side and keeps to it, and arrives.
	 */
	@GameTest(environment = "villageheart-gametest:walk_long_road", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void longRoadStillTaken(GameTestHelper h) {
		BlockPos start = new BlockPos(10, 0, 50);
		BlockPos target = new BlockPos(26, 0, 50);
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			road(h, 9, 17, 11, 51);
			road(h, 9, 17, 27, 19);
			road(h, 25, 17, 27, 51);
		});
		seq = seq.thenExecute(() -> {
			v[0] = walker(h, start);
			walk.begin(h.absolutePos(target), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			leg.observe(h, v[0], st, walk);
			h.assertTrue(leg.gaveUp.isEmpty(), "gave up " + leg.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "walking, at " + rel(h, v[0]));
		});
		seq.thenExecute(() -> {
			h.assertTrue(leg.any(p -> p.getZ() <= 20), "went round by the far side of the road: " + leg.range());
			double on = leg.share(p -> onRoad(h, p));
			h.assertTrue(on >= 0.8, "kept to the road: " + Math.round(on * 100) + "% of the walk on it; off it at " + leg.where(p -> !onRoad(h, p)));
			finish(h);
		});
	}

	/**
	 * The first walk across 30 blocks of grass goes straight. Then a cobblestone road is laid round to the north (20 out, 30 across, 20
	 * back) and the very next walk, one tick later, back the other way, follows it: the block changes reached the map at once.
	 */
	@GameTest(environment = "villageheart-gametest:walk_new_road", structure = WALK_YARD, skyAccess = true, maxTicks = 3600)
	public void newRoadUsedNextWalk(GameTestHelper h) {
		BlockPos a = new BlockPos(10, 0, 50);
		BlockPos b = new BlockPos(40, 0, 50);
		Leg first = new Leg(), second = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		GameTestSequence seq = startScene(h, () -> floor(h, 1, 1, 94, 78));
		seq = seq.thenExecute(() -> {
			v[0] = walker(h, a);
			walk.begin(h.absolutePos(b), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			first.observe(h, v[0], st, walk);
			h.assertTrue(first.gaveUp.isEmpty(), "gave up " + first.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "first walk, at " + rel(h, v[0]));
		});
		seq = seq.thenExecute(() -> {
			h.assertTrue(first.all(p -> Math.abs(p.getZ() - 50) <= 3), "the first walk goes straight: " + first.range());
			// the road, laid with ordinary block placement (each change reaches the map through the block-change hook)
			for (int x = 9; x <= 11; x++) for (int z = 29; z <= 51; z++) h.setBlock(new BlockPos(x, -1, z), Blocks.COBBLESTONE);
			for (int x = 9; x <= 41; x++) for (int z = 29; z <= 31; z++) h.setBlock(new BlockPos(x, -1, z), Blocks.COBBLESTONE);
			for (int x = 39; x <= 41; x++) for (int z = 29; z <= 51; z++) h.setBlock(new BlockPos(x, -1, z), Blocks.COBBLESTONE);
		});
		seq = seq.thenIdle(1).thenExecute(() -> walk.begin(h.absolutePos(a), 1.5, h.getLevel().getGameTime()));
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], h.getLevel().getGameTime());
			second.observe(h, v[0], st, walk);
			h.assertTrue(second.gaveUp.isEmpty(), "gave up " + second.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "second walk, at " + rel(h, v[0]));
		});
		seq.thenExecute(() -> {
			h.assertTrue(second.any(p -> p.getZ() <= 32), "the next walk went round by the new road: " + second.range());
			double on = second.share(p -> onRoad(h, p));
			h.assertTrue(on >= 0.8, "kept to the new road: " + Math.round(on * 100) + "% of the walk on it; off it at " + second.where(p -> !onRoad(h, p)));
			finish(h);
		});
	}

	// ---- guards ----------------------------------------------------------------------------------------------------------------------

	/**
	 * A river 6 wide (x 40 to 45) crosses the ringed yard; its bridge is at z 55 and 56, 25 blocks off the line from (10, 0, 30) to (75,
	 * 0, 30). A cobblestone road leads from the start the long way to the bridge: 20 blocks north, east to the river and south to the
	 * bridge. A guard on patrol takes the shortest dry way: straight over the grass to the bridge, never north onto the road and never into
	 * the water. A hired walker on the same walk, for comparison, keeps to the road.
	 */
	@GameTest(environment = "villageheart-gametest:walk_guard_bridge", structure = WALK_YARD, skyAccess = true, maxTicks = 6000)
	public void guardPatrolCrossesByBridge(GameTestHelper h) {
		BlockPos start = new BlockPos(10, 0, 30);
		BlockPos target = new BlockPos(75, 0, 30);
		Leg guardLeg = new Leg(), hiredLeg = new Leg();
		WalkTo patrol = new WalkTo();
		WalkTo hired = new WalkTo();
		Villager[] v = new Villager[2];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			river(h, 40, 45, 1, 78);
			bridge(h, 40, 45, 55, 56);
			road(h, 10, 10, 10, 30);
			road(h, 10, 10, 39, 10);
			road(h, 39, 10, 39, 56);
		});
		seq = seq.thenExecute(() -> {
			v[0] = walker(h, start);
			patrol.begin(h.absolutePos(target), 1.5, 6.0, h.getLevel().getGameTime()).fastest();
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = patrol.tick(v[0], h.getLevel().getGameTime());
			guardLeg.observe(h, v[0], st, patrol);
			h.assertTrue(guardLeg.gaveUp.isEmpty(), "the guard gave up " + guardLeg.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "the guard is walking, at " + rel(h, v[0]));
		});
		seq = seq.thenExecute(() -> {
			guardLeg.assertDryAndOnTheSurface(h, "guard");
			h.assertTrue(guardLeg.any(p -> p.getX() >= 40 && p.getX() <= 45 && p.getZ() >= 55 && p.getZ() <= 56), "the guard crossed on the bridge: " + guardLeg.range());
			h.assertTrue(guardLeg.all(p -> p.getZ() >= 25), "the guard never took the road north: " + guardLeg.range());
			v[0].discard();
			v[1] = walker(h, start);
			hired.begin(h.absolutePos(target), 1.5, h.getLevel().getGameTime());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(v[1] != null, "no walker: an earlier step failed");
			WalkTo.State st = hired.tick(v[1], h.getLevel().getGameTime());
			hiredLeg.observe(h, v[1], st, hired);
			h.assertTrue(hiredLeg.gaveUp.isEmpty(), "the hired walker gave up " + hiredLeg.gaveUp);
			h.assertTrue(st == WalkTo.State.ARRIVED, "the hired walker is walking, at " + rel(h, v[1]));
		});
		seq.thenExecute(() -> {
			hiredLeg.assertDryAndOnTheSurface(h, "hired");
			h.assertTrue(hiredLeg.any(p -> p.getZ() <= 12), "the hired walker kept to the road north: " + hiredLeg.range());
			finish(h);
		});
	}

	// ---- what a walk went through ----------------------------------------------------------------------------------------------------

	/** The test-relative positions of one walk, one per tick, and the ticks in the water and below the surface. */
	static final class Leg {
		final List<BlockPos> path = new ArrayList<>();
		int wet;
		int below;
		String firstBelow = "";
		/** Where and why the walk first returned UNREACHABLE (empty while it never did). */
		String gaveUp = "";

		void observe(GameTestHelper h, Villager v, WalkTo.State st, WalkTo walk) {
			BlockPos p = VillageTestSupport.rel(h, v.blockPosition());
			path.add(p);
			if (st == WalkTo.State.UNREACHABLE && gaveUp.isEmpty()) gaveUp = "after " + path.size() + " ticks at " + p + ": " + walk.reason();
			if (v.isInWater()) wet++;
			ServerLevel level = h.getLevel();
			int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, v.getBlockX(), v.getBlockZ());
			if (v.getBlockY() < surface - 1) {
				if (below == 0) firstBelow = p + " under a surface at " + VillageTestSupport.rel(h, new BlockPos(v.getBlockX(), surface, v.getBlockZ())).getY();
				below++;
			}
		}

		void assertDryAndOnTheSurface(GameTestHelper h, String what) {
			h.assertTrue(wet == 0, what + ": ticks in the water: " + wet);
			h.assertTrue(below == 0, what + ": ticks below the surface: " + below + ", first at " + firstBelow);
		}

		boolean any(java.util.function.Predicate<BlockPos> p) { return path.stream().anyMatch(p); }

		boolean all(java.util.function.Predicate<BlockPos> p) { return path.stream().allMatch(p); }

		double share(java.util.function.Predicate<BlockPos> p) {
			return path.isEmpty() ? 0 : path.stream().filter(p).count() / (double) path.size();
		}

		/** The share of this walk's ticks within {@code blocks} (flat) of a place the other walk passed. */
		double shareNear(Leg other, int blocks) {
			Set<Long> near = new HashSet<>();
			for (BlockPos o : other.path) {
				for (int dx = -blocks; dx <= blocks; dx++) for (int dz = -blocks; dz <= blocks; dz++) near.add(BlockedSpots.column(o.getX() + dx, o.getZ() + dz));
			}
			return share(p -> near.contains(BlockedSpots.column(p.getX(), p.getZ())));
		}

		/** The distinct columns (in walk order, at most 60) where {@code p} holds. */
		String where(java.util.function.Predicate<BlockPos> p) {
			java.util.LinkedHashSet<String> cols = new java.util.LinkedHashSet<>();
			for (BlockPos b : path) if (p.test(b) && cols.size() < 60) cols.add(b.getX() + "," + b.getZ());
			return cols.toString();
		}

		String range() {
			int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
			for (BlockPos p : path) {
				minX = Math.min(minX, p.getX());
				maxX = Math.max(maxX, p.getX());
				minZ = Math.min(minZ, p.getZ());
				maxZ = Math.max(maxZ, p.getZ());
			}
			return path.size() + " ticks, x " + minX + ".." + maxX + ", z " + minZ + ".." + maxZ + ", last " + (path.isEmpty() ? "-" : path.get(path.size() - 1));
		}
	}

	// ---- scenes ----------------------------------------------------------------------------------------------------------------------

	/** Starts a walking test: a fresh walk map, the hired seam on, then the scene built in one tick, and a few ticks for it to settle. */
	static GameTestSequence startScene(GameTestHelper h, Runnable build) {
		begin(h);
		WalkMaps.resetForTests();
		WalkTo.setRouteAllForTest(true);
		return h.startSequence().thenExecute(build).thenIdle(5);
	}

	static void finish(GameTestHelper h) {
		WalkTo.setRouteAllForTest(false);
		WalkMaps.resetForTests();
		VillageTestSupport.done(h);
		end(h);
	}

	/** A plain villager at {@code rel} with its own vanilla behaviours removed, to be walked by a test's {@link WalkTo}. */
	static Villager walker(GameTestHelper h, BlockPos rel) {
		Villager v = spawnVillager(h, rel);
		v.setNoAi(false);
		v.getBrain().removeAllBehaviors();
		v.getNavigation().stop();
		return v;
	}

	/**
	 * Same, with its id fixed before it joins the world (a walker's own line across a road and its own preference among roads come from its
	 * id, #93): a test that needs two walkers on known lines picks their ids with {@link #idWithLine}.
	 */
	static Villager walker(GameTestHelper h, BlockPos rel, java.util.UUID id) {
		ServerLevel level = h.getLevel();
		Villager v = net.minecraft.world.entity.EntityType.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		BlockPos a = h.absolutePos(rel);
		v.snapTo(a.getX() + 0.5, a.getY(), a.getZ() + 0.5, 0, 0);
		v.setUUID(id);
		v.setPersistenceRequired();
		level.addFreshEntity(v);
		WorkerTestSupport.track(v);
		v.setNoAi(false);
		v.getBrain().removeAllBehaviors();
		v.getNavigation().stop();
		return v;
	}

	/**
	 * The first id (from a fixed list, never one in {@code taken}) whose own line across a way ({@code WalkCosts#line}) lies on the given side
	 * of the travel direction, at least 650 thousandths of the width from the other side, in every 16 x 16 square the relative columns x0..x1
	 * at z0..z1 touch here. On a road two wide that walker keeps to that side's lane all the way.
	 */
	static java.util.UUID idWithLine(GameTestHelper h, boolean right, int x0, int z0, int x1, int z1, java.util.Set<java.util.UUID> taken) {
		BlockPos a = h.absolutePos(new BlockPos(x0, 0, z0)), b = h.absolutePos(new BlockPos(x1, 0, z1));
		int ax0 = Math.min(a.getX(), b.getX()), ax1 = Math.max(a.getX(), b.getX()), az0 = Math.min(a.getZ(), b.getZ()), az1 = Math.max(a.getZ(), b.getZ());
		for (long i = 1; i < 100_000; i++) {
			java.util.UUID id = new java.util.UUID(0x51DE_0000_0000_0000L + i, 0x0A11_0000_0000_0000L + i);
			if (taken.contains(id)) continue;
			dev.villageheart.core.walk.WalkCosts c = dev.villageheart.core.walk.WalkCosts.hired().forWalker(dev.villageheart.core.walk.WalkCosts.seedOf(id));
			boolean ok = true;
			for (int x = ax0 & ~15; x <= ax1 && ok; x += 16) for (int z = az0 & ~15; z <= az1 && ok; z += 16) {
				int line = c.line(x, z);
				ok = right ? line >= 650 : line <= 350;
			}
			if (ok) return id;
		}
		throw new IllegalStateException("no id with its line on the " + (right ? "right" : "left"));
	}

	static BlockPos rel(GameTestHelper h, Villager v) { return VillageTestSupport.rel(h, v.blockPosition()); }

	static boolean onRoad(GameTestHelper h, BlockPos rel) {
		return h.getLevel().getBlockState(h.absolutePos(rel.atY(-1))).is(Blocks.COBBLESTONE);
	}

	/** Sets one block without neighbour updates (a large scene is built in one tick). */
	static void set(GameTestHelper h, BlockPos rel, BlockState state) {
		h.getLevel().setBlock(h.absolutePos(rel), state, Block.UPDATE_CLIENTS);
	}

	static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		BlockState s = block.defaultBlockState();
		for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(h, new BlockPos(x, y, z), s);
	}

	/** Grass at y -1 (walk height 0) over stone, and air above it up to y 12. */
	static void floor(GameTestHelper h, int x0, int z0, int x1, int z1) {
		fill(h, x0, -3, z0, x1, -2, z1, Blocks.STONE);
		fill(h, x0, -1, z0, x1, -1, z1, Blocks.GRASS_BLOCK);
		fill(h, x0, 0, z0, x1, 12, z1, Blocks.AIR);
	}

	/** A closed ring round the scene: stone from y -3 to {@code top - 1} and a wall on top, which neither the map nor a villager passes. */
	static void ring(GameTestHelper h, int x0, int z0, int x1, int z1, int top) {
		for (int x = x0; x <= x1; x++) {
			ringColumn(h, x, z0, top);
			ringColumn(h, x, z1, top);
		}
		for (int z = z0 + 1; z < z1; z++) {
			ringColumn(h, x0, z, top);
			ringColumn(h, x1, z, top);
		}
	}

	static void ringColumn(GameTestHelper h, int x, int z, int top) {
		fill(h, x, -3, z, x, top - 1, z, Blocks.STONE);
		set(h, new BlockPos(x, top, z), Blocks.COBBLESTONE_WALL.defaultBlockState());
	}

	/** A river two deep (water at y -2 and -1) from x0 to x1, z0 to z1, on stone. */
	static void river(GameTestHelper h, int x0, int x1, int z0, int z1) {
		fill(h, x0 - 1, -3, z0, x1 + 1, -2, z1, Blocks.STONE);
		fill(h, x0, -2, z0, x1, -1, z1, Blocks.WATER);
	}

	/** A plank bridge flush with the banks (y -1) over the river, x0 to x1, z0 to z1. */
	static void bridge(GameTestHelper h, int x0, int x1, int z0, int z1) {
		fill(h, x0, -1, z0, x1, -1, z1, Blocks.OAK_PLANKS);
	}

	/** A cobblestone road flush with the grass (y -1), x0 to x1, z0 to z1. */
	static void road(GameTestHelper h, int x0, int z0, int x1, int z1) {
		fill(h, Math.min(x0, x1), -1, Math.min(z0, z1), Math.max(x0, x1), -1, Math.max(z0, z1), Blocks.COBBLESTONE);
	}
}
