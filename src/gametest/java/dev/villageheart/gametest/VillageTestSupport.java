package dev.villageheart.gametest;

import com.mojang.authlib.GameProfile;
import dev.villageheart.block.ModBlocks;
import dev.villageheart.world.VillageClaims;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Helpers for GameTests that touch the (global, one-per-world) village claim.
 * Every such test must declare its own test environment so vanilla runs it in its own batch,
 * and must call {@link #reset} first and {@link #done} last.
 */
public final class VillageTestSupport {
	private static final List<ServerPlayer> PLAYERS = new ArrayList<>();

	private VillageTestSupport() {}

	/** Clear the claim, leftover players, leftover emeralds, and restore gamerules. */
	public static void reset(GameTestHelper h) {
		MinecraftServer server = h.getLevel().getServer();
		dev.villageheart.gametest.raid.RaidStart.stopAll(h.getLevel(), h.absolutePos(BlockPos.ZERO), 160);
		dev.villageheart.raid.VillageRaids.clearForTests();
		dev.villageheart.appeal.VillageAppeal.resetForTests(); // #134: no survey of an earlier test's claim
		dev.villageheart.raid.ThreatScheduler.clearForTests();
		dev.villageheart.core.siege.Threat.clearForce();
		dev.villageheart.siege.VanillaSiege.clear();
		dev.villageheart.raid.RaidNotices.setSinkForTest(null);
		dev.villageheart.raid.RaiderKills.clearForTests();
		dev.villageheart.raid.StuckRaiderSystem.clearForTests();
		dev.villageheart.raid.ThreatMessages.setSinkForTest(null);
		dev.villageheart.raid.VillageBell.clearForTests();
		dev.villageheart.worker.shelter.UnhiredShelter.clearForTests();
		dev.villageheart.worker.guard.RaidCheck.setViewSourceForTest(null);
		removePlayers(server);
		// worker tests (M7): give back every POI ticket the mod holds before the claim (and with it the held set) is forgotten,
		// restore the real building source, and discard villagers earlier worker tests spawned
		dev.villageheart.worker.JobSiteReservations.releaseAll(server);
		dev.villageheart.worker.Workers.setJobSiteSourceForTest(null);
		WorkerTestSupport.discardSpawned(h.getLevel());
		dev.villageheart.worker.lumber.LumberRuntime.resetForTests();
		dev.villageheart.worker.shelter.ShelterRuntime.resetForTests();
		dev.villageheart.worker.gear.SelfCraftRuntime.resetForTests();
		dev.villageheart.worker.gear.SelfCraftSwitch.reset();
		dev.villageheart.worker.gear.SmithService.CURRENT.set(dev.villageheart.worker.smith.SmithServiceImpl.INSTANCE);
		dev.villageheart.worker.smith.SmithRuntime.resetForTests();
		dev.villageheart.golem.SmithyRepairs.reset();
		dev.villageheart.golem.GolemGate.reset();
		SmithTestSupport.releaseForced(h.getLevel());
		RandomRaidGameTests.clearFarVillages(h.getLevel()); // #115: before its forced chunk is let go
		TestChunks.releaseAll(h.getLevel()); // #107: chunks a test force-loaded (pad, floors, far villages)
		dev.villageheart.build.BuildRuntime.resetForTests();
		dev.villageheart.build.BuildersTableActions.reset();
		dev.villageheart.worker.farm.FarmRuntime.resetForTests();
		dev.villageheart.worker.cook.CookRuntime.resetForTests();
		dev.villageheart.worker.farm.FarmJob.setStallTicksForTest(-1);
		dev.villageheart.worker.farm.FarmJob.setAllCellsTakenForTest(false);
		dev.villageheart.worker.farm.FarmJob.testKeepAll = i -> false;
		dev.villageheart.worker.job.WorkerStatuses.clearAll();
		dev.villageheart.people.PeopleSwitch.live = false; // #132: neutral traits and no relationships unless a test turns them on
		dev.villageheart.mood.MoodSwitch.live = false; // #133: nobody has a mood unless a test turns it on
		dev.villageheart.people.PeopleSystem.resetForTests();
		dev.villageheart.people.PeopleBook.resetForTests();
		dev.villageheart.people.PeopleHooks.resetForTests();
		NeedsTestHooks.disable(); // M11: workers of other tests keep full pace and nobody eats; only the needs_ tests switch it back on
		dev.villageheart.food.FoodStats.reset();
		dev.villageheart.needs.Housing.reset();
		dev.villageheart.worker.LevelUpFeedback.resetForTests();
		dev.villageheart.worker.walk.WalkMaps.resetForTests();
		dev.villageheart.tavern.Taverns.resetForTests();
		dev.villageheart.worker.walk.WalkMapSystem.resetForTests();
		dev.villageheart.worker.job.WalkTo.setNudgeListenerForTest(null);
		dev.villageheart.worker.WorkXp.clear();
		dev.villageheart.worker.job.AwayTrips.clearForTests();
		dev.villageheart.worker.mine.MinerJob.clearForTests();
		dev.villageheart.worker.ranch.RancherJob.clearForTests();
		dev.villageheart.worker.guard.GuardSystem.resetForTests();
		dev.villageheart.worker.guard.GuardRuntime.resetForTests();
		dev.villageheart.worker.guard.GuardCombat.resetForTests();
		dev.villageheart.worker.guard.GuardAlarm.resetForTests();
		dev.villageheart.worker.Celebrations.clearForTests();
		dev.villageheart.worker.guard.GuardGear.resetForTests();
		dev.villageheart.worker.guard.PatrolPoints.invalidate();
		dev.villageheart.defence.GateKeeper.resetForTests(server);
		dev.villageheart.siege.SiegeDamage.resetForTests();
		dev.villageheart.siege.BreachNotices.resetForTests();
		dev.villageheart.worker.build.WallRepair.resetForTests();
		dev.villageheart.siege.PathBudget.resetForTests();
		dev.villageheart.siege.LureSlots.resetForTests();
		dev.villageheart.siege.TrackedRaids.restoreDifficulty(server);
		dev.villageheart.market.Markets.clearRuntime(); // M22
		dev.villageheart.economy.VillageDawn.removeTestListeners(); // M12: a failed wage test never closed its dawn listener
		dev.villageheart.economy.WageStats.setTestListener(null);
		dev.villageheart.growth.Growth.reset(); // M23: no gate, no courtship left from a test whose claim is cleared below
		dev.villageheart.growth.GrowthStats.reset();
		dev.villageheart.growth.BreedTrace.reset();
		dev.villageheart.heart.HeartMoves.resetForTests(); // #146: no first break armed from another test
		dev.villageheart.talk.Talks.clear(); // #162: nobody is told a line until its test sets a player's level
		dev.villageheart.talk.VoiceBook.setForTest(null);
		TalkGameTests.stopRecording(); // only its own recorder: other tests install theirs before they reset
		VillageClaims.data(server).setPendingTicketReleases(java.util.Set.of()); // stale entries of failed runs in this reused world
		VillageClaims.data(server).clear();
		h.getLevel().getGameRules().set(GameRules.BLOCK_DROPS, true, server);
		WorkerTestSupport.clearWeather(h.getLevel());
		purgePoi(h);
		for (ItemEntity e : h.getEntities(EntityType.ITEM)) {
			if (e.getItem().is(Items.EMERALD)) e.discard();
		}
	}

	/**
	 * Bells (and their POIs) from other tests, including failed ones that never cleaned up, can sit within the
	 * 16-block claim range of a neighbouring test structure. Each claim test runs alone in its own batch, so it is
	 * safe to drop every village-bell POI around the test before it starts. Only MEETING POIs are touched: a bell
	 * block is set to air (vanilla then removes its POI itself); a POI whose block is already gone is an orphan and
	 * is removed directly. Calling poi.remove while the block still stands would make vanilla log
	 * "POI data mismatch: never registered" when the block is removed later. Other POI types are left alone.
	 */
	private static void purgePoi(GameTestHelper h) {
		var poi = h.getLevel().getPoiManager();
		BlockPos centre = h.absolutePos(BlockPos.ZERO);
		for (var rec : poi.getInRange(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING), centre, 48,
				net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY).toList()) {
			BlockPos p = rec.getPos().immutable();
			if (h.getLevel().getBlockState(p).is(net.minecraft.world.level.block.Blocks.BELL)) {
				h.getLevel().setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
			} else {
				poi.remove(p);
			}
		}
	}

	/**
	 * Forgets the occupied village points (beds, workstations, bells) other tests left within {@code radius} of {@code centre}, outside this
	 * test's own structure: their buildings stay standing, and vanilla averages those points into a raid's centre (#154). Only the points go,
	 * no block and no mob. They are removed, not freed: a free bed next door would draw this test's villagers. Batches run one after the
	 * other, so a test that is alone in its environment is the only one running; a test that shares its environment is refused.
	 */
	static void forgetLeftoverPoi(GameTestHelper h, BlockPos centre, int radius) {
		BuildingTestSupport.assertOwnEnvironment(h);
		var poi = h.getLevel().getPoiManager();
		var yard = h.getBounds();
		for (var rec : poi.getInRange(t -> t.is(net.minecraft.tags.PoiTypeTags.VILLAGE), centre, radius,
				net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.IS_OCCUPIED).toList()) {
			if (!yard.contains(net.minecraft.world.phys.Vec3.atCenterOf(rec.getPos()))) poi.remove(rec.getPos());
		}
	}

	/** Vanilla puts a new raid's centre at the average of the occupied village points this close to where it is started. */
	static final int RAID_CENTRE_REACH = 64;

	/** A raid whose centre chunk is not loaded never ticks: say so when it starts, not as something else when the test runs out of ticks (#154). */
	static void assertRaidTicks(GameTestHelper h, net.minecraft.world.entity.raid.Raid raid, BlockPos startedAt) {
		h.assertTrue(h.getLevel().hasChunkAt(raid.getCenter()), "the raid's centre " + raid.getCenter().toShortString() + " is in a chunk that is not loaded; yard "
				+ h.getBounds() + ", occupied village points " + h.getLevel().getPoiManager().getInRange(t -> t.is(net.minecraft.tags.PoiTypeTags.VILLAGE),
						startedAt, RAID_CENTRE_REACH, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.IS_OCCUPIED)
						.map(p -> p.getPos().toShortString()).toList());
	}

	/** Twelve taken beds about 55 blocks from the Heart, as another test's houses leave them: they pull a raid's centre into an unloaded chunk (#154). */
	static void leaveBeds(GameTestHelper h) {
		var poi = h.getLevel().getPoiManager();
		var home = net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME);
		for (int i = 0; i < 12; i++) {
			BlockPos at = h.absolutePos(new BlockPos(3 + i, 1, -55));
			if (!poi.exists(at, t -> true)) poi.add(at, home);
			poi.take(t -> true, (t, p) -> p.equals(at), at, 1);
		}
	}

	/** Hands a player joined elsewhere to {@code reset}, so a test that fails part way does not leave them online for the next one. */
	static void track(ServerPlayer p) { PLAYERS.add(p); }

	static void untrack(ServerPlayer p) { PLAYERS.remove(p); }

	private static void removePlayers(MinecraftServer server) {
		for (ServerPlayer p : PLAYERS) server.getPlayerList().remove(p);
		PLAYERS.clear();
	}

	/** A real ServerPlayer (not the mock helper, which is always creative) with its own name and UUID. */
	public static ServerPlayer player(GameTestHelper h, String name, GameType mode) {
		return player(h, name, mode, (server, level, profile) -> new ServerPlayer(server, level, profile, ClientInformation.createDefault()));
	}

	/** Builds the player object, so a test can pass a subclass (for example one that records chat messages). */
	@FunctionalInterface
	public interface PlayerFactory {
		ServerPlayer create(MinecraftServer server, net.minecraft.server.level.ServerLevel level, GameProfile profile);
	}

	/** Like {@link #player(GameTestHelper, String, GameType)} with a custom ServerPlayer subclass. Tracked and removed by reset. */
	public static ServerPlayer player(GameTestHelper h, String name, GameType mode, PlayerFactory factory) {
		return player(h, name, mode, factory, null);
	}

	/** {@code connection} records packets when a test subclasses {@link Connection}. Null builds a plain one. */
	public static ServerPlayer player(GameTestHelper h, String name, GameType mode, PlayerFactory factory, Connection connection) {
		MinecraftServer server = h.getLevel().getServer();
		GameProfile profile = new GameProfile(UUID.randomUUID(), name);
		ServerPlayer p = factory.create(server, h.getLevel(), profile);
		Connection conn = connection == null ? new Connection(PacketFlow.SERVERBOUND) : connection;
		new EmbeddedChannel(conn);
		server.getPlayerList().placeNewPlayer(conn, p, CommonListenerCookie.createInitial(profile, false));
		p.setGameMode(mode);
		PLAYERS.add(p);
		if (p.isCreative() != (mode == GameType.CREATIVE)) {
			throw new IllegalStateException("player isCreative() does not match requested mode " + mode);
		}
		if (mode == GameType.SURVIVAL && p.hasInfiniteMaterials()) {
			throw new IllegalStateException("survival player has infinite materials");
		}
		return p;
	}

	/** Gives the player one Heart and places it at relBelow.above() (the click hits relBelow's top face... see plan). */
	public static void place(GameTestHelper h, ServerPlayer p, BlockPos relBelow) {
		ItemStack stack = new ItemStack(ModBlocks.VILLAGE_HEART_ITEM);
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		h.placeAt(p, stack, relBelow, Direction.UP);
	}

	/**
	 * #146 (Kees, 2026-12-20): a player releases the village by breaking the claimed Heart twice within 10 s. Asserts that the first break
	 * only warns (the Heart still stands, the village is still there) and returns what the second break did.
	 */
	public static boolean breakHeart(GameTestHelper h, ServerPlayer p, BlockPos abs) {
		MinecraftServer server = h.getLevel().getServer();
		boolean claimed = VillageClaims.current(server).isPresent();
		h.assertFalse(p.gameMode.destroyBlock(abs), "the first break of the claimed Heart only warns (#146)");
		h.assertTrue(h.getLevel().getBlockState(abs).is(ModBlocks.VILLAGE_HEART), "the Heart still stands after the first break");
		h.assertValueEqual(claimed, VillageClaims.current(server).isPresent(), "the first break releases nothing");
		return p.gameMode.destroyBlock(abs);
	}

	/** Reads the saved village back from disk through a brand-new DimensionDataStorage (what a restart would see). */
	public static dev.villageheart.world.VillageSavedData reload(MinecraftServer server) throws java.io.IOException {
		server.overworld().getDataStorage().saveAndJoin();
		java.nio.file.Path dir = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(
				net.minecraft.world.level.Level.OVERWORLD, server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("data");
		try (net.minecraft.world.level.storage.DimensionDataStorage fresh = new net.minecraft.world.level.storage.DimensionDataStorage(dir,
				server.getFixerUpper(), server.registryAccess())) {
			return fresh.get(dev.villageheart.world.VillageSavedData.TYPE);
		}
	}

	/**
	 * Test-relative block of a world position. {@code GameTestHelper.relativePos} is not the inverse of {@code absolutePos}:
	 * it rotates by the test rotation plus 180°, so on an unrotated test a round trip lands on the mirrored cell.
	 * This subtracts the origin. Our tests are never rotated; a rotated structure fails here.
	 */
	public static BlockPos rel(GameTestHelper h, BlockPos abs) {
		BlockPos origin = h.absolutePos(BlockPos.ZERO);
		BlockPos rel = abs.subtract(origin);
		if (!h.absolutePos(rel).equals(abs)) throw new AssertionError("the test is rotated; positions cannot be mapped back: " + abs);
		return rel;
	}

	public static int emeralds(GameTestHelper h, BlockPos relPos, double radius) {
		int n = 0;
		for (ItemEntity e : h.getEntities(EntityType.ITEM, relPos, radius)) {
			if (e.getItem().is(Items.EMERALD)) n += e.getItem().getCount();
		}
		return n;
	}

	/**
	 * #115: a test's villager outside its structure must not outlive it. Runs the shared clean-up, loads the chunk at {@code at} again
	 * with its entities (a villager saved away with an unloading chunk would be back), and expects no villager within 16 blocks.
	 */
	public static GameTestSequence assertNoVillagerLeftAt(GameTestHelper h, GameTestSequence seq, java.util.function.Supplier<BlockPos> at,
			String what) {
		long[] chunk = new long[1];
		seq = seq.thenExecute(() -> {
			reset(h);
			chunk[0] = net.minecraft.world.level.ChunkPos.asLong(at.get());
			TestChunks.force(h.getLevel(), net.minecraft.world.level.ChunkPos.getX(chunk[0]), net.minecraft.world.level.ChunkPos.getZ(chunk[0]));
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "the chunk of " + what + " and its entities are loaded", () ->
				h.assertTrue(h.getLevel().areEntitiesLoaded(chunk[0]), "entities not loaded yet"));
		return seq.thenExecute(() -> {
			var left = h.getLevel().getEntities(EntityType.VILLAGER, new net.minecraft.world.phys.AABB(at.get()).inflate(16), v -> v.isAlive());
			h.assertTrue(left.isEmpty(), left.size() + " villagers left by " + what + ": "
					+ left.stream().map(v -> v.getUUID() + " at " + v.blockPosition().toShortString()).toList());
		});
	}

	public static void done(GameTestHelper h) {
		reset(h);
		h.succeed();
	}
}
