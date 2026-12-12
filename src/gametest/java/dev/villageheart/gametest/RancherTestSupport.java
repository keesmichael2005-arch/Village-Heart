package dev.villageheart.gametest;

import dev.villageheart.block.JobBlocks;
import dev.villageheart.block.MarkerStatus;
import dev.villageheart.core.Balance;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.building.JobBlockType;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.worker.HireResult;
import dev.villageheart.worker.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.phys.AABB;

/**
 * Helpers for the rancher GameTests (#61). Rules (docs/TESTING.md): own environment per test ({@code ranch_<name>}), the {@code yard}
 * structure with {@code skyAccess}, {@link #scene} first, {@code VillageTestSupport.done} + {@code WorkerTestSupport.end} last.
 *
 * <p><b>The scene.</b> A stone floor (y -1) under the whole yard; a Barn room ({@link #BARN}: a Feed Trough and the rancher's chest), a
 * Storage room ({@link #STORE}, two chests), and south of them a 6 x 6 pen (36 floor blocks, a limit of 9) closed by an oak fence with a
 * fence gate in its north side. The Pen marker hangs on the north fence, facing north.
 */
public final class RancherTestSupport {
	private RancherTestSupport() {}

	public static String env(String name) { return "villageheart-gametest:ranch_" + name; }

	public static final BlockPos BARN = WorkerTestSupport.ORIGIN_A;
	public static final BlockPos STORE = WorkerTestSupport.ORIGIN_B;
	/** The pen's floor: x 9..14, z 16..21 (y 0 is where the animals stand). */
	public static final int PEN_X0 = 9, PEN_Z0 = 16, PEN_SIZE = 6;
	public static final BlockPos GATE = new BlockPos(11, 0, PEN_Z0 - 1);
	public static final BlockPos PEN_MARKER = new BlockPos(13, 0, PEN_Z0 - 2);

	public static BlockPos barnMarker() { return BuildingTestSupport.markerPos(BARN, 5); }

	public static BlockPos storeMarker() { return BuildingTestSupport.markerPos(STORE, 5); }

	public static BlockPos trough() { return BuildingTestSupport.inside(BARN, 0, 0, 0); }

	public static BlockPos barnChest() { return BuildingTestSupport.inside(BARN, 4, 0, 3); }

	public static BlockPos storeChest() { return BuildingTestSupport.inside(STORE, 0, 0, 3); }

	public static BlockPos spawnSpot() { return BuildingTestSupport.inside(BARN, 2, 0, 1); }

	/** A floor cell of the pen, by column (0..5) and row (0..5). */
	public static BlockPos inPen(int i, int k) { return new BlockPos(PEN_X0 + i, 0, PEN_Z0 + k); }

	// ---- building -----------------------------------------------------------------------------------

	public static void floor(GameTestHelper h) {
		for (int x = 0; x <= 31; x++) for (int z = 0; z <= 31; z++) {
			for (int y = -3; y <= -1; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
			if (z >= 12) for (int y = 0; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
		}
	}

	/** The oak fence ring around the pen floor at y 0, a closed gate in the north side, every fence joined to its neighbours. */
	public static void fence(GameTestHelper h) {
		List<BlockPos> ring = new ArrayList<>();
		for (int x = PEN_X0 - 1; x <= PEN_X0 + PEN_SIZE; x++) {
			ring.add(new BlockPos(x, 0, PEN_Z0 - 1));
			ring.add(new BlockPos(x, 0, PEN_Z0 + PEN_SIZE));
		}
		for (int z = PEN_Z0; z < PEN_Z0 + PEN_SIZE; z++) {
			ring.add(new BlockPos(PEN_X0 - 1, 0, z));
			ring.add(new BlockPos(PEN_X0 + PEN_SIZE, 0, z));
		}
		for (BlockPos p : ring) {
			if (p.equals(GATE)) h.setBlock(p, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
			else h.setBlock(p, Blocks.OAK_FENCE);
		}
		var level = h.getLevel();
		for (BlockPos p : ring) {
			BlockPos abs = h.absolutePos(p);
			level.setBlock(abs, Block.updateFromNeighbourShapes(level.getBlockState(abs), level, abs), Block.UPDATE_CLIENTS);
		}
	}

	public static void buildBarn(GameTestHelper h) {
		BuildingTestSupport.room(h, BARN, 5, 4);
		h.setBlock(trough(), JobBlocks.BLOCKS.get(JobBlockType.FEED_TROUGH));
		h.setBlock(barnChest(), Blocks.CHEST);
		h.setBlock(BuildingTestSupport.inside(BARN, 2, 0, 3), Blocks.TORCH);
	}

	public static void buildStorage(GameTestHelper h) {
		BuildingTestSupport.room(h, STORE, 5, 4);
		h.setBlock(storeChest(), Blocks.CHEST);
		h.setBlock(BuildingTestSupport.inside(STORE, 4, 0, 3), Blocks.CHEST);
		h.setBlock(BuildingTestSupport.inside(STORE, 2, 0, 3), Blocks.TORCH);
	}

	/** Torches every 4 blocks on the yard floor away from the rooms and the pen, so no hostile spawns in a long test. */
	public static void lightYard(GameTestHelper h) {
		for (int x = 0; x <= 31; x += 4) for (int z = 0; z <= 31; z += 4) {
			boolean rooms = x >= 7 && x <= 26 && z >= 2 && z <= 11;
			boolean pen = x >= PEN_X0 - 2 && x <= PEN_X0 + PEN_SIZE + 1 && z >= PEN_Z0 - 3 && z <= PEN_Z0 + PEN_SIZE + 1;
			if (!rooms && !pen) h.setBlock(new BlockPos(x, 0, z), Blocks.TORCH);
		}
	}

	/** Spawns {@code n} adult animals of {@code type} on the pen floor, kept (never despawn). */
	public static List<Animal> animals(GameTestHelper h, EntityType<? extends Animal> type, int n) {
		List<Animal> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			Animal a = h.spawn(type, inPen(1 + (i % 4), 1 + (i / 4)));
			a.setPersistenceRequired();
			a.setAge(0);
			out.add(a);
		}
		return out;
	}

	/**
	 * Claim (Village tier), floor, Barn, Storage, a fenced pen with {@code animals} adult {@code type}s, the three markers; the sequence
	 * ends when Barn, Storage and Pen are valid and the pen is linked to the Barn.
	 */
	public static GameTestSequence scene(GameTestHelper h, EntityType<? extends Animal> type, int animals) {
		return BuildingTestSupport.begin(h).thenExecute(() -> {
			LumberTestSupport.sweepStrayTrees(h, 48);
			floor(h);
			buildBarn(h);
			buildStorage(h);
			fence(h);
			lightYard(h);
			BuildingTestSupport.setTier(h, dev.villageheart.core.Tier.VILLAGE);
			animals(h, type, animals);
			BuildingTestSupport.placeMarker(h, BuildingType.BARN, barnMarker(), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.STORAGE, storeMarker(), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.PEN, PEN_MARKER, Direction.NORTH);
		}).thenWaitUntil(() -> {
			BuildingTestSupport.assertStatus(h, barnMarker(), MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, storeMarker(), MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, PEN_MARKER, MarkerStatus.VALID);
			h.assertValueEqual(BuildingTestSupport.loc(h, barnMarker()), BuildingTestSupport.record(h, PEN_MARKER).orElseThrow().link(), "the pen is linked to the Barn");
		});
	}

	// ---- villagers, animals and items ---------------------------------------------------------------

	public static Villager hire(GameTestHelper h) {
		Villager v = WorkerTestSupport.spawnVillager(h, spawnSpot());
		HireResult r = Workers.hire(h.getLevel(), v, JobType.RANCHER, Optional.empty());
		h.assertTrue(r instanceof HireResult.Hired, "the rancher was hired: " + r);
		return v;
	}

	/** The start of a work day: the routine of a new morning. */
	public static void morning(GameTestHelper h) {
		long now = h.getLevel().getDayTime();
		long day = Math.floorDiv(now, (long) Balance.DAY_TICKS);
		h.getLevel().setDayTime((day + 1) * Balance.DAY_TICKS + Balance.WORK_START + 10);
	}

	/** The live animals in the pen: on its floor, or pushed up onto its fence for a moment (PenScanner.PenScan#holds). */
	public static List<Animal> penned(GameTestHelper h) {
		AABB box = new AABB(h.absolutePos(inPen(-1, -1))).expandTowards(PEN_SIZE + 1, 3, PEN_SIZE + 1);
		return h.getLevel().getEntitiesOfClass(Animal.class, box, Animal::isAlive);
	}

	public static long adults(GameTestHelper h) { return penned(h).stream().filter(a -> !a.isBaby()).count(); }

	public static long babies(GameTestHelper h) { return penned(h).stream().filter(Animal::isBaby).count(); }

	public static String census(GameTestHelper h) {
		return adults(h) + " adults, " + babies(h) + " babies, " + penned(h).stream().filter(Animal::isInLove).count() + " in love, "
				+ escaped(h) + " out of the pen";
	}

	/** Every live animal in the yard, in the pen or not (a calf can slip out of the gate while the rancher passes it). */
	public static List<Animal> inYard(GameTestHelper h) {
		AABB yard = new AABB(h.absolutePos(new BlockPos(0, -1, 0))).expandTowards(31, 6, 31);
		return h.getLevel().getEntitiesOfClass(Animal.class, yard, Animal::isAlive);
	}

	public static long yardAdults(GameTestHelper h) { return inYard(h).stream().filter(a -> !a.isBaby()).count(); }

	public static long yardBabies(GameTestHelper h) { return inYard(h).stream().filter(Animal::isBaby).count(); }

	/** Animals in the yard that are not on the pen floor (walked out of an open gate). */
	public static long escaped(GameTestHelper h) { return inYard(h).size() - penned(h).size(); }

	/** Prints the pen's census every 200 ticks (the {@code [rancher]} log lines of a run). */
	public static void logCensus(GameTestHelper h, String test) {
		h.onEachTick(() -> {
			if (h.getTick() % 200 == 0) System.out.println("[rancher] " + test + " @" + h.getTick() + " day " + (h.getLevel().getDayTime() % 24000) + ": " + census(h));
			if (Boolean.getBoolean("villageheart.rancher.trace") && h.getTick() % 10 == 0 && h.getTick() < 1200) {
				List<Animal> in = penned(h);
				StringBuilder out = new StringBuilder();
				for (Animal a : inYard(h)) if (!in.contains(a)) out.append(' ').append(h.relativePos(a.blockPosition()));
				var gate = h.getBlockState(GATE);
				var villagers = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class,
						new AABB(h.absolutePos(BlockPos.ZERO)).expandTowards(31, 6, 31), v -> true);
				StringBuilder vs = new StringBuilder();
				for (var v : villagers) vs.append(' ').append(h.relativePos(v.blockPosition()));
				StringBuilder items = new StringBuilder();
				for (var i : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
						new AABB(h.absolutePos(new BlockPos(0, -2, 0))).expandTowards(31, 8, 31), e -> true)) {
					items.append(' ').append(i.getItem()).append('@').append(h.relativePos(i.blockPosition()));
				}
				System.out.println("[rancher] trace @" + h.getTick() + " gate " + gate + " out:" + out + " villagers:" + vs + " items:" + items);
			}
		});
	}

	public static void putInBarnChest(GameTestHelper h, int slot, ItemStack stack) { LumberTestSupport.putInChest(h, barnChest(), slot, stack); }

	public static void putInStorage(GameTestHelper h, ItemStack... stacks) { StockpileTestSupport.fill(h, storeChest(), stacks); }

	public static long stored(GameTestHelper h, Item item) { return dev.villageheart.stock.Stockpiles.count(h.getLevel().getServer(), item); }

	/** What the rancher carries of {@code item}. */
	public static int carried(Villager v, Item item) {
		int n = 0;
		var inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
		return n;
	}

	/** Discards the animals and loose items of the pen (they would outlive the test in the reused world). */
	public static void clearPen(GameTestHelper h) {
		AABB box = new AABB(h.absolutePos(new BlockPos(0, -1, 0))).expandTowards(31, 8, 31);
		for (var e : h.getLevel().getEntitiesOfClass(Animal.class, box, e -> true)) e.discard();
		for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box, e -> true)) e.discard();
	}
}
