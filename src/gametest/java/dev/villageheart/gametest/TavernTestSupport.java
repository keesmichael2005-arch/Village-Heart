package dev.villageheart.gametest;

import dev.villageheart.core.Tier;
import dev.villageheart.core.building.BuildingType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * Helpers for the Tavern GameTests (#116). Each test has its own environment {@code tavern_<name>}, the {@code yard} structure with sky
 * access, {@link BuildingTestSupport#begin} first (bell at (1, 1, 1), the Heart beside it) and {@code VillageTestSupport.done} last.
 *
 * <p>The tavern is a {@link BuildingTestSupport#room} of 6 x 5 at {@link #ORIGIN} (floor 30): door in the north wall at interior x 2, two
 * tables (oak fence and oak pressure plate) at interior (1, 2) and (4, 2), the note block and the jukebox against the south wall, a lantern
 * in the north-west corner.
 */
public final class TavernTestSupport {
	private TavernTestSupport() {}

	public static final BlockPos ORIGIN = new BlockPos(8, 0, 16);
	public static final int W = 6, D = 5;
	public static final BlockPos TABLE_A = BuildingTestSupport.inside(ORIGIN, 1, 0, 2);
	public static final BlockPos TABLE_B = BuildingTestSupport.inside(ORIGIN, 4, 0, 2);
	public static final BlockPos NOTE_BLOCK = BuildingTestSupport.inside(ORIGIN, 0, 0, 4);
	public static final BlockPos JUKEBOX = BuildingTestSupport.inside(ORIGIN, 5, 0, 4);
	public static final BlockPos LANTERN = BuildingTestSupport.inside(ORIGIN, 0, 0, 0);

	/** Beds in the open yard, one per villager of the evening tests (foot here, head to the south). */
	public static final BlockPos[] BEDS = {new BlockPos(22, 1, 4), new BlockPos(24, 1, 4), new BlockPos(26, 1, 4), new BlockPos(28, 1, 4)};
	/** Where the evening tests' villagers start, and their job blocks (composters). */
	public static final BlockPos[] STARTS = {new BlockPos(4, 1, 8), new BlockPos(5, 1, 9), new BlockPos(6, 1, 8), new BlockPos(7, 1, 9)};
	public static final BlockPos[] JOB_BLOCKS = {new BlockPos(2, 1, 12), new BlockPos(3, 1, 12), new BlockPos(4, 1, 12), new BlockPos(5, 1, 12)};

	public static String env(String name) { return "villageheart-gametest:tavern_" + name; }

	/** Builds the tavern room with {@code tables} tables (0..2) and returns its marker position (not placed yet). */
	public static BlockPos room(GameTestHelper h, int tables) {
		BlockPos marker = BuildingTestSupport.room(h, ORIGIN, W, D);
		BlockPos[] at = {TABLE_A, TABLE_B};
		for (int i = 0; i < tables; i++) table(h, at[i]);
		h.setBlock(NOTE_BLOCK, Blocks.NOTE_BLOCK);
		h.setBlock(JUKEBOX, Blocks.JUKEBOX);
		h.setBlock(LANTERN, Blocks.LANTERN);
		return marker;
	}

	/** A table: an oak fence with an oak pressure plate on it. */
	public static void table(GameTestHelper h, BlockPos fence) {
		h.setBlock(fence, Blocks.OAK_FENCE);
		h.setBlock(fence.above(), Blocks.OAK_PRESSURE_PLATE);
	}

	/** The spots round both tables (north, east, south and west of each fence), relative. */
	public static java.util.List<BlockPos> spots() {
		java.util.List<BlockPos> out = new java.util.ArrayList<>();
		for (BlockPos t : new BlockPos[] {TABLE_A, TABLE_B}) {
			for (net.minecraft.core.Direction d : new net.minecraft.core.Direction[] {net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST,
					net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST}) out.add(t.relative(d));
		}
		return out;
	}

	/** The spot (relative) the villager stands on, within 0.7 blocks across and half a block down or up to a hop above, or null. */
	public static BlockPos spotOf(GameTestHelper h, net.minecraft.world.entity.npc.villager.Villager v) {
		for (BlockPos s : spots()) {
			net.minecraft.world.phys.Vec3 c = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(s));
			double dx = v.getX() - c.x, dz = v.getZ() - c.z;
			double dy = v.getY() - c.y;
			if (dx * dx + dz * dz <= 0.49 && dy > -0.5 && dy < 1.3) return s; // listeners hop now and then while someone plays
		}
		return null;
	}

	/** True when the villager stands inside the tavern room. */
	public static boolean inTavern(GameTestHelper h, net.minecraft.world.entity.npc.villager.Villager v) {
		BlockPos lo = h.absolutePos(ORIGIN.offset(1, 1, 1));
		return v.getX() >= lo.getX() && v.getX() <= lo.getX() + W && v.getZ() >= lo.getZ() && v.getZ() <= lo.getZ() + D
				&& v.getY() >= lo.getY() - 0.5 && v.getY() <= lo.getY() + 2;
	}

	/**
	 * The evening scene: claim, a plank floor over the yard, Village tier, the tavern ({@code tavern} false: none), a bed per villager, no
	 * performer tonight. The day clock stops. Ends when the tavern's marker is green.
	 */
	public static net.minecraft.gametest.framework.GameTestSequence evening(GameTestHelper h, boolean tavern) {
		WorkerTestSupport.begin(h);
		BlockPos[] marker = new BlockPos[1];
		var seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			dev.villageheart.worker.job.WalkTo.setRouteAllForTest(false);
			// no performer unless a test asks for one: on a performer night (1 in 3) a lone goer would leave its table for the note block
			dev.villageheart.tavern.TavernMusicSystem.setPerformerNightForTest(false);
			h.getLevel().getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, h.getLevel().getServer());
			WorkerTestSupport.floor(h, 0, 2, 31, 31);
			WorkerTestSupport.floor(h, 5, 0, 31, 1);
			for (BlockPos b : BEDS) WorkerTestSupport.bed(h, b);
			for (BlockPos j : JOB_BLOCKS) h.setBlock(j, Blocks.COMPOSTER);
			if (tavern) marker[0] = tavern(h, 2);
			at(h, 3000);
		});
		if (tavern) seq = seq.thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, marker[0], dev.villageheart.block.MarkerStatus.VALID));
		seq = seq.thenWaitUntil(() -> {
			for (BlockPos b : BEDS) h.assertTrue(WorkerTestSupport.poiPresent(h, b.south()), "the bed's POI at " + b.south());
		});
		return seq;
	}

	/**
	 * A hired farmer at {@link #STARTS}[i] who goes to the tavern tonight ({@code goes}) or home. Its home is bed {@link #BEDS}[i], taken at
	 * once: left to find a bed by itself it may take one of a neighbouring test's structure, out of reach.
	 */
	public static net.minecraft.world.entity.npc.villager.Villager worker(GameTestHelper h, int i, boolean goes) {
		var v = WorkerTestSupport.spawnVillager(h, STARTS[i]);
		WorkerTestSupport.hireDirect(h, v, dev.villageheart.core.worker.JobType.FARMER, JOB_BLOCKS[i]);
		BlockPos head = h.absolutePos(BEDS[i].south());
		h.assertTrue(dev.villageheart.needs.BedPoi.take(h.getLevel(), head), "bed " + i + " taken");
		v.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME,
				net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), head));
		dev.villageheart.tavern.Taverns.setGoesForTest(v.getUUID(), goes);
		return v;
	}

	/** The Farmhouse of the tool tests: a 5 x 4 room at {@link WorkerTestSupport#ORIGIN_A} with one composter and one chest, its marker placed. */
	public static BlockPos farmhouse(GameTestHelper h) {
		BlockPos marker = WorkerTestSupport.farmhouse(h, WorkerTestSupport.ORIGIN_A, 1);
		BuildingTestSupport.placeMarker(h, BuildingType.FARMHOUSE, marker, Direction.NORTH);
		return marker;
	}

	/**
	 * A farmer hired the usual way into {@link #farmhouse}, so it owns the Farmhouse chest, at {@link #STARTS}[i], with an iron hoe in its
	 * tool slot; its home is bed {@link #BEDS}[i] and it goes to the tavern tonight ({@code goes}) or home.
	 */
	public static net.minecraft.world.entity.npc.villager.Villager farmerWithHoe(GameTestHelper h, int i, boolean goes) {
		var v = WorkerTestSupport.spawnVillager(h, STARTS[i]);
		var r = dev.villageheart.worker.Workers.hire(h.getLevel(), v, dev.villageheart.core.worker.JobType.FARMER, java.util.Optional.empty());
		h.assertTrue(r instanceof dev.villageheart.worker.HireResult.Hired, "the farmer was hired: " + r);
		h.assertTrue(!dev.villageheart.worker.pocket.Pockets.ownContainers(h.getLevel().getServer(), v).isEmpty(), "the farmer owns the chest");
		BlockPos head = h.absolutePos(BEDS[i].south());
		h.assertTrue(dev.villageheart.needs.BedPoi.take(h.getLevel(), head), "bed " + i + " taken");
		v.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME,
				net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), head));
		dev.villageheart.tavern.Taverns.setGoesForTest(v.getUUID(), goes);
		v.getInventory().setItem(dev.villageheart.core.job.PocketRules.TOOL_SLOT, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HOE));
		h.assertTrue(dev.villageheart.worker.pocket.Pockets.holdingTool(v), "the hoe is the farmer's tool");
		return v;
	}

	/** Iron hoes in the worker's own chest. */
	public static int hoesInChest(GameTestHelper h, net.minecraft.world.entity.npc.villager.Villager v) {
		int n = 0;
		for (net.minecraft.world.Container c : dev.villageheart.worker.pocket.Pockets.ownContainers(h.getLevel().getServer(), v)) {
			for (int s = 0; s < c.getContainerSize(); s++) if (c.getItem(s).is(net.minecraft.world.item.Items.IRON_HOE)) n += c.getItem(s).getCount();
		}
		return n;
	}

	/** Sets the time of day within the current day (the GameTests share one clock: never cross a day). */
	public static void at(GameTestHelper h, long timeOfDay) {
		long day = h.getLevel().getDayTime() / dev.villageheart.core.Balance.DAY_TICKS;
		h.getLevel().setDayTime(day * dev.villageheart.core.Balance.DAY_TICKS + timeOfDay);
	}

	public static boolean active(net.minecraft.world.entity.npc.villager.Villager v, net.minecraft.world.entity.schedule.Activity a) {
		return v.getBrain().isActive(a);
	}

	public static String what(GameTestHelper h, net.minecraft.world.entity.npc.villager.Villager v) {
		return WorkerTestSupport.describeWorker(h, v) + " spot=" + spotOf(h, v) + " inTavern=" + inTavern(h, v);
	}

	/** End of an evening test. */
	public static void finish(GameTestHelper h) {
		dev.villageheart.tavern.Taverns.resetForTests();
		WorkerTestSupport.end(h);
		VillageTestSupport.done(h);
	}

	/** Village tier, the tavern room, its marker placed. Returns the marker. */
	public static BlockPos tavern(GameTestHelper h, int tables) {
		BuildingTestSupport.setTier(h, Tier.VILLAGE);
		BlockPos marker = room(h, tables);
		BuildingTestSupport.placeMarker(h, BuildingType.TAVERN, marker, Direction.NORTH);
		return marker;
	}
}
