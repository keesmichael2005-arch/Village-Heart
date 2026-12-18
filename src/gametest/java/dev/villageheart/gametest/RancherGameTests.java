package dev.villageheart.gametest;

import static dev.villageheart.gametest.RancherTestSupport.*;
import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;

import dev.villageheart.block.MarkerStatus;
import dev.villageheart.building.Buildings;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.building.Reason;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.worker.HireResult;
import dev.villageheart.worker.ModProfessions;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.AwayTrips;
import dev.villageheart.worker.ranch.RancherJob;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Layer 2: the Rancher (#61). Rules (docs/TESTING.md, "Rancher GameTests"): own environment per test ({@code ranch_<name>}), structure
 * {@code yard} with {@code skyAccess}, {@link RancherTestSupport#scene} first, {@code VillageTestSupport.done} + {@code WorkerTestSupport.end}
 * last, measured bounds. Tests log their tick counts ({@code [rancher] ...}).
 */
public class RancherGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	private static WorkerStatus status(GameTestHelper h, Villager v) { return LumberTestSupport.status(h, v); }

	private static void finish(GameTestHelper h) {
		clearPen(h);
		VillageTestSupport.done(h);
		end(h);
	}

	// ---- old saves ----------------------------------------------------------------------------------

	/**
	 * A Hunter from a save before #61, away on a trip (hidden: Invisible, Invulnerable, Silent, NoAI). Its worker data names the retired job
	 * and its profession is {@code villageheart:hunter}. When it loads it comes back up, visible and normal, at the spot it left from, with
	 * no job and no mod profession; it stays in the village and can be hired as a Rancher.
	 */
	@GameTest(environment = "villageheart-gametest:ranch_old_hunter", structure = YARD, skyAccess = true, maxTicks = 600)
	public void oldHunterBecomesJobless(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		BlockPos[] left = new BlockPos[1];
		GameTestSequence seq = scene(h, EntityType.COW, 2).thenExecute(() -> {
			ServerLevel level = h.getLevel();
			Villager old = hire(h);
			left[0] = old.blockPosition();
			HeartLocation site = BuildingTestSupport.loc(h, PEN_MARKER);
			AwayTrips.hide(level, old, "hunter", site, h.absolutePos(inPen(2, 2)).above(2));
			h.assertTrue(old.isInvisible() && old.isInvulnerable() && old.isNoAi() && old.isSilent(), "hidden like an away hunter");
			// what the save of an old world holds: the Hunter's worker data and profession
			TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
			old.saveWithoutId(out);
			CompoundTag tag = out.buildResult();
			CompoundTag attachments = tag.getCompound(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY).orElseThrow();
			attachments.getCompound("villageheart:worker").orElseThrow().putString("job", "hunter");
			tag.getCompound("VillagerData").orElseThrow().putString("profession", "villageheart:hunter");
			// the village record of the Hunter is dropped when the village loads (LegacySaveTest)
			VillageClaims.data(level.getServer()).update(s -> s.withoutWorker(old.getUUID()));
			old.discard();
			Entity e = EntityType.create(EntityType.VILLAGER, TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag),
					level, EntitySpawnReason.LOAD).orElseThrow();
			level.addFreshEntity(e);
			WorkerTestSupport.track((Villager) e);
			v[0] = (Villager) e;
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 5, "the old hunter comes back up", () -> h.assertTrue(!AwayTrips.isAway(v[0]), "still away"));
		seq.thenExecute(() -> {
			Villager x = v[0];
			h.assertTrue(x.isAlive() && !x.isRemoved(), "the villager stays in the world");
			h.assertTrue(!x.isInvisible() && !x.isInvulnerable() && !x.isNoAi() && !x.isSilent(), "visible and normal");
			h.assertTrue(!WorkerAttachments.isWorker(x), "no job any more");
			h.assertTrue(!ModProfessions.isModProfession(x.getVillagerData().profession()), "no mod profession: " + x.getVillagerData().profession());
			h.assertTrue(x.blockPosition().distManhattan(left[0]) <= 2, "back at its spot " + left[0] + ": " + x.blockPosition());
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).orElseThrow().worker(x.getUUID()).isEmpty(), "no worker record");
			HireResult r = Workers.hire(h.getLevel(), x, JobType.RANCHER, Optional.empty());
			h.assertTrue(r instanceof HireResult.Hired, "it can be hired as a Rancher: " + r);
			finish(h);
		});
	}

	// ---- the Pen marker -----------------------------------------------------------------------------

	private static List<Reason> reasons(GameTestHelper h) { return BuildingTestSupport.reasons(h, PEN_MARKER); }

	private static GameTestSequence check(GameTestHelper h, GameTestSequence seq, String what, Runnable change, List<Reason> want) {
		seq = seq.thenExecute(() -> {
			change.run();
			Buildings.request(h.getLevel().getServer(), BuildingTestSupport.loc(h, PEN_MARKER));
		});
		return BuildingTestSupport.awaitWithin(h, seq, BuildingTestSupport.bound(3, 2), what, () -> {
			h.assertValueEqual(want.isEmpty() ? MarkerStatus.VALID : MarkerStatus.INVALID, BuildingTestSupport.status(h, PEN_MARKER), "the plaque");
			h.assertValueEqual(want, reasons(h), "the reasons");
		});
	}

	/** The Pen marker turns red with the plan's reasons and green when the pen is right. */
	@GameTest(environment = "villageheart-gametest:ranch_pen_reasons", structure = YARD, skyAccess = true, maxTicks = 900)
	public void penMarkerReasons(GameTestHelper h) {
		begin(h);
		Animal[] sheep = new Animal[1];
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			floor(h);
			fence(h);
			lightYard(h);
			BuildingTestSupport.setTier(h, dev.villageheart.core.Tier.VILLAGE);
			animals(h, EntityType.COW, 1);
			BuildingTestSupport.placeMarker(h, BuildingType.PEN, PEN_MARKER, Direction.NORTH);
		});
		seq = check(h, seq, "one cow, no Barn", () -> { }, List.of(Reason.tooFewAnimals(2), Reason.noBarnNearby()));
		seq = check(h, seq, "a sheep joins", () -> sheep[0] = animals(h, EntityType.SHEEP, 1).get(0),
				List.of(Reason.mixedAnimals("cows and sheep"), Reason.noBarnNearby()));
		seq = check(h, seq, "the sheep leaves, a second cow comes", () -> {
			sheep[0].discard();
			animals(h, EntityType.COW, 1);
		}, List.of(Reason.noBarnNearby()));
		seq = check(h, seq, "a Barn is built", () -> {
			buildBarn(h);
			BuildingTestSupport.placeMarker(h, BuildingType.BARN, barnMarker(), Direction.NORTH);
		}, List.of());
		seq = seq.thenExecute(() -> h.assertValueEqual(BuildingTestSupport.loc(h, barnMarker()), BuildingTestSupport.record(h, PEN_MARKER).orElseThrow().link(),
				"linked to the Barn"));
		seq = check(h, seq, "a fence is broken", () -> h.setBlock(new BlockPos(PEN_X0 + PEN_SIZE, 0, PEN_Z0 + 2), Blocks.AIR),
				List.of(Reason.notFencedIn()));
		seq.thenExecute(() -> finish(h));
	}

	// ---- the morning routine ------------------------------------------------------------------------

	/**
	 * Four cows in a pen with a limit of 9: every pair is fed in the morning (4 wheat from Storage, no reserve), and each pair has a calf (or
	 * twins: vanilla's BreedGoal can breed a pair twice in one tick, so a pair can leave two calves).
	 */
	@GameTest(environment = "villageheart-gametest:ranch_breed", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void breedsAllPairsInTheMorning(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] t0 = new long[1];
		GameTestSequence seq = scene(h, EntityType.COW, 4).thenExecute(() -> {
			putInBarnChest(h, 0, new ItemStack(Items.STONE_SWORD));
			putInStorage(h, new ItemStack(Items.WHEAT, 16));
			v[0] = hire(h);
			morning(h);
			t0[0] = h.getTick();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 2400, "two calves", () -> h.assertTrue(yardBabies(h) >= 2, census(h) + ", decision "
				+ RancherJob.decisionOf(v[0].getUUID()) + ", status " + status(h, v[0])));
		seq.thenExecute(() -> {
			System.out.println("[rancher] breedsAllPairsInTheMorning: two calves " + (h.getTick() - t0[0]) + " ticks into the morning");
			h.assertValueEqual(4L, yardAdults(h), "nobody culled under the limit");
			h.assertValueEqual(12L, stored(h, Items.WHEAT) + carried(v[0], Items.WHEAT), "four wheat fed, the rest kept or in Storage");
			h.assertValueEqual(0, carried(v[0], Items.WHEAT), "only the feed for the pairs was fetched");
			finish(h);
		});
	}

	/**
	 * Eight cows, a limit of 9 and a stone sword: all four pairs are fed first (12 animals), then three adults are culled, so the pen is back
	 * at 9 with all four calves. The drops go to Storage and the sword wears 5 per cull. A pair can have twins (vanilla's BreedGoal can breed
	 * a pair twice in one tick), so the calves are counted as born: every one is still there, and one more adult goes per extra calf. No calf
	 * is born after the first cull, even one bred by a parent whose BreedGoal is still running (#90: the rancher calms the lone ones first).
	 */
	@GameTest(environment = "villageheart-gametest:ranch_cull", structure = YARD, skyAccess = true, maxTicks = 4800)
	public void cullsAdultsAfterBreedingLeavesBabies(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] t0 = new long[1];
		long[] peak = new long[1];
		long[] born = new long[1];
		java.util.Set<Animal> seen = new java.util.HashSet<>();
		h.onEachTick(() -> {
			List<Animal> yard = inYard(h);
			seen.addAll(yard);
			peak[0] = Math.max(peak[0], yard.size());
			born[0] = Math.max(born[0], yardBabies(h));
		});
		logCensus(h, "cull");
		GameTestSequence seq = scene(h, EntityType.COW, 8).thenExecute(() -> {
			putInBarnChest(h, 0, new ItemStack(Items.STONE_SWORD));
			putInStorage(h, new ItemStack(Items.WHEAT, 16));
			v[0] = hire(h);
			morning(h);
			t0[0] = h.getTick();
		});
		// a calf that slips out of the gate while the rancher passes is still a calf of the yard: the counts are of the pen (the limit) and
		// of the yard (no calf was ever culled)
		seq = BuildingTestSupport.awaitWithin(h, seq, 4000, "back at the limit with all four calves alive", () -> {
			h.assertValueEqual(9, penned(h).size(), census(h) + ", decision " + RancherJob.decisionOf(v[0].getUUID()));
			h.assertTrue(born[0] >= 4, "every pair bred: " + born[0] + " calves, " + census(h));
			h.assertValueEqual(born[0], yardBabies(h), "no calf culled: " + census(h) + ", decision " + RancherJob.decisionOf(v[0].getUUID()));
			h.assertValueEqual(0L, penned(h).stream().filter(Animal::isInLove).count(), census(h));
		});
		seq = seq.thenExecute(() -> {
			System.out.println("[rancher] cullsAdultsAfterBreedingLeavesBabies: done " + (h.getTick() - t0[0]) + " ticks into the morning, peak " + peak[0]);
			h.assertValueEqual(8L + born[0], peak[0], "all pairs were bred before any cull (8 cows + every calf at once)");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 1200, "the beef is handed in", () ->
				h.assertTrue(stored(h, Items.BEEF) >= 3, "beef in Storage: " + stored(h, Items.BEEF) + ", carried " + carried(v[0], Items.BEEF)));
		seq.thenExecute(() -> {
			int damage = -1;
			var chest = StockpileTestSupport.container(h, barnChest());
			for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.STONE_SWORD)) damage = chest.getItem(i).getDamageValue();
			for (int i = 0; i < v[0].getInventory().getContainerSize(); i++) if (v[0].getInventory().getItem(i).is(Items.STONE_SWORD)) damage = v[0].getInventory().getItem(i).getDamageValue();
			// the culls are the animals that died: an adult can end up outside the pen (pushed out of the gate), and the cull stops when the pen
			// is at its limit, so 8 + calves - 9 is not always the count
			long killed = seen.stream().filter(Animal::isDeadOrDying).count();
			h.assertTrue(killed >= 1, "the rancher culled: " + census(h));
			h.assertValueEqual((int) (5 * killed), damage, "the sword wore 5 per cull (" + killed + " culled, " + born[0] + " calves)");
			finish(h);
		});
	}

	/**
	 * #97: an adult hit next to the open gate stays in the pen. The rancher holds the gate open while it walks through, and a cull hit knocks
	 * the animal back about 2.7 blocks (a hop: vanilla's knockback of 0.4 with the air drag), so a cow one block in from the gate, hit from
	 * inside, flew out through the open gateway and was a lost animal (CI on PR #96: "1 out of the pen"). The pen's gate now stops the pen's
	 * animals even when it is open; the hit is the cull's own call from a villager standing in the pen.
	 */
	@GameTest(environment = "villageheart-gametest:ranch_gate_knockback", structure = YARD, skyAccess = true, maxTicks = 900)
	public void adultHitByTheOpenGateStaysInThePen(GameTestHelper h) {
		begin(h);
		Animal[] cow = new Animal[1];
		Villager[] hitter = new Villager[1];
		GameTestSequence seq = scene(h, EntityType.COW, 2).thenExecute(() -> {
			h.assertTrue(dev.villageheart.worker.ranch.PenGates.isPenGate(h.getLevel(), h.absolutePos(GATE)), "the pen's gate is known");
			// the pen's two cows go to the far corner, so nothing but the hit moves the one by the gate
			List<Animal> two = penned(h);
			for (int i = 0; i < two.size(); i++) {
				BlockPos corner = h.absolutePos(inPen(5, 4 + i));
				two.get(i).snapTo(corner.getX() + 0.5, corner.getY(), corner.getZ() + 0.5, 0, 0);
			}
			var gate = h.getBlockState(GATE);
			h.setBlock(GATE, gate.setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true)); // held open, as for the rancher
			cow[0] = h.spawn(EntityType.COW, inPen(2, 1)); // one block in from the gate (x 11)
			cow[0].setPersistenceRequired();
			cow[0].setAge(0);
			hitter[0] = WorkerTestSupport.spawnVillager(h, inPen(2, 3));
			hitter[0].setNoAi(true);
		}).thenIdle(5).thenExecute(() -> {
			Villager v = hitter[0];
			cow[0].hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(v), 1.0f);
		});
		long[] out = new long[] {-1};
		h.onEachTick(() -> {
			if (cow[0] != null && out[0] < 0 && cow[0].isAlive() && !penned(h).contains(cow[0])) out[0] = h.getTick();
		});
		seq = seq.thenIdle(60);
		seq.thenExecute(() -> {
			h.assertTrue(cow[0].isAlive(), "the cow lives (one hit of 1)");
			h.assertTrue(out[0] < 0, "the cow left the pen through the open gate on tick " + out[0] + ": now at " + VillageTestSupport.rel(h, cow[0].blockPosition()).toShortString()
					+ " (the pen floor is x 9..14, z 16..21; the gate is at " + GATE.toShortString() + ")");
			hitter[0].discard();
			finish(h);
		});
	}

	/** No axe or sword: the rancher still feeds every pair but culls nobody ("Needs axe or sword"). */
	@GameTest(environment = "villageheart-gametest:ranch_no_weapon", structure = YARD, skyAccess = true, maxTicks = 3600)
	public void noWeaponNoCull(GameTestHelper h) {
		begin(h);
		logCensus(h, "noWeapon");
		Villager[] v = new Villager[1];
		GameTestSequence seq = scene(h, EntityType.COW, 8).thenExecute(() -> {
			dev.villageheart.worker.gear.SelfCraftSwitch.off(); // the subject is the missing weapon, not making one
			putInStorage(h, new ItemStack(Items.WHEAT, 16));
			v[0] = hire(h);
			morning(h);
		});
		long[] born = new long[1];
		h.onEachTick(() -> born[0] = Math.max(born[0], yardBabies(h)));
		// four pairs: four calves, or more when a pair has twins (vanilla's BreedGoal can breed a pair twice in one tick)
		seq = BuildingTestSupport.awaitWithin(h, seq, 2400, "four calves", () -> h.assertTrue(yardBabies(h) >= 4, census(h)));
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "Needs axe or sword", () -> h.assertValueEqual(WorkerStatus.NEEDS_TOOL, status(h, v[0]), "status"));
		seq = seq.thenIdle(400);
		seq.thenExecute(() -> {
			h.assertValueEqual(8L, yardAdults(h), "nobody culled: " + census(h));
			h.assertValueEqual(born[0], yardBabies(h), "every calf still there: " + census(h));
			var text = dev.villageheart.worker.job.WorkerStatusText.of(WorkerStatus.NEEDS_TOOL, JobType.RANCHER);
			h.assertValueEqual("Needs axe or sword", ((net.minecraft.network.chat.contents.TranslatableContents) text.getContents()).getFallback(), "text");
			finish(h);
		});
	}

	private static boolean isWool(ItemStack s) { return s.is(net.minecraft.tags.ItemTags.WOOL); }

	private static long woolStored(GameTestHelper h) {
		long wool = 0;
		for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) if (isWool(new ItemStack(item))) wool += stored(h, item);
		return wool;
	}

	private static int woolCarried(Villager v) {
		int n = 0;
		var inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (isWool(inv.getItem(i))) n += inv.getItem(i).getCount();
		return n;
	}

	/**
	 * Where the wool is (#87): in Storage, in the rancher's pocket, and every wool item lying in the yard, at its position from the
	 * structure's corner (the pen floor is x 9..14, z 16..21, its fence ring x 8 and 15, z 15 and 22), on the pen floor, on the pen's fence
	 * or outside the pen, and whether the rancher's own lookup sees it.
	 */
	private static String woolReport(GameTestHelper h, Villager v) {
		var scan = dev.villageheart.building.Buildings.penScan(h.getLevel().getServer(), BuildingTestSupport.loc(h, PEN_MARKER));
		var seen = scan.isPresent() ? dev.villageheart.worker.ranch.PenAnimals.items(h.getLevel(), scan.get()) : List.<net.minecraft.world.entity.item.ItemEntity>of();
		BlockPos base = h.absolutePos(BlockPos.ZERO);
		StringBuilder loose = new StringBuilder();
		for (var i : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(base.offset(0, -3, 0)).expandTowards(31, 12, 31), e -> isWool(e.getItem()))) {
			double x = i.getX() - base.getX(), y = i.getY() - base.getY(), z = i.getZ() - base.getZ();
			int bx = net.minecraft.util.Mth.floor(x), bz = net.minecraft.util.Mth.floor(z);
			boolean floor = bx >= PEN_X0 && bx < PEN_X0 + PEN_SIZE && bz >= PEN_Z0 && bz < PEN_Z0 + PEN_SIZE;
			boolean ring = !floor && bx >= PEN_X0 - 1 && bx <= PEN_X0 + PEN_SIZE && bz >= PEN_Z0 - 1 && bz <= PEN_Z0 + PEN_SIZE;
			loose.append(String.format(" %d at (%.2f, %.2f, %.2f) %s%s", i.getItem().getCount(), x, y, z,
					floor ? "on the pen floor" : ring ? "on the pen's fence" : "OUTSIDE the pen", seen.contains(i) ? "" : " (the rancher does not see it)"));
		}
		return "wool in Storage " + woolStored(h) + ", in the pocket " + woolCarried(v) + ", lying [" + loose + " ], decision "
				+ RancherJob.decisionOf(v.getUUID()) + ", status " + status(h, v) + ", deposit trip " + Workers.tripRunning(v);
	}

	/** Shears in the Barn chest: both sheep are sheared, the wool is picked up and handed in, the shears wear 1 per sheep. */
	@GameTest(environment = "villageheart-gametest:ranch_shear", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void shearsSheepWithShears(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] t0 = new long[1];
		GameTestSequence seq = scene(h, EntityType.SHEEP, 2).thenExecute(() -> {
			putInBarnChest(h, 0, new ItemStack(Items.STONE_SWORD));
			putInBarnChest(h, 1, new ItemStack(Items.SHEARS));
			v[0] = hire(h);
			morning(h);
			t0[0] = h.getTick();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 1600, "both sheep sheared", () -> {
			for (Animal a : penned(h)) h.assertTrue(a instanceof Sheep s && s.isSheared(), "a sheep with wool: " + RancherJob.decisionOf(v[0].getUUID())
					+ ", " + (h.getTick() - t0[0]) + " ticks into the morning");
		});
		// on failure: where the wool is (Storage, pocket, pen floor, fence, outside) and how far into the morning, so a timeout of the whole
		// test (maxTicks) still says what was missing
		seq = BuildingTestSupport.awaitWithin(h, seq, 1200, "the wool in Storage", () -> h.assertTrue(woolStored(h) >= 2,
				woolReport(h, v[0]) + ", " + (h.getTick() - t0[0]) + " ticks into the morning"));
		seq.thenExecute(() -> {
			System.out.println("[rancher] shearsSheepWithShears: wool in Storage " + (h.getTick() - t0[0]) + " ticks into the morning");
			var chest = StockpileTestSupport.container(h, barnChest());
			h.assertValueEqual(2, chest.getItem(1).getDamageValue(), "the shears wore 1 per sheep");
			h.assertValueEqual(WorkerStatus.NEEDS_FEED, status(h, v[0]), "no wheat in Storage: Needs feed");
			finish(h);
		});
	}

	/**
	 * Wool lying on the pen's own fence is picked up and handed in (#87). Shearing a sheep that stands by the fence pops about half of its
	 * wool into the fence's block: against the inside of a post, in a corner, or on top of the fence (measured: 91 of 176 stacks from 240
	 * shears by the fence, none outside it). The spots are ones measured there. The sheep keep their wool (no shears), so picking up is the
	 * only work.
	 */
	@GameTest(environment = "villageheart-gametest:ranch_wool_fence", structure = YARD, skyAccess = true, maxTicks = 2400)
	public void picksUpWoolOnTheFence(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] t0 = new long[1];
		double[][] spots = {
			{8.75, 0, 17.70}, // against the inside of the west fence
			{15.25, 0, 20.65}, // against the inside of the east fence
			{8.75, 0, 22.25}, // in the south-west corner post
			{12.64, 1.5, 15.42}, // on top of the north fence
		};
		List<String> trace = new java.util.ArrayList<>();
		h.onEachTick(() -> {
			if (v[0] == null || h.getTick() % 20 != 0) return;
			trace.add(woolTrace(h, v[0]));
		});
		GameTestSequence seq = scene(h, EntityType.SHEEP, 2).thenExecute(() -> {
			putInBarnChest(h, 0, new ItemStack(Items.STONE_SWORD));
			BlockPos base = h.absolutePos(BlockPos.ZERO);
			for (double[] p : spots) {
				var wool = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), base.getX() + p[0], base.getY() + p[1], base.getZ() + p[2],
						new ItemStack(Items.WHITE_WOOL), 0, 0, 0);
				h.getLevel().addFreshEntity(wool);
			}
			v[0] = hire(h);
			morning(h);
			t0[0] = h.getTick();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 1600, "the wool on the fence in Storage", () -> h.assertTrue(woolStored(h) >= spots.length,
				woolReport(h, v[0]) + ", " + (h.getTick() - t0[0]) + " ticks into the morning, trace " + trace.subList(Math.max(0, trace.size() - 30), trace.size())));
		seq.thenExecute(() -> {
			System.out.println("[rancher] picksUpWoolOnTheFence: wool in Storage " + (h.getTick() - t0[0]) + " ticks into the morning");
			finish(h);
		});
	}

	/**
	 * One line of the wool test's trace (#108): the three markers, the pen's link, the sheep the pen counts and where every animal in the
	 * yard stands, the rancher's place, decision and status, and the gate. A failure prints the last 30 (600 ticks).
	 */
	private static String woolTrace(GameTestHelper h, Villager v) {
		var server = h.getLevel().getServer();
		var scan = Buildings.penScan(server, BuildingTestSupport.loc(h, PEN_MARKER));
		var link = BuildingTestSupport.record(h, PEN_MARKER).map(r -> r.link() == null ? "none" : r.link().equals(BuildingTestSupport.loc(h, barnMarker())) ? "barn" : "other " + r.link()).orElse("no record");
		StringBuilder animals = new StringBuilder();
		for (Animal a : inYard(h)) {
			animals.append(' ').append(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).getPath()).append('@')
					.append(VillageTestSupport.rel(h, a.blockPosition()).toShortString())
					.append(scan.isPresent() && dev.villageheart.worker.ranch.PenAnimals.inside(scan.get(), a) ? "" : "(out)");
		}
		var gate = h.getBlockState(GATE);
		return "t" + h.getTick() + " barn " + BuildingTestSupport.status(h, barnMarker()) + " store " + BuildingTestSupport.status(h, storeMarker())
				+ " pen " + BuildingTestSupport.status(h, PEN_MARKER) + " link " + link + " fenced " + scan.map(s -> s.fencedIn()).orElse(null)
				+ " counted " + scan.map(s -> dev.villageheart.worker.ranch.PenAnimals.count(h.getLevel(), s).toString()).orElse("-")
				+ " animals[" + animals + " ] rancher@" + VillageTestSupport.rel(h, v.blockPosition()).toShortString()
				+ " " + RancherJob.decisionOf(v.getUUID()) + " " + status(h, v) + " trip " + Workers.tripRunning(v)
				+ " gate " + (gate.hasProperty(net.minecraft.world.level.block.FenceGateBlock.OPEN) ? (gate.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN) ? "open" : "shut") : gate.getBlock().toString())
				+ " day " + h.getLevel().getDayTime() % 24000;
	}

	private static String looseEggs(GameTestHelper h) {
		StringBuilder out = new StringBuilder();
		for (var i : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(-8, -3, -8))).expandTowards(47, 12, 47), e -> e.getItem().is(Items.EGG))) {
			out.append(' ').append(i.getItem().getCount()).append('@').append(i.blockPosition());
		}
		return "[" + out + " ]";
	}

	/** Eggs lying in a chicken pen are picked up and handed in. */
	@GameTest(environment = "villageheart-gametest:ranch_eggs", structure = YARD, skyAccess = true, maxTicks = 2400)
	public void picksUpEggs(GameTestHelper h) {
		begin(h);
		logCensus(h, "eggs");
		Villager[] v = new Villager[1];
		GameTestSequence seq = scene(h, EntityType.CHICKEN, 2).thenExecute(() -> {
			putInBarnChest(h, 0, new ItemStack(Items.STONE_SWORD));
			h.spawnItem(Items.EGG, inPen(0, 4).getX() + 0.5f, 0.5f, inPen(0, 4).getZ() + 0.5f);
			h.spawnItem(Items.EGG, inPen(5, 5).getX() + 0.5f, 0.5f, inPen(5, 5).getZ() + 0.5f);
			h.spawnItem(Items.EGG, inPen(4, 0).getX() + 0.5f, 0.5f, inPen(4, 0).getZ() + 0.5f);
			v[0] = hire(h);
			morning(h);
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 2000, "the eggs in Storage", () ->
				h.assertTrue(stored(h, Items.EGG) >= 3, "eggs in Storage: " + stored(h, Items.EGG) + ", carried " + carried(v[0], Items.EGG)
						+ ", decision " + RancherJob.decisionOf(v[0].getUUID()) + ", eggs lying in the yard " + looseEggs(h)
						+ ", in the Barn chest " + SelfCraftTestSupport.countIn(h, barnChest(), Items.EGG) + ", day " + h.getLevel().getDayTime() % 24000));
		seq.thenExecute(() -> finish(h));
	}
}
