package dev.villageheart.gametest;

import static dev.villageheart.gametest.VillageWalkGameTests.WALK_YARD;
import static dev.villageheart.gametest.VillageWalkGameTests.bridge;
import static dev.villageheart.gametest.VillageWalkGameTests.fill;
import static dev.villageheart.gametest.VillageWalkGameTests.finish;
import static dev.villageheart.gametest.VillageWalkGameTests.floor;
import static dev.villageheart.gametest.VillageWalkGameTests.rel;
import static dev.villageheart.gametest.VillageWalkGameTests.ring;
import static dev.villageheart.gametest.VillageWalkGameTests.river;
import static dev.villageheart.gametest.VillageWalkGameTests.set;
import static dev.villageheart.gametest.VillageWalkGameTests.startScene;
import static dev.villageheart.gametest.VillageWalkGameTests.walker;

import com.google.common.collect.ImmutableList;
import dev.villageheart.gametest.VillageWalkGameTests.Leg;
import dev.villageheart.worker.job.WalkTo;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.ai.behavior.InteractWithDoor;
import net.minecraft.world.entity.ai.behavior.Swim;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Layer 2: walking on the 3D walk map (#79, plan step 5). Each scene is a generic build on the empty {@code walk_yard} structure, in its own
 * environment, and each walk must arrive within a measured bound (the ticks the walk took on the 3D map, with room to spare; a walk that
 * loops under a deck or stands at a wall never gets there). The walkers are plain villagers walked as hired ones by the test seam, as in
 * {@link VillageWalkGameTests}; they keep the two core behaviours every hired villager has, opening wooden doors and floating in the
 * water.
 *
 * <ul>
 *   <li>a Storage room on a deck over a slope, its door round the side: in by the stairs and the door, never stuck under the deck;
 *   <li>a basement under a house: in by the door, down the stairwell;
 *   <li>a two-storey house: up the stairs inside;
 *   <li>a loft reached only by a ladder: Minecraft's own movement climbs the route's ladder cells;
 *   <li>a lake with a bridge: over the bridge, and with the bridge gone, swum straight across (no dry way);
 *   <li>a lumber camp on a shore, a creek in the way with its crossing far upstream: round by the crossing, never into the creek, and a
 *       walker that starts in the lake swims to the shore and stays out of the water;
 *   <li>a corner of a room boxed in by two chests: out over a chest top.
 * </ul>
 */
public class Walk3dGameTests {
	/**
	 * Measured bounds, in ticks from the walk's start to its arrival (#79). Measured on the 3D map (2026-12-13): deck 994, basement 423,
	 * storeys 439, ladder 391, lake over the bridge 729, lake swum 1008, shore to the tree 713, back 696, out of the lake 333, out of the chest corner 353. Each bound is
	 * about half again, for a busy server.
	 */
	static final int DECK_BOUND = 1500, BASEMENT_BOUND = 650, STOREYS_BOUND = 650, LADDER_BOUND = 600, LAKE_BRIDGE_BOUND = 1100,
			LAKE_SWIM_BOUND = 1500, SHORE_OUT_BOUND = 1100, SHORE_BACK_BOUND = 1100, SHORE_SWIM_OUT_BOUND = 500, CHESTS_BOUND = 550;

	// ---- a Storage on a deck over a slope ----------------------------------------------------------------------------------------------

	/**
	 * The ground rises east across the whole ringed yard, one block every six columns, from x 20 (walk height 0) to a hill top at x 74
	 * (walk height 9). A covered plank deck (walk height 9, roof at 12) runs out from the hill top westward over the slope, x 30..80, z
	 * 28..40, on posts, open underneath, with a cobblestone-wall rail along both sides: its only way on is its east end, from the hill top
	 * at x 81. At its west end a closed plank room (the Storage, x 30..38, z 30..38) has its only door round the side, in its east wall at
	 * (38, 9, 34). The walker starts in the valley, (10, 0, 34): the straight line to the target inside the room, (34, 9, 34), runs under
	 * the deck. It walks up the slope beside the deck to the hill top, onto the deck at its east end, back west along it, in at the door,
	 * and arrives inside. The entrance is more than 48 blocks from anywhere near the room below, beyond Minecraft's own path search: a walk
	 * that plans only to the nearest open ground and leaves the rest to Minecraft stays under the deck.
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_deck", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void storageOnADeckOverASlope(GameTestHelper h) {
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] took = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 11);
			for (int x = 20; x <= 94; x++) {
				int w = slope(x);
				if (w == 0) continue;
				if (w >= 2) fill(h, x, 0, 1, x, w - 2, 78, Blocks.DIRT);
				fill(h, x, w - 1, 1, x, w - 1, 78, Blocks.GRASS_BLOCK);
			}
			fill(h, 30, 8, 28, 80, 8, 40, Blocks.OAK_PLANKS);
			for (int x : new int[] {30, 45, 60}) for (int z : new int[] {28, 40}) fill(h, x, slope(x), z, x, 7, z, Blocks.OAK_LOG);
			fill(h, 30, 9, 28, 80, 9, 28, Blocks.COBBLESTONE_WALL);
			fill(h, 30, 9, 40, 80, 9, 40, Blocks.COBBLESTONE_WALL);
			walls(h, 30, 30, 38, 38, 9, 11, Blocks.OAK_PLANKS);
			fill(h, 30, 12, 28, 80, 12, 40, Blocks.OAK_PLANKS);
			door(h, 38, 9, 34, Direction.EAST);
		});
		seq = walk(h, seq, v, new BlockPos(10, 0, 34), walk, new BlockPos(34, 9, 34), leg, took, "deck");
		seq.thenExecute(() -> {
			h.assertTrue(leg.wet == 0, "ticks in the water: " + leg.wet);
			h.assertTrue(leg.any(p -> p.getX() >= 78 && p.getX() <= 80 && p.getY() == 9 && p.getZ() > 28 && p.getZ() < 40), "onto the deck at its east end: " + leg.range());
			h.assertTrue(leg.any(p -> p.getX() == 38 && p.getY() == 9 && p.getZ() == 34), "in at the door: " + leg.range());
			bound(h, "deck", took[0], DECK_BOUND);
			finish(h);
		});
	}

	/** The deck scene's walk height at x: 0 west of x 26, then one more every six columns up to 9 (the hill top, from x 74). */
	private static int slope(int x) { return x < 20 ? 0 : Math.min(9, (x - 20) / 6); }

	// ---- a basement -------------------------------------------------------------------------------------------------------------------

	/**
	 * A plank house (x 38..48, z 30..40, walls up to y 2, roof at 3, door at (43, 0, 30)) on stone, with a basement under it (x 39..47, z
	 * 31..37, floor of planks at y -6, room from -5 to -3). A stairwell along z 38 goes down one block a column from x 40 to x 44. The
	 * walker goes in at the door, down the stairwell, and arrives in the basement at (44, -5, 34).
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_basement", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void downToTheBasement(GameTestHelper h) {
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] took = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			fill(h, 36, -8, 28, 52, -2, 42, Blocks.STONE);
			walls(h, 38, 30, 48, 40, 0, 2, Blocks.OAK_PLANKS);
			fill(h, 38, 3, 30, 48, 3, 40, Blocks.OAK_PLANKS);
			door(h, 43, 0, 30, Direction.NORTH);
			fill(h, 39, -5, 31, 47, -3, 37, Blocks.AIR);
			fill(h, 39, -6, 31, 47, -6, 37, Blocks.OAK_PLANKS);
			for (int j = 0; j <= 4; j++) {
				int x = 40 + j, feet = -1 - j;
				fill(h, x, feet, 38, x, 2, 38, Blocks.AIR);
				set(h, new BlockPos(x, feet - 1, 38), Blocks.OAK_PLANKS.defaultBlockState());
			}
		});
		seq = walk(h, seq, v, new BlockPos(10, 0, 36), walk, new BlockPos(44, -5, 34), leg, took, "basement");
		seq.thenExecute(() -> {
			h.assertTrue(leg.wet == 0, "ticks in the water: " + leg.wet);
			h.assertTrue(leg.any(p -> p.getX() == 43 && p.getY() == 0 && p.getZ() == 30), "in at the door: " + leg.range());
			h.assertTrue(leg.any(p -> p.getX() == 42 && p.getY() == -3 && p.getZ() == 38), "down the stairwell: " + leg.range());
			bound(h, "basement", took[0], BASEMENT_BOUND);
			finish(h);
		});
	}

	// ---- two storeys ------------------------------------------------------------------------------------------------------------------

	/**
	 * A plank house (x 38..48, z 30..40, door at (43, 0, 30)) with an upper floor of planks at y 3 (walk height 4) and a roof at 7. Stairs
	 * inside along z 39 go up one block a column from x 41 (walk height 1) to the upper floor at x 44, under a hole in the floor. The walker
	 * goes in, up the stairs, and arrives upstairs at (44, 4, 34).
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_storeys", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void upstairsInATwoStoreyHouse(GameTestHelper h) {
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] took = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			walls(h, 38, 30, 48, 40, 0, 6, Blocks.OAK_PLANKS);
			fill(h, 39, 3, 31, 47, 3, 39, Blocks.OAK_PLANKS);
			fill(h, 38, 7, 30, 48, 7, 40, Blocks.OAK_PLANKS);
			door(h, 43, 0, 30, Direction.NORTH);
			for (int i = 0; i < 3; i++) fill(h, 41 + i, 0, 39, 41 + i, i, 39, Blocks.OAK_PLANKS);
			fill(h, 40, 3, 39, 43, 3, 39, Blocks.AIR);
		});
		seq = walk(h, seq, v, new BlockPos(10, 0, 36), walk, new BlockPos(44, 4, 34), leg, took, "storeys");
		seq.thenExecute(() -> {
			h.assertTrue(leg.any(p -> p.getX() == 43 && p.getY() == 0 && p.getZ() == 30), "in at the door: " + leg.range());
			h.assertTrue(leg.any(p -> p.getX() >= 41 && p.getX() <= 43 && p.getZ() == 39 && p.getY() >= 1), "up the stairs: " + leg.range());
			bound(h, "storeys", took[0], STOREYS_BOUND);
			finish(h);
		});
	}

	// ---- a ladder up to a loft --------------------------------------------------------------------------------------------------------

	/**
	 * A plank building (x 38..46, z 30..38, door at (42, 0, 30), roof at 7) with a loft floor of planks at y 3 (walk height 4). The only
	 * way up is a ladder on the south wall at (42, 0..3, 37), through the loft floor. The walker goes in, climbs the ladder with
	 * Minecraft's own movement along the route's ladder cells, and arrives on the loft at (41, 4, 33).
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_ladder", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void upTheLadderToTheLoft(GameTestHelper h) {
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] took = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			walls(h, 38, 30, 46, 38, 0, 6, Blocks.OAK_PLANKS);
			fill(h, 39, 3, 31, 45, 3, 37, Blocks.OAK_PLANKS);
			fill(h, 38, 7, 30, 46, 7, 38, Blocks.OAK_PLANKS);
			door(h, 42, 0, 30, Direction.NORTH);
			BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH);
			for (int y = 0; y <= 3; y++) set(h, new BlockPos(42, y, 37), ladder);
		});
		seq = walk(h, seq, v, new BlockPos(10, 0, 34), walk, new BlockPos(41, 4, 33), leg, took, "ladder");
		seq.thenExecute(() -> {
			h.assertTrue(leg.any(p -> p.getX() == 42 && p.getY() == 2 && p.getZ() == 37), "on the ladder: " + leg.range());
			bound(h, "ladder", took[0], LADDER_BOUND);
			finish(h);
		});
	}

	// ---- a lake with a bridge, and swimming --------------------------------------------------------------------------------------------

	/**
	 * A lake 16 wide (x 40..55, two deep) crosses the whole ringed yard; its bridge is at z 60 and 61, 30 blocks off the line from (10, 0,
	 * 30) to (80, 0, 30). The walk goes over the bridge, dry. Then the bridge is taken away and the walk back has no dry way: it swims
	 * straight across and arrives.
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_lake", structure = WALK_YARD, skyAccess = true, maxTicks = 6000)
	public void aLakeWithABridgeAndThenSwimming(GameTestHelper h) {
		Leg over = new Leg(), swim = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] tookOver = {-1}, tookSwim = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			river(h, 40, 55, 1, 78);
			bridge(h, 40, 55, 60, 61);
		});
		seq = walk(h, seq, v, new BlockPos(10, 0, 30), walk, new BlockPos(80, 0, 30), over, tookOver, "lake over the bridge");
		seq = seq.thenExecute(() -> {
			over.assertDryAndOnTheSurface(h, "over");
			h.assertTrue(over.any(p -> p.getX() >= 40 && p.getX() <= 55 && p.getZ() >= 60 && p.getZ() <= 61), "on the bridge: " + over.range());
			bound(h, "lake over the bridge", tookOver[0], LAKE_BRIDGE_BOUND);
			fill(h, 40, -1, 60, 55, -1, 61, Blocks.WATER); // the bridge is gone
		});
		seq = seq.thenIdle(2);
		seq = walk(h, seq, v, null, walk, new BlockPos(10, 0, 30), swim, tookSwim, "lake swum");
		seq.thenExecute(() -> {
			h.assertTrue(swim.wet > 0, "swum: " + swim.range());
			h.assertTrue(swim.all(p -> p.getX() < 40 || p.getX() > 55 || Math.abs(p.getZ() - 30) <= 6), "straight across: " + swim.where(p -> p.getX() >= 40 && p.getX() <= 55));
			bound(h, "lake swum", tookSwim[0], LAKE_SWIM_BOUND);
			finish(h);
		});
	}

	// ---- a lumber camp on a shore ------------------------------------------------------------------------------------------------------

	/**
	 * A lake (x 20..75, z 55..78) fills the south of the ringed yard; a creek two wide (x 48..49) runs into it from the north wall, and its
	 * only crossing is a plank footbridge far upstream at z 4 and 5. The camp is on the lake shore west of the creek at (40, 0, 50); the
	 * tree is east of it, (58, 0, 48): 18 blocks straight across the creek, about 90 round by the footbridge. A swim of two blocks is
	 * cheaper by the prices, but there is a dry way, so the lumberjack walks round both ways and never gets wet. Then a walker that starts
	 * in the lake, as one did in Kees's saved world, swims to the near shore, walks to the camp and never goes back into the water.
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_shore", structure = WALK_YARD, skyAccess = true, maxTicks = 8000)
	public void aLumberCampOnAShore(GameTestHelper h) {
		Leg out = new Leg(), back = new Leg(), fromTheLake = new Leg();
		WalkTo walk = new WalkTo();
		WalkTo swimmer = new WalkTo();
		Villager[] v = new Villager[1];
		Villager[] s = new Villager[1];
		long[] tookOut = {-1}, tookBack = {-1}, tookSwim = {-1};
		BlockPos camp = new BlockPos(40, 0, 50);
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			river(h, 20, 75, 55, 78);
			river(h, 48, 49, 1, 54);
			bridge(h, 48, 49, 4, 5);
			fill(h, 59, 0, 48, 59, 4, 48, Blocks.OAK_LOG);
			fill(h, 57, 5, 46, 61, 6, 50, Blocks.OAK_LEAVES);
		});
		seq = walk(h, seq, v, camp, walk, new BlockPos(58, 0, 48), out, tookOut, "shore to the tree");
		seq = seq.thenExecute(() -> {
			out.assertDryAndOnTheSurface(h, "to the tree");
			h.assertTrue(out.any(p -> p.getX() >= 48 && p.getX() <= 49 && p.getZ() >= 4 && p.getZ() <= 5), "over the footbridge: " + out.range());
			bound(h, "shore to the tree", tookOut[0], SHORE_OUT_BOUND);
		});
		seq = walk(h, seq, v, null, walk, camp, back, tookBack, "shore back to the camp");
		seq = seq.thenExecute(() -> {
			back.assertDryAndOnTheSurface(h, "back");
			h.assertTrue(back.any(p -> p.getX() >= 48 && p.getX() <= 49 && p.getZ() >= 4 && p.getZ() <= 5), "back over the footbridge: " + back.range());
			bound(h, "shore back to the camp", tookBack[0], SHORE_BACK_BOUND);
		});
		seq = walk(h, seq, s, new BlockPos(40, -1, 62), swimmer, camp.east(2), fromTheLake, tookSwim, "out of the lake to the camp");
		seq.thenExecute(() -> {
			int firstDry = -1;
			for (int i = 0; i < fromTheLake.path.size(); i++) if (fromTheLake.path.get(i).getY() >= 0 && fromTheLake.path.get(i).getZ() <= 54) { firstDry = i; break; }
			h.assertTrue(firstDry > 0, "it started in the lake and got out: " + fromTheLake.range());
			h.assertTrue(fromTheLake.path.get(0).getZ() >= 55, "started in the lake: " + fromTheLake.path.get(0));
			int wetAfter = 0;
			for (int i = firstDry; i < fromTheLake.path.size(); i++) if (fromTheLake.path.get(i).getZ() >= 55) wetAfter++;
			h.assertTrue(wetAfter == 0, "back in the lake after it got out: " + wetAfter + " ticks; " + fromTheLake.range());
			bound(h, "out of the lake to the camp", tookSwim[0], SHORE_SWIM_OUT_BOUND);
			finish(h);
		});
	}

	// ---- a corner boxed in by chests ---------------------------------------------------------------------------------------------------

	/**
	 * A closed plank room (x 40..48, z 30..38, door at (44, 0, 30)) with a chest along each side of its south-east corner, (46, 0, 37) and
	 * (47, 0, 36), so the corner cell (47, 0, 37) is boxed in: the way out is over a chest (a step up of 14/16 of a block). The walker
	 * starts in the corner, as a deposit walker did in Kees's Storage, and walks out of the door to (10, 0, 34). Minecraft's own walker
	 * jumps onto the chest only when the route's node aims at the chest's top.
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_chests", structure = WALK_YARD, skyAccess = true, maxTicks = 2000)
	public void outOfACornerBoxedInByChests(GameTestHelper h) {
		Leg leg = new Leg();
		WalkTo walk = new WalkTo();
		Villager[] v = new Villager[1];
		long[] took = {-1};
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			walls(h, 40, 30, 48, 38, 0, 2, Blocks.OAK_PLANKS);
			fill(h, 40, 3, 30, 48, 3, 38, Blocks.OAK_PLANKS);
			door(h, 44, 0, 30, Direction.NORTH);
			set(h, new BlockPos(46, 0, 37), Blocks.CHEST.defaultBlockState());
			set(h, new BlockPos(47, 0, 36), Blocks.CHEST.defaultBlockState());
		});
		seq = walk(h, seq, v, new BlockPos(47, 0, 37), walk, new BlockPos(10, 0, 34), leg, took, "chests");
		seq.thenExecute(() -> {
			h.assertTrue(leg.any(p -> p.getX() == 44 && p.getZ() == 30), "out at the door: " + leg.range());
			bound(h, "chests", took[0], CHESTS_BOUND);
			finish(h);
		});
	}

	// ---- two walkers going opposite ways (#79 phase 3) ---------------------------------------------------------------------------------

	/**
	 * Measured bounds for the two-walker scenes, in ticks from the start until both have arrived (measured 2026-12-14): the road 525, the
	 * bridge one wide 542 (one waits about 120 ticks). About half again, for a busy server.
	 */
	static final int ROAD_PAIR_BOUND = 800, BRIDGE_PAIR_BOUND = 820;
	/**
	 * The doorway one step up (#59/#67): the ticks until both are through, and the longest either may stand still (the waiter beside the
	 * way while the other comes through). Measured 174 ticks, standing still 20 and 35 (2026-12-18); before the fix 371 ticks, standing still
	 * 220 and 246 (both waited out the 240-tick wait).
	 */
	static final int DOOR_PAIR_BOUND = 270, DOOR_PAIR_STALL = 100;
	/** A walker that has not moved 0.3 blocks for this many ticks has stalled (head-on against the other one). */
	static final int PAIR_STALL_TICKS = 30;

	/**
	 * A cobblestone road two wide (z 30 and 31) runs west to east across the ringed yard. One walker goes east along it from (10, 0, 30) to
	 * (80, 0, 30), the other west from (80, 0, 30) to (10, 0, 30): the same cells the other way. Each walks its own line across the road
	 * (#93); the two walkers' ids are picked so that both lines lie on the right of the direction of travel ({@code idWithLine}), so each
	 * keeps to the lane on its right and they pass a lane apart (never within {@code BlockingContacts.NEAR}, 0.8 blocks) without either
	 * stopping (never {@link #PAIR_STALL_TICKS} without moving), and both arrive. Before walkers had lanes they walked down the same cells and
	 * through each other (0.05 blocks apart). Two walkers whose lines are the same lane are passed by stepping aside ({@code Passing}).
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_road_pair", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void twoWalkersPassOnATwoWideRoad(GameTestHelper h) {
		Pair pair = new Pair();
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			fill(h, 2, -1, 30, 93, -1, 31, Blocks.COBBLESTONE);
		});
		java.util.UUID east = VillageWalkGameTests.idWithLine(h, true, 2, 30, 93, 31, java.util.Set.of());
		java.util.UUID west = VillageWalkGameTests.idWithLine(h, true, 2, 30, 93, 31, java.util.Set.of(east));
		pair.ids(east, west);
		seq = pair.walk(h, seq, new BlockPos(10, 0, 30), new BlockPos(80, 0, 30), new BlockPos(80, 0, 30), new BlockPos(10, 0, 30), "road");
		seq.thenExecute(() -> {
			h.assertTrue(pair.a.wet == 0 && pair.b.wet == 0, "ticks in the water: " + pair.a.wet + ", " + pair.b.wet);
			h.assertTrue(pair.stall[0] < PAIR_STALL_TICKS && pair.stall[1] < PAIR_STALL_TICKS,
					"a walker stood still for " + pair.stall[0] + " and " + pair.stall[1] + " ticks (at " + pair.stallAt[0] + ", " + pair.stallAt[1] + ")");
			pair.assertApart(h);
			bound(h, "two walkers on a road two wide", pair.took, ROAD_PAIR_BOUND);
			finish(h);
		});
	}

	/**
	 * A river 16 wide (x 40..55) crosses the ringed yard; its only crossing is a plank bridge one wide at z 30. One walker goes east over it
	 * from (20, 0, 30) to (75, 0, 30), the other west from (75, 0, 30) to (20, 0, 30). There is no room to pass on the bridge: one waits
	 * before it, beside the way, until the other is over, then crosses. They never come within 0.8 blocks of each other (before the
	 * waiting rule they met on the bridge and squeezed through each other, 0.04 blocks apart). Both arrive, neither in the water.
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_bridge_pair", structure = WALK_YARD, skyAccess = true, maxTicks = 4000)
	public void twoWalkersMeetAtABridgeOneWide(GameTestHelper h) {
		Pair pair = new Pair();
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			river(h, 40, 55, 1, 78);
			bridge(h, 40, 55, 30, 30);
		});
		seq = pair.walk(h, seq, new BlockPos(20, 0, 30), new BlockPos(75, 0, 30), new BlockPos(75, 0, 30), new BlockPos(20, 0, 30), "bridge");
		seq.thenExecute(() -> {
			h.assertTrue(pair.a.wet == 0 && pair.b.wet == 0, "ticks in the water: " + pair.a.wet + ", " + pair.b.wet);
			h.assertTrue(pair.a.any(p -> p.getX() >= 40 && p.getX() <= 55 && p.getZ() == 30), "the first over the bridge: " + pair.a.range());
			h.assertTrue(pair.b.any(p -> p.getX() >= 40 && p.getX() <= 55 && p.getZ() == 30), "the second over the bridge: " + pair.b.range());
			pair.assertApart(h);
			bound(h, "two walkers at a bridge one wide", pair.took, BRIDGE_PAIR_BOUND);
			finish(h);
		});
	}

	/**
	 * #59/#67: a worker reloaded (its entity saved and loaded again, as at a world load or a rejoin) walks out of a room whose floor is one
	 * step up from the ground outside, through its one door, while another walker comes in through the same door. The reload gave the worker
	 * inside a new, higher entity id, so the one outside has the lower id and goes first. The two met with each on the cell just before the
	 * doorway, each took the other for one that had already come through it, and both waited until the wait ran out (240 ticks, measured
	 * 220 and 246 standing still, 371 ticks in all; in a mine the same wait came round again for a whole morning). Now the one outside comes
	 * in and the reloaded one waits beside the way until it is through: neither stands still for {@link #DOOR_PAIR_STALL} ticks.
	 */
	@GameTest(environment = "villageheart-gametest:walk3d_door_pair", structure = WALK_YARD, skyAccess = true, maxTicks = 3000)
	public void reloadedWorkerAndAnotherMeetInDoorwayOneStepUp(GameTestHelper h) {
		Pair pair = new Pair();
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 94, 78);
			ring(h, 0, 0, 95, 79, 1);
			fill(h, 40, 0, 30, 48, 0, 38, Blocks.OAK_PLANKS); // the floor, one step up from the ground outside
			walls(h, 40, 30, 48, 38, 1, 3, Blocks.OAK_PLANKS);
			fill(h, 40, 4, 30, 48, 4, 38, Blocks.OAK_PLANKS);
			door(h, 44, 1, 30, Direction.NORTH);
		});
		// the walker inside is spawned first and then reloaded: its id is now the higher one
		seq = pair.walk(h, seq, new BlockPos(44, 0, 22), new BlockPos(44, 1, 36), new BlockPos(44, 1, 35), new BlockPos(44, 0, 20), "door pair", true);
		seq.thenExecute(() -> {
			h.assertTrue(pair.va.getId() < pair.vb.getId(), "the reloaded walker has the higher id");
			h.assertTrue(pair.a.any(p -> p.getX() == 44 && p.getZ() == 30) && pair.b.any(p -> p.getX() == 44 && p.getZ() == 30), "both through the door");
			h.assertTrue(pair.stall[0] < DOOR_PAIR_STALL && pair.stall[1] < DOOR_PAIR_STALL,
					"a walker stood still for " + pair.stall[0] + " and " + pair.stall[1] + " ticks (at " + pair.stallAt[0] + ", " + pair.stallAt[1] + ")");
			bound(h, "a reloaded worker and another in a doorway one step up", pair.took, DOOR_PAIR_BOUND);
			finish(h);
		});
	}

	/** Two walkers walked at once, each by its own {@link WalkTo}: their legs, the longest each stood still, and the ticks until both arrived. */
	static final class Pair {
		final Leg a = new Leg(), b = new Leg();
		final WalkTo wa = new WalkTo(), wb = new WalkTo();
		Villager va, vb;
		long took = -1;
		final long[] stall = new long[2];
		final String[] stallAt = {"-", "-"};
		private final net.minecraft.world.phys.Vec3[] anchor = new net.minecraft.world.phys.Vec3[2];
		private final long[] anchorAt = new long[2];
		private final boolean[] done = new boolean[2];
		/** Blocking contacts between the two while both walk ({@link dev.villageheart.core.sim.BlockingContacts}), and the closest they came. */
		final dev.villageheart.core.sim.BlockingContacts contacts = new dev.villageheart.core.sim.BlockingContacts();
		double closest = Double.MAX_VALUE;

		/** The two walkers' ids (their own lines across a road), when the scene needs them fixed; random otherwise. */
		private java.util.UUID idA, idB;

		void ids(java.util.UUID a, java.util.UUID b) {
			idA = a;
			idB = b;
		}

		GameTestSequence walk(GameTestHelper h, GameTestSequence seq, BlockPos fromA, BlockPos toA, BlockPos fromB, BlockPos toB, String what) {
			return walk(h, seq, fromA, toA, fromB, toB, what, false);
		}

		/** Same; with {@code reloadB} the second walker is spawned first and then reloaded (saved and loaded again: a new, higher id). */
		GameTestSequence walk(GameTestHelper h, GameTestSequence seq, BlockPos fromA, BlockPos toA, BlockPos fromB, BlockPos toB, String what, boolean reloadB) {
			long[] t0 = {0};
			seq = seq.thenExecute(() -> {
				if (reloadB) {
					// spawned first, then reloaded (its UUID stays; its entity id is now the higher one)
					Villager first = idB == null ? walker(h, fromB) : walker(h, fromB, idB);
					va = hiredLike(idA == null ? walker(h, fromA) : walker(h, fromA, idA));
					Villager again = LumberTestSupport.reloadEntity(h.getLevel(), first);
					again.getBrain().removeAllBehaviors(); // a loaded villager gets its vanilla brain back: walked by the test's WalkTo only
					again.getNavigation().stop();
					vb = hiredLike(again);
				} else {
					va = hiredLike(idA == null ? walker(h, fromA) : walker(h, fromA, idA));
					vb = hiredLike(idB == null ? walker(h, fromB) : walker(h, fromB, idB));
				}
				t0[0] = h.getLevel().getGameTime();
				wa.begin(h.absolutePos(toA), 1.5, t0[0]);
				wb.begin(h.absolutePos(toB), 1.5, t0[0]);
			});
			return seq.thenWaitUntil(() -> {
				long now = h.getLevel().getGameTime();
				step(h, 0, va, wa, a, now, what);
				step(h, 1, vb, wb, b, now, what);
				if (!done[0] && !done[1]) closest = Math.min(closest, Math.hypot(va.getX() - vb.getX(), va.getZ() - vb.getZ()));
				contacts.tick(now, java.util.List.of(new dev.villageheart.core.sim.BlockingContacts.Walker("a", va.getX(), va.getY(), va.getZ(), !done[0]),
						new dev.villageheart.core.sim.BlockingContacts.Walker("b", vb.getX(), vb.getY(), vb.getZ(), !done[1])));
				if (done[0] && done[1] && took < 0) dev.villageheart.VillageHeart.LOG.info("[walk3d] {}: closest {} blocks, {} blocking contacts, stood still {} and {} ticks",
						what, Math.round(closest * 100) / 100.0, contacts.total(), stall[0], stall[1]);
				if (done[0] && done[1] && took < 0) took = now - t0[0];
				h.assertTrue(done[0] && done[1], what + ": walking, at " + rel(h, va) + " and " + rel(h, vb) + " after " + (now - t0[0]) + " ticks");
			});
		}

		/** They never walked into each other: never closer than a blocking contact's distance while both walked, and no blocking contact. */
		void assertApart(GameTestHelper h) {
			h.assertTrue(closest >= dev.villageheart.core.sim.BlockingContacts.NEAR, "the two came within " + Math.round(closest * 100) / 100.0 + " blocks");
			h.assertTrue(contacts.total() == 0, "blocking contacts: " + contacts.total());
		}

		private void step(GameTestHelper h, int i, Villager v, WalkTo walk, Leg leg, long now, String what) {
			if (done[i]) return;
			WalkTo.State st = walk.tick(v, now);
			leg.observe(h, v, st, walk);
			h.assertTrue(leg.gaveUp.isEmpty(), what + ": gave up " + leg.gaveUp);
			if (st == WalkTo.State.ARRIVED) {
				done[i] = true;
				v.getNavigation().stop();
				return;
			}
			if (anchor[i] == null || v.position().distanceTo(anchor[i]) >= 0.3) {
				anchor[i] = v.position();
				anchorAt[i] = now;
			} else if (now - anchorAt[i] > stall[i]) {
				stall[i] = now - anchorAt[i];
				stallAt[i] = rel(h, v).toShortString();
			}
		}
	}

	// ---- walking ----------------------------------------------------------------------------------------------------------------------

	/**
	 * One walk: a walker spawned at {@code from} (or the one in {@code v[0]} when {@code from} is null) walks to {@code target} (reach
	 * 1.5) until it arrives; {@code took[0]} is how many ticks that took. It must never give up.
	 */
	static GameTestSequence walk(GameTestHelper h, GameTestSequence seq, Villager[] v, BlockPos from, WalkTo walk, BlockPos target, Leg leg, long[] took,
			String what) {
		long[] t0 = {0};
		seq = seq.thenExecute(() -> {
			if (from != null) v[0] = hiredLike(walker(h, from));
			t0[0] = h.getLevel().getGameTime();
			walk.begin(h.absolutePos(target), 1.5, t0[0]);
		});
		return seq.thenWaitUntil(() -> {
			long now = h.getLevel().getGameTime();
			h.assertTrue(v[0] != null, "no walker: an earlier step failed");
			WalkTo.State st = walk.tick(v[0], now);
			leg.observe(h, v[0], st, walk);
			h.assertTrue(leg.gaveUp.isEmpty(), what + ": gave up " + leg.gaveUp);
			if (st == WalkTo.State.ARRIVED && took[0] < 0) took[0] = now - t0[0];
			h.assertTrue(st == WalkTo.State.ARRIVED, what + ": walking, at " + rel(h, v[0]) + " after " + (now - t0[0]) + " ticks");
		});
	}

	/**
	 * The walker gets back the two core behaviours every hired villager has: it opens wooden doors on its path (vanilla's
	 * {@code InteractWithDoor}, which reads the PATH memory the walk publishes) and floats in the water instead of sinking.
	 */
	private static Villager hiredLike(Villager v) {
		v.getBrain().addActivity(Activity.CORE, 0, ImmutableList.<net.minecraft.world.entity.ai.behavior.BehaviorControl<? super Villager>>of(InteractWithDoor.create(), new Swim<Villager>(0.8F)));
		return v;
	}

	/** Logs the measured ticks of a walk and asserts the bound. */
	static void bound(GameTestHelper h, String what, long took, int bound) {
		dev.villageheart.VillageHeart.LOG.info("[walk3d] {}: arrived after {} ticks (bound {})", what, took, bound);
		h.assertTrue(took >= 0 && took <= bound, what + ": arrived after " + took + " ticks, bound " + bound);
	}

	// ---- building -------------------------------------------------------------------------------------------------------------------

	/** Four walls of {@code block} round x0..x1, z0..z1, from y0 to y1. */
	static void walls(GameTestHelper h, int x0, int z0, int x1, int z1, int y0, int y1, Block block) {
		fill(h, x0, y0, z0, x1, y1, z0, block);
		fill(h, x0, y0, z1, x1, y1, z1, block);
		fill(h, x0, y0, z0, x0, y1, z1, block);
		fill(h, x1, y0, z0, x1, y1, z1, block);
	}

	/** A closed oak door, its lower half at (x, y, z). */
	static void door(GameTestHelper h, int x, int y, int z, Direction facing) {
		BlockState d = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing);
		set(h, new BlockPos(x, y, z), d.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		set(h, new BlockPos(x, y + 1, z), d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}
}
