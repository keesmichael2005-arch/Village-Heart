package dev.villageheart.gametest;

import static dev.villageheart.gametest.BuildingTestSupport.YARD;
import static dev.villageheart.gametest.HeartMoveTestSupport.*;

import dev.villageheart.block.MarkerStatus;
import dev.villageheart.block.ModBlocks;
import dev.villageheart.core.Balance;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.Tier;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.economy.PayResult;
import dev.villageheart.core.farm.CropKind;
import dev.villageheart.core.heart.HeartMove;
import dev.villageheart.core.heart.Rejection;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.heart.HeartMoves;
import dev.villageheart.heart.HeartScreens;
import dev.villageheart.item.ModItems;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.HireResult;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.WorkStats;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Layer 2 for moving the Village Heart (#146, Kees 2026-12-20): Move on the Heart screen packs it, the village keeps running, and the Packed
 * Village Heart placed near a bell inside the claim puts the village there with everything kept. A lost item sends the Heart home; breaking
 * the claimed Heart takes two breaks.
 */
public class HeartMoveGameTests {
	private static MinecraftServer server(GameTestHelper h) { return h.getLevel().getServer(); }

	/** What a village is made of, without the Heart's position and the building colours (the move checks them again). */
	private static List<String> jobs(VillageState v) {
		return v.workers().stream().map(w -> w.villager() + " " + w.jobId() + " " + w.building() + " L" + w.level()).toList();
	}

	private static List<String> buildings(VillageState v) {
		return v.buildings().stream().map(b -> b.typeId() + " " + b.marker()).toList();
	}

	// ---- step 3: pack and place ----------------------------------------------------------------

	/**
	 * A Steward packs the Heart and places it 7 blocks away: jobs, levels, tier, ranks, treasury and buildings are kept; the farmer still
	 * harvests and is paid at the next dawn. While packed: no block, no screen, no stale-claim release.
	 */
	@GameTest(environment = "villageheart-gametest:heart_move_keeps", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void aMovedVillageKeepsItsJobsTreasuryTierRanksAndBuildings(GameTestHelper h) {
		WorkerTestSupport.begin(h);
		Rec[] s = new Rec[1];
		Villager[] v = new Villager[1];
		VillageState[] before = new VillageState[1];
		long[] harvested = new long[1];
		PayResult[] run = new PayResult[1];
		GameTestSequence seq = FarmTestSupport.scene(h, 1, true).thenExecute(() -> {
			h.getLevel().setDayTime(1000);
			BuildingTestSupport.setTier(h, Tier.VILLAGE);
			v[0] = FarmTestSupport.hire(h, FarmTestSupport.spawnSpot());
			Workers.setLevel(server(h), v[0], 2);
			s[0] = rec(h, "stew");
			VillageClaims.setRank(server(h), s[0].getUUID(), Rank.STEWARD);
			VillageClaims.depositTreasury(server(h), 40);
			before[0] = village(h);
			h.assertValueEqual(2, before[0].worker(v[0].getUUID()).orElseThrow().level(), "the farmer is level 2");

			pressMove(h, s[0]);
			h.assertFalse(heartAt(h, HEART), "the Heart block is gone");
			VillageState packed = village(h);
			h.assertTrue(packed.packed(), "the village is packed, not released");
			h.assertTrue(s[0].containerMenu == s[0].inventoryMenu, "the Heart screen closed with the Heart");
			ItemStack item = findPacked(s[0]);
			h.assertTrue(item.is(ModItems.PACKED_VILLAGE_HEART), "the Steward holds a Packed Village Heart");
			h.assertValueEqual(packed.packedToken(), tokenOf(item), "the item carries the village's live token");
			h.assertValueEqual(loc(h, HEART), packed.heart(), "the village still centres on the old spot");
			h.assertValueEqual(jobs(before[0]), jobs(packed), "jobs and levels kept while packed");
			h.assertValueEqual(40, packed.treasury(), "the treasury is kept while packed");
			h.assertTrue(s[0].chatKeys().contains("message.villageheart.heart.packed"), "the Steward is told: " + s[0].chatKeys());

			VillageClaims.healStaleClaim(server(h));
			h.assertTrue(VillageClaims.current(server(h)).isPresent(), "a packed Heart is no stale claim: the village stays");
			ServerPlayer o = BuildingTestSupport.owner();
			HeartScreens.openFromAfar(o);
			h.assertTrue(o.containerMenu == o.inventoryMenu, "the Heart screen does not open while the Heart is packed");
		});
		seq = seq.thenIdle(20).thenExecute(() -> {
			h.assertTrue(village(h).worker(v[0].getUUID()).isPresent(), "the farmer keeps its job while the Heart is packed");
			placeWith(h, s[0], takePacked(h, s[0]), NEW_SPOT);
			h.assertTrue(heartAt(h, NEW_SPOT), "the Heart stands at the new spot");
			VillageState after = village(h);
			h.assertFalse(after.packed(), "not packed any more");
			h.assertValueEqual(loc(h, NEW_SPOT), after.heart(), "the claim's Heart moved");
			h.assertTrue(s[0].getMainHandItem().isEmpty(), "the Packed Heart was used up");
			h.assertValueEqual(jobs(before[0]), jobs(after), "jobs, buildings and levels kept");
			h.assertValueEqual(buildings(before[0]), buildings(after), "buildings kept");
			h.assertValueEqual(before[0].tier(), after.tier(), "tier kept");
			h.assertValueEqual(before[0].ranks(), after.ranks(), "ranks kept");
			h.assertValueEqual(before[0].owner(), after.owner(), "owner kept");
			h.assertValueEqual(40, after.treasury(), "treasury kept");
			h.assertTrue(s[0].chatKeys().contains("message.villageheart.heart.placed"), "the village is told where it stands: " + s[0].chatKeys());
			BlockPos abs = h.absolutePos(NEW_SPOT);
			h.assertValueEqual(List.of(abs.getX(), abs.getY(), abs.getZ()), argsOf(s[0], "message.villageheart.heart.placed"), "with its coordinates");

			FarmTestSupport.field(h, 8, 14, 10, 18, CropKind.WHEAT, 7, false);
			harvested[0] = WorkStats.get("farmer", "harvested");
			WageTestSupport.wagesOn();
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(WorkStats.get("farmer", "harvested") - harvested[0] >= 3,
				"the farmer still harvests after the move: " + (WorkStats.get("farmer", "harvested") - harvested[0])));
		seq = WageTestSupport.toDawn(h, seq, run);
		seq.thenExecute(() -> {
			h.assertTrue(run[0] != null, "a wage run happened after the move");
			h.assertTrue(run[0].paid().contains(v[0].getUUID()), "the farmer is paid after the move: " + run[0]);
			h.assertTrue(WageTestSupport.paid(v[0]), "the farmer knows it was paid");
			HeartMoveTestSupport.done(h);
			WorkerTestSupport.end(h);
		});
	}

	/**
	 * A building the new claim leaves out goes red with "Outside the village", and its worker keeps the job. The Farmhouse sits 74 blocks
	 * above the old Heart (inside) and 82 from the new one, which stands beside a second bell.
	 */
	@GameTest(environment = "villageheart-gametest:heart_move_outside", structure = YARD, skyAccess = true, maxTicks = 600)
	public void aBuildingLeftOutsideGoesRedAndItsWorkerKeepsTheJob(GameTestHelper h) {
		BlockPos high = new BlockPos(2, 72, 2), bellB = new BlockPos(26, 1, 26), spot = new BlockPos(28, 1, 28);
		BlockPos marker = BuildingTestSupport.markerPos(high, 5);
		Villager[] v = new Villager[1];
		WorkerTestSupport.begin(h);
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			h.setBlock(bellB, Blocks.BELL);
			WorkerTestSupport.farmhouse(h, high, 1);
			BuildingTestSupport.placeMarker(h, BuildingType.FARMHOUSE, marker, Direction.NORTH);
		});
		seq = seq.thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, marker, MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			HeartLocation old = loc(h, HEART), m = loc(h, marker), next = loc(h, spot);
			h.assertTrue(dev.villageheart.core.ClaimGeometry.inClaim(old, m), "precondition: the Farmhouse is inside the old claim");
			h.assertFalse(dev.villageheart.core.ClaimGeometry.inClaim(next, m), "precondition: and outside the new one");
			v[0] = WorkerTestSupport.spawnVillager(h, BuildingTestSupport.inside(high, 1, 0, 1));
			h.assertTrue(Workers.hire(h.getLevel(), v[0], JobType.FARMER, Optional.of(m)) instanceof HireResult.Hired, "the farmer is hired up there");
			ServerPlayer o = BuildingTestSupport.owner();
			pressMove(h, o);
			h.assertTrue(village(h).packed(), "packed");
			placeWith(h, o, takePacked(h, o), spot);
			h.assertTrue(heartAt(h, spot), "the Heart stands beside the second bell");
			h.assertValueEqual(next, village(h).heart(), "the claim moved");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 40, "the Farmhouse left outside goes red",
				() -> BuildingTestSupport.assertStatus(h, marker, MarkerStatus.INVALID));
		seq = seq.thenIdle(40).thenExecute(() -> {
			BuildingTestSupport.assertStatus(h, marker, MarkerStatus.INVALID);
			WorkerRecord w = village(h).worker(v[0].getUUID()).orElseThrow(() -> h.assertionException("the farmer lost its job"));
			h.assertValueEqual(loc(h, marker), w.building(), "it still works for the red Farmhouse");
			h.assertTrue(WorkerAttachments.isWorker(v[0]), "still a worker");
			// the Farmhouse up in the air would shade the rooms of the tests that use this corner next
			for (int x = 0; x <= 6; x++) for (int y = 0; y <= 4; y++) for (int z = -1; z <= 5; z++) h.setBlock(high.offset(x, y, z), Blocks.AIR);
			h.setBlock(bellB, Blocks.AIR);
			HeartMoveTestSupport.done(h);
			WorkerTestSupport.end(h);
		});
	}

	/** A Resident cannot move the Heart; a spot outside the claim, with no bell or in another dimension is refused, and nothing changes. */
	@GameTest(environment = "villageheart-gametest:heart_move_refused", structure = YARD, skyAccess = true, maxTicks = 300)
	public void wrongSpotsAndResidentsAreRefused(GameTestHelper h) {
		Rec[] o = new Rec[1];
		Rec[] r = new Rec[1];
		ItemStack[] item = new ItemStack[1];
		GameTestSequence seq = begin(h, o).thenExecute(() -> {
			r[0] = rec(h, "res");
			VillageClaims.setRank(server(h), r[0].getUUID(), Rank.RESIDENT);
			List<HeartTestSupport.Sent> sent = HeartTestSupport.recorder();
			pressMove(h, r[0]);
			var reply = HeartTestSupport.lastResult(sent, r[0]);
			h.assertFalse(reply.ok(), "refused");
			h.assertValueEqual(Rejection.NO_PERMISSION.langKey(), reply.key(), "a Resident may not move the Heart");
			h.assertTrue(heartAt(h, HEART) && !village(h).packed(), "the Heart still stands");
			r[0].closeContainer();

			pressMove(h, o[0]);
			h.assertTrue(village(h).packed(), "the Owner packs it");
			h.assertTrue(r[0].chatKeys().contains("message.villageheart.heart.packed"), "Residents are told: " + r[0].chatKeys());
			h.assertValueEqual(List.of("owner"), argsOf(r[0], "message.villageheart.heart.packed"), "who packed it");
			item[0] = takePacked(h, o[0]);
		});
		seq = seq.thenIdle(3).thenExecute(() -> {
			BlockPos tooFar = HEART.above(Balance.CLAIM_RADIUS + 1);
			placeWith(h, o[0], item[0], tooFar);
			h.assertValueEqual(HeartMove.Spot.OUTSIDE_CLAIM.langKey(), o[0].lastBar(), "outside the claim");
			h.assertFalse(heartAt(h, tooFar), "nothing placed outside the claim");

			BlockPos noBell = new BlockPos(28, 1, 28);
			placeWith(h, o[0], item[0], noBell);
			h.assertValueEqual(HeartMove.Spot.NO_BELL_NEARBY.langKey(), o[0].lastBar(), "no bell within 16");
			h.assertFalse(heartAt(h, noBell), "nothing placed without a bell");

			ServerLevel nether = server(h).getLevel(Level.NETHER);
			h.assertTrue(nether != null, "the test server has a Nether");
			Optional<String> other = HeartMoves.place(o[0], nether, new BlockPos(0, 100, 0), item[0], true);
			h.assertValueEqual(Optional.of(HeartMove.Spot.OTHER_DIMENSION.langKey()), other, "another dimension");

			h.assertTrue(village(h).packed(), "still packed after every refusal");
			h.assertValueEqual(1, item[0].getCount(), "the item is kept");
			h.assertValueEqual(loc(h, HEART), village(h).heart(), "the claim did not move");

			placeWith(h, o[0], item[0], NEW_SPOT);
			h.assertTrue(heartAt(h, NEW_SPOT), "a good spot is taken");
			HeartMoveTestSupport.done(h);
		});
	}

	// ---- step 4: lost items, the two-step break, the command -----------------------------------

	/** The Packed Heart burns in lava: the Heart goes back to its old spot, and the Owner and Stewards get the coordinates. */
	@GameTest(environment = "villageheart-gametest:heart_move_lava", structure = YARD, skyAccess = true, maxTicks = 300)
	public void aPackedHeartBurntInLavaGoesHome(GameTestHelper h) {
		Rec[] o = new Rec[1];
		Rec[] s = new Rec[1];
		Rec[] vis = new Rec[1];
		BlockPos lava = new BlockPos(14, 0, 22);
		GameTestSequence seq = begin(h, o).thenExecute(() -> {
			s[0] = rec(h, "stew");
			VillageClaims.setRank(server(h), s[0].getUUID(), Rank.STEWARD);
			vis[0] = rec(h, "vis");
			VillageClaims.depositTreasury(server(h), 9);
			for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(lava.relative(d), Blocks.COBBLESTONE);
			h.setBlock(lava, Blocks.LAVA);
			pressMove(h, s[0]);
			ItemStack item = takePacked(h, s[0]);
			BlockPos abs = h.absolutePos(lava);
			ItemEntity e = new ItemEntity(h.getLevel(), abs.getX() + 0.5, abs.getY() + 0.3, abs.getZ() + 0.5, item);
			e.setDeltaMovement(0, 0, 0);
			e.setNeverPickUp();
			h.getLevel().addFreshEntity(e);
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(heartAt(h, HEART) && !village(h).packed(), "the Heart is home again"));
		seq.thenExecute(() -> {
			h.assertValueEqual(loc(h, HEART), village(h).heart(), "back at its old spot");
			h.assertValueEqual(9, village(h).treasury(), "the village is unchanged");
			BlockPos abs = h.absolutePos(HEART);
			List<Object> where = List.of(abs.getX(), abs.getY(), abs.getZ());
			h.assertValueEqual(where, argsOf(o[0], "message.villageheart.heart.went_home"), "the Owner gets the coordinates");
			h.assertValueEqual(where, argsOf(s[0], "message.villageheart.heart.went_home"), "the Steward gets the coordinates");
			h.assertFalse(vis[0].chatKeys().contains("message.villageheart.heart.went_home"), "a Visitor is told nothing");
			h.setBlock(lava, Blocks.AIR);
			for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(lava.relative(d), Blocks.AIR);
			HeartMoveTestSupport.done(h);
		});
	}

	/** The old spot is taken when a killed Packed Heart goes home: the Heart takes the nearest free cell and replaces nothing. */
	@GameTest(environment = "villageheart-gametest:heart_move_taken", structure = YARD, skyAccess = true, maxTicks = 300)
	public void aTakenHomeSpotFallsBackToTheNearestFreeOne(GameTestHelper h) {
		Rec[] o = new Rec[1];
		GameTestSequence seq = begin(h, o).thenExecute(() -> {
			pressMove(h, o[0]);
			ItemStack item = takePacked(h, o[0]);
			h.setBlock(HEART, Blocks.STONE);
			BlockPos abs = h.absolutePos(new BlockPos(20, 1, 20));
			ItemEntity e = new ItemEntity(h.getLevel(), abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, item);
			e.setNeverPickUp();
			h.getLevel().addFreshEntity(e);
			e.kill(h.getLevel()); // what /kill does
		});
		seq = seq.thenWaitUntil(() -> h.assertFalse(village(h).packed(), "the Heart went home"));
		seq.thenExecute(() -> {
			h.assertTrue(h.getBlockState(HEART).is(Blocks.STONE), "the stone at the old spot was not replaced");
			HeartLocation home = village(h).heart(), old = loc(h, HEART);
			BlockPos homeAbs = new BlockPos(home.x(), home.y(), home.z());
			h.assertTrue(h.getLevel().getBlockState(homeAbs).is(ModBlocks.VILLAGE_HEART), "the Heart stands where the claim says");
			long dx = home.x() - old.x(), dy = home.y() - old.y(), dz = home.z() - old.z();
			h.assertValueEqual(1L, dx * dx + dy * dy + dz * dz, "the nearest free cell, one block from the old spot");
			double bell = VillageClaims.bellDistance(h.getLevel(), homeAbs);
			h.assertTrue(bell >= 0 && bell <= 16, "still near the bell: " + bell);
			h.assertTrue(argsOf(o[0], "message.villageheart.heart.went_home").equals(List.of(home.x(), home.y(), home.z())), "the Owner gets the new spot");
			h.getLevel().setBlock(homeAbs, Blocks.AIR.defaultBlockState(), 2);
			h.setBlock(HEART, Blocks.AIR);
			HeartMoveTestSupport.done(h);
		});
	}

	/** A copied or stale Packed Heart is refused: only the item with the token the village holds right now can be placed. */
	@GameTest(environment = "villageheart-gametest:heart_move_stale", structure = YARD, skyAccess = true, maxTicks = 300)
	public void aStaleOrCopiedPackedHeartIsRefused(GameTestHelper h) {
		Rec[] o = new Rec[1];
		ItemStack[] copy = new ItemStack[1];
		GameTestSequence seq = begin(h, o).thenExecute(() -> {
			pressMove(h, o[0]);
			ItemStack first = takePacked(h, o[0]);
			copy[0] = first.copy();
			placeWith(h, o[0], new ItemStack(ModItems.PACKED_VILLAGE_HEART), NEW_SPOT);
			h.assertValueEqual("message.villageheart.heart.packed_stale", o[0].lastBar(), "a creative-mode item with no token is refused");
			h.assertFalse(heartAt(h, NEW_SPOT), "and places nothing");
			placeWith(h, o[0], first, NEW_SPOT);
			h.assertTrue(heartAt(h, NEW_SPOT), "the live item places");
			placeWith(h, o[0], copy[0], new BlockPos(2, 1, 4));
			h.assertValueEqual("message.villageheart.heart.packed_stale", o[0].lastBar(), "its copy is stale once the Heart stands");
			h.assertFalse(heartAt(h, new BlockPos(2, 1, 4)), "the copy places nothing");
		});
		seq = seq.thenIdle(3).thenExecute(() -> {
			pressMove(h, o[0]);
			ItemStack second = takePacked(h, o[0]);
			h.assertTrue(tokenOf(second) != tokenOf(copy[0]), "each packing has its own token");
			placeWith(h, o[0], copy[0], new BlockPos(2, 1, 4));
			h.assertValueEqual("message.villageheart.heart.packed_stale", o[0].lastBar(), "an old item is refused while the Heart is packed again");
			h.assertFalse(heartAt(h, new BlockPos(2, 1, 4)), "nothing placed");
			placeWith(h, o[0], second, HEART);
			h.assertTrue(heartAt(h, HEART), "the live one goes back to the first spot");
			h.assertValueEqual(loc(h, HEART), village(h).heart(), "and the claim with it");
			HeartMoveTestSupport.done(h);
		});
	}

	/** {@code /villageheart heart home} sends a packed Heart home (for a Packed Heart lost to /clear or the creative trash slot). */
	@GameTest(environment = "villageheart-gametest:heart_move_command", structure = YARD, skyAccess = true, maxTicks = 300)
	public void theHomeCommandSendsAPackedHeartHome(GameTestHelper h) {
		Rec[] o = new Rec[1];
		GameTestSequence seq = begin(h, o).thenExecute(() -> {
			var console = new RankTestSupport.Console();
			console.run(h, "villageheart heart home");
			h.assertValueEqual("message.villageheart.heart.not_packed", console.lastKey(), "nothing to send home");
			pressMove(h, o[0]);
			ItemStack kept = takePacked(h, o[0]); // as if /clear took it: the mod cannot see that
			console.run(h, "villageheart heart home");
			h.assertValueEqual("message.villageheart.heart.home_done", console.lastKey(), "sent home");
			h.assertTrue(heartAt(h, HEART) && !village(h).packed(), "the Heart is home");
			placeWith(h, o[0], kept, NEW_SPOT);
			h.assertValueEqual("message.villageheart.heart.packed_stale", o[0].lastBar(), "the item that came back later is stale");
			HeartMoveTestSupport.done(h);
		});
	}

	/**
	 * The two-step break (Kees, 2026-12-20): the first break keeps the block and warns; a second break by the same player within 10 s
	 * releases. A later second break warns again. A removal without a player releases at once, as before.
	 */
	@GameTest(environment = "villageheart-gametest:heart_move_break", structure = YARD, skyAccess = true, maxTicks = 600)
	public void breakingTheHeartTakesTwoBreaks(GameTestHelper h) {
		Rec[] o = new Rec[1];
		BlockPos[] abs = new BlockPos[1];
		GameTestSequence seq = begin(h, o).thenExecute(() -> {
			abs[0] = h.absolutePos(HEART);
			h.assertFalse(o[0].gameMode.destroyBlock(abs[0]), "the first break does not happen");
			h.assertTrue(heartAt(h, HEART), "the Heart still stands");
			h.assertTrue(VillageClaims.current(server(h)).isPresent(), "the village is still claimed");
			h.assertValueEqual(List.of("message.villageheart.heart.break_warn"), o[0].chatKeys(), "chat says how to move it");
			h.assertTrue(o[0].gameMode.destroyBlock(abs[0]), "the second break within the window releases");
			h.assertTrue(VillageClaims.current(server(h)).isEmpty(), "released");
			h.assertTrue(o[0].chatKeys().contains("message.villageheart.heart.released"), "the release notice: " + o[0].chatKeys());

			VillageTestSupport.place(h, o[0], HEART.below());
			h.assertTrue(VillageClaims.current(server(h)).isPresent(), "claimed again");
			h.assertFalse(o[0].gameMode.destroyBlock(abs[0]), "a new first break warns");
		});
		seq = seq.thenIdle(Balance.HEART_BREAK_CONFIRM_TICKS + 1).thenExecute(() -> {
			int warned = (int) o[0].chatKeys().stream().filter("message.villageheart.heart.break_warn"::equals).count();
			h.assertFalse(o[0].gameMode.destroyBlock(abs[0]), "a second break after 10 s only warns again");
			h.assertValueEqual(warned + 1, (int) o[0].chatKeys().stream().filter("message.villageheart.heart.break_warn"::equals).count(), "warned again");
			h.assertTrue(VillageClaims.current(server(h)).isPresent(), "still claimed");
			h.assertTrue(o[0].gameMode.destroyBlock(abs[0]), "and the next one releases");
			h.assertTrue(VillageClaims.current(server(h)).isEmpty(), "released");

			VillageTestSupport.place(h, o[0], HEART.below());
			h.assertTrue(VillageClaims.current(server(h)).isPresent(), "claimed once more");
			h.getLevel().removeBlock(abs[0], false);
			h.assertTrue(VillageClaims.current(server(h)).isEmpty(), "a removal with no player releases at once, as before");
			HeartMoveTestSupport.done(h);
		});
	}
}
