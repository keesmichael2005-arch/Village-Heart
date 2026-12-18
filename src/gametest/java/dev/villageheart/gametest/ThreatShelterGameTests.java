package dev.villageheart.gametest;

import static dev.villageheart.gametest.GuardTestSupport.BARRACKS;
import static dev.villageheart.gametest.GuardTestSupport.floor;
import static dev.villageheart.gametest.GuardTestSupport.hireGuard;
import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;

import dev.villageheart.building.Buildings;
import dev.villageheart.core.Tier;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.farm.CropKind;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.room.RoomContents;
import dev.villageheart.core.room.RoomScan;
import dev.villageheart.core.siege.ThreatWarnings;
import dev.villageheart.gametest.raid.RaidStart;
import dev.villageheart.raid.ThreatMessages;
import dev.villageheart.raid.VillageBell;
import dev.villageheart.siege.LureSlots;
import dev.villageheart.siege.ZombieSiege;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.worker.guard.GuardActivities;
import dev.villageheart.worker.shelter.ShelterHold;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Layer 2 for the owner's shelter decision of 2026-11-11 (and 2026-11-12): when a raid or a zombie siege starts the village bell is rung,
 * a raid shows a title and a bold red chat line, a siege only the red line, and EVERY villager in the claim goes indoors (hired or not). Guards that are not training and not wounded stay out and fight.
 * Hired workers go back to work when it is over, and unhired villagers go back to their day.
 */
public class ThreatShelterGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	private record Note(ServerPlayer player, String key, boolean title, ThreatWarnings.Tone tone) {}

	/** Installs the recording sink. It must run after {@code BuildingTestSupport.begin}, whose reset puts the real sink back. */
	private static void listen(List<Note> notes) {
		ThreatMessages.setSinkForTest(new ThreatMessages.Sink() {
			@Override
			public void chat(ServerPlayer player, String key) { notes.add(new Note(player, key, false, ThreatWarnings.Tone.NOTICE)); }

			@Override
			public void chat(ServerPlayer player, String key, ThreatWarnings.Tone tone) { notes.add(new Note(player, key, false, tone)); }

			@Override
			public void title(ServerPlayer player, String key) { notes.add(new Note(player, key, true, ThreatWarnings.Tone.NOTICE)); }
		});
	}

	/** The owner's bold red start lines with this key. */
	private static long redLines(List<Note> notes, String key) {
		return notes.stream().filter(n -> !n.title && n.key.equals(key) && n.tone == ThreatWarnings.Tone.ALERT && n.player == BuildingTestSupport.owner()).count();
	}

	/** Every title the owner got, whatever its text. */
	private static long anyTitle(List<Note> notes) {
		return notes.stream().filter(n -> n.title && n.player == BuildingTestSupport.owner()).count();
	}

	private static long titles(List<Note> notes, String key) {
		return notes.stream().filter(n -> n.title && n.key.equals(key) && n.player == BuildingTestSupport.owner()).count();
	}

	/**
	 * A harvesting farmer and two unhired villagers standing outside, 12 to 25 blocks from a House with two beds. The raid starts: the
	 * bell rings once, the owner sees the title, all three are in the House within 900 ticks and still there 200 ticks later (vanilla's
	 * meeting point would pull the unhired ones out again). The raid stops: the farmer is back at the field and nobody is held.
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_everyone", structure = YARD, skyAccess = true, maxTicks = 9000)
	public void raidSendsEveryVillagerIndoors(GameTestHelper h) {
		begin(h);
		BlockPos house = new BlockPos(18, 0, 4);
		BlockPos store = new BlockPos(18, 0, 16);
		BlockPos farm = WorkerTestSupport.ORIGIN_A;
		Villager[] farmer = new Villager[1];
		Villager[] plain = new Villager[2];
		RoomScan[] scan = new RoomScan[1];
		Raid[] raid = new Raid[1];
		List<Note> notes = new ArrayList<>();
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			nearHeart(h);
			listen(notes);
			atTime(h, 3000);
			h.getLevel().getGameRules().set(GameRules.ADVANCE_TIME, false, h.getLevel().getServer());
			LumberTestSupport.grass(h, 0, 0, 31, 31);
			apron(h);
			WorkerTestSupport.farmhouse(h, farm, 1);
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 2, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.room(h, store, 5, 4);
			h.setBlock(BuildingTestSupport.inside(store, 0, 0, 3), Blocks.CHEST);
			h.setBlock(BuildingTestSupport.inside(store, 4, 0, 3), Blocks.CHEST);
			h.setBlock(BuildingTestSupport.inside(store, 2, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.FARMHOUSE, BuildingTestSupport.markerPos(farm, 5), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.STORAGE, BuildingTestSupport.markerPos(store, 5), Direction.NORTH);
			FarmTestSupport.field(h, 8, 14, 12, 17, CropKind.WHEAT, 7, false);
		});
		seq = seq.thenWaitUntil(() -> {
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(farm, 5), dev.villageheart.block.MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(store, 5), dev.villageheart.block.MarkerStatus.VALID);
		});
		seq = village(h, seq).thenExecute(() -> {
			farmer[0] = FarmTestSupport.hire(h, new BlockPos(6, 1, 16));
			farmer[0].getInventory().addItem(new ItemStack(Items.IRON_HOE));
			var houses = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE);
			h.assertTrue(houses.size() == 1 && houses.get(0).latestScan().isPresent(), "the house has a cached scan");
			scan[0] = houses.get(0).latestScan().get();
			Pos p = scan[0].positions(RoomContents.BED).get(0);
			farmer[0].getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(h.getLevel().dimension(), new BlockPos(p.x(), p.y(), p.z())));
			plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(10, 1, 24));
			plain[1] = WorkerTestSupport.spawnVillager(h, new BlockPos(28, 1, 10));
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 800, "the farmer is harvesting outdoors", () -> {
			h.assertTrue(farmer[0].getBrain().isActive(Activity.WORK), "farmer activity " + farmer[0].getBrain().getActiveNonCoreActivity().orElse(null));
			h.assertTrue(h.getLevel().canSeeSky(farmer[0].blockPosition()), "farmer outdoors at " + farmer[0].blockPosition());
		});
		seq = seq.thenExecute(() -> {
			for (Villager v : plain) h.assertTrue(!scan[0].contains(new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ())), "an unhired villager starts outside");
			raid[0] = start(h);
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 100, "the bell rang once and the owner sees the title", () -> {
			RaidStart.holdWaves(raid[0]);
			h.assertValueEqual(1, VillageBell.rings, "bell rings");
			h.assertTrue(VillageBell.lastBell != null && VillageBell.lastBell.equals(h.absolutePos(BuildingTestSupport.BELL)), "the village bell was the one rung");
			h.assertValueEqual(1L, titles(notes, ThreatWarnings.RAID_TITLE.key()), "titles for the owner");
			h.assertValueEqual(1L, redLines(notes, ThreatWarnings.RAID_START.key()), "the raid start: one bold red chat line, with the title");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "everyone is in the house", () -> {
			RaidStart.holdWaves(raid[0]);
			inside(h, farmer[0], scan[0], "farmer");
			inside(h, plain[0], scan[0], "unhired 1");
			inside(h, plain[1], scan[0], "unhired 2");
		});
		seq = seq.thenExecuteAfter(200, () -> {
			RaidStart.holdWaves(raid[0]);
			inside(h, farmer[0], scan[0], "farmer later");
			inside(h, plain[0], scan[0], "unhired 1 later");
			inside(h, plain[1], scan[0], "unhired 2 later");
			h.assertValueEqual(1, VillageBell.rings, "no second ring");
			raid[0].stop();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 300, "the farmer is back at work and nobody is held", () -> {
			h.assertTrue(farmer[0].getBrain().isActive(Activity.WORK), "farmer activity " + farmer[0].getBrain().getActiveNonCoreActivity().orElse(null));
			for (Villager v : plain) h.assertTrue(!v.getBrain().isActive(WorkerBrain.SHELTER), "unhired still sheltering");
			h.assertValueEqual(0, ShelterHold.count(), "held brains");
		});
		seq.thenExecute(() -> finish(h));
	}

	/**
	 * #112: a harvesting farmer shelters in the House for a raid, then the raid is won (every wave done, no raider alive). The farmer comes
	 * out, walks to the bell, celebrates there (a jump or a cheer is recorded) for about {@code CELEBRATE_TICKS}, and is back at work
	 * within that window plus its walk. #118 (Kees, 2026-12-18): an unhired villager that sheltered with it celebrates at the bell too, and
	 * then goes back to its own day (nobody holds its brain any more).
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_celebrate", structure = YARD, skyAccess = true, maxTicks = 8000)
	public void raidWonShelteredWorkerCelebratesAtTheBell(GameTestHelper h) {
		begin(h);
		dev.villageheart.worker.Celebrations.clearForTests();
		BlockPos house = new BlockPos(18, 0, 4);
		BlockPos farm = WorkerTestSupport.ORIGIN_A;
		Villager[] farmer = new Villager[1], plain = new Villager[1];
		RoomScan[] scan = new RoomScan[1];
		Raid[] raid = new Raid[1];
		long[] won = {-1}, arrived = {-1}, backAtWork = {-1}, plainArrived = {-1};
		net.minecraft.world.level.ChunkPos[] forced = new net.minecraft.world.level.ChunkPos[1];
		int cap = dev.villageheart.core.Balance.CELEBRATE_TICKS, walk = dev.villageheart.core.Balance.CELEBRATE_WALK_TICKS;
		h.onEachTick(() -> {
			Villager f = farmer[0];
			if (f == null || won[0] < 0) return;
			BlockPos bell = h.absolutePos(BuildingTestSupport.BELL);
			boolean atBell = f.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(bell)) <= dev.villageheart.core.Balance.MEET_RADIUS;
			if (arrived[0] < 0 && atBell && f.getBrain().isActive(WorkerBrain.CELEBRATE)) arrived[0] = h.getTick();
			Villager u = plain[0];
			if (u != null && plainArrived[0] < 0 && u.getBrain().isActive(WorkerBrain.CELEBRATE)
					&& u.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(bell)) <= dev.villageheart.core.Balance.MEET_RADIUS) plainArrived[0] = h.getTick();
			if (arrived[0] >= 0 && backAtWork[0] < 0 && f.getBrain().isActive(Activity.WORK)) backAtWork[0] = h.getTick();
		});
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			nearHeart(h);
			atTime(h, 3000);
			h.getLevel().getGameRules().set(GameRules.ADVANCE_TIME, false, h.getLevel().getServer());
			LumberTestSupport.grass(h, 0, 0, 31, 31);
			apron(h);
			fenceYard(h);
			WorkerTestSupport.farmhouse(h, farm, 1);
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 2, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.FARMHOUSE, BuildingTestSupport.markerPos(farm, 5), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
			FarmTestSupport.field(h, 8, 14, 12, 17, CropKind.WHEAT, 7, false);
		});
		seq = seq.thenWaitUntil(() -> {
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(farm, 5), dev.villageheart.block.MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID);
		});
		seq = village(h, seq).thenExecute(() -> {
			farmer[0] = FarmTestSupport.hire(h, new BlockPos(6, 1, 16));
			farmer[0].getInventory().addItem(new ItemStack(Items.IRON_HOE));
			var houses = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE);
			h.assertTrue(houses.size() == 1 && houses.get(0).latestScan().isPresent(), "the house has a cached scan");
			scan[0] = houses.get(0).latestScan().get();
			Pos p = scan[0].positions(RoomContents.BED).get(0);
			farmer[0].getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(h.getLevel().dimension(), new BlockPos(p.x(), p.y(), p.z())));
			plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(26, 1, 24));
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 800, "the farmer is working outdoors", () ->
				h.assertTrue(farmer[0].getBrain().isActive(Activity.WORK), "farmer activity " + farmer[0].getBrain().getActiveNonCoreActivity().orElse(null)));
		seq = seq.thenExecute(() -> raid[0] = start(h));
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "the farmer and the unhired villager shelter in the house", () -> {
			RaidStart.holdWaves(raid[0]);
			h.assertTrue(farmer[0].getBrain().isActive(WorkerBrain.SHELTER), "sheltering");
			inside(h, farmer[0], scan[0], "farmer");
			inside(h, plain[0], scan[0], "unhired");
		});
		seq = seq.thenExecute(() -> {
			// every wave is spawned and none is alive: the raid is won on its next tick
			var access = (dev.villageheart.gametest.mixin.RaidTestAccess) raid[0];
			access.villageheart$setStarted(true);
			access.villageheart$setGroupsSpawned(((dev.villageheart.mixin.RaidGroups) raid[0]).villageheart$numGroups());
			access.villageheart$setRaidCooldownTicks(0);
			raid[0].setRaidOmenLevel(1);
			// a raid ticks only while the chunk at its centre is loaded, and vanilla may move the centre to another village section (an earlier
			// test's POIs a structure or two away): that chunk can be unloaded, and the raid then never ends (seen once in 12 runs)
			forced[0] = new net.minecraft.world.level.ChunkPos(raid[0].getCenter());
			TestChunks.force(h.getLevel(), forced[0].x, forced[0].z); // let go of by VillageTestSupport.reset (#126), even when the test fails
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "the raid is won", () -> {
			var last = VillageClaims.current(h.getLevel().getServer()).orElseThrow().threats().lastRaid();
			h.assertTrue(last.isPresent() && last.get().outcome() == dev.villageheart.core.raid.RaidOutcome.VICTORY, "outcome " + last.map(r -> r.outcome().name()).orElse("none")
					+ ", raid victory " + raid[0].isVictory() + " over " + raid[0].isOver() + " stopped " + raid[0].isStopped() + " started " + raid[0].isStarted()
					+ " alive " + raid[0].getTotalRaidersAlive() + " groups " + raid[0].getGroupsSpawned() + "/" + ((dev.villageheart.mixin.RaidGroups) raid[0]).villageheart$numGroups()
					+ " omen " + raid[0].getRaidOmenLevel() + " tracked " + VillageClaims.current(h.getLevel().getServer()).orElseThrow().threats().raid().map(r -> r.vanillaId()).orElse(-1)
					+ " village " + h.getLevel().isVillage(raid[0].getCenter()) + " centre " + VillageTestSupport.rel(h, raid[0].getCenter())
					+ " difficulty " + h.getLevel().getDifficulty() + " raids rule " + h.getLevel().getGameRules().get(GameRules.RAIDS)
					+ " chunk " + h.getLevel().hasChunkAt(raid[0].getCenter()));
			if (won[0] < 0) won[0] = h.getTick();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, walk, "the farmer celebrates at the bell", () ->
				h.assertTrue(arrived[0] >= 0, "farmer at " + VillageTestSupport.rel(h, farmer[0].blockPosition()) + " activity " + farmer[0].getBrain().getActiveNonCoreActivity().orElse(null)
						+ " hostile " + farmer[0].getBrain().getMemory(MemoryModuleType.NEAREST_HOSTILE).map(e -> e.getType().toShortString() + " at "
								+ VillageTestSupport.rel(h, e.blockPosition()).toShortString() + " tags " + e.getTags()).orElse("-")
						+ " hurt by " + farmer[0].getBrain().getMemory(MemoryModuleType.HURT_BY_ENTITY).map(e -> e.getType().toShortString()).orElse("-")));
		seq = BuildingTestSupport.awaitWithin(h, seq, cap, "it jumps or cheers", () ->
				h.assertTrue(dev.villageheart.worker.Celebrations.jumps(farmer[0]) + dev.villageheart.worker.Celebrations.cheers(farmer[0]) > 0, "no jump or cheer yet"));
		seq = BuildingTestSupport.awaitWithin(h, seq, cap, "the unhired villager celebrates at the bell too", () -> {
			h.assertTrue(plainArrived[0] >= 0, "unhired at " + VillageTestSupport.rel(h, plain[0].blockPosition()) + " activity " + plain[0].getBrain().getActiveNonCoreActivity().orElse(null)
					+ " marked " + dev.villageheart.worker.Celebrations.marked(plain[0]) + " held " + ShelterHold.holds(plain[0].getBrain())
					+ " jumps " + dev.villageheart.worker.Celebrations.jumps(plain[0]) + " sheltering list " + dev.villageheart.worker.shelter.UnhiredShelter.shelteringNow().contains(plain[0]));
			h.assertTrue(dev.villageheart.worker.Celebrations.jumps(plain[0]) + dev.villageheart.worker.Celebrations.cheers(plain[0]) > 0, "the unhired villager has not jumped or cheered yet");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, cap + 200, "the farmer is back at work", () -> h.assertTrue(backAtWork[0] >= 0, "activity " + farmer[0].getBrain().getActiveNonCoreActivity().orElse(null)));
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "the unhired villager goes back to its day", () -> {
			h.assertTrue(!plain[0].getBrain().isActive(WorkerBrain.CELEBRATE) && !plain[0].getBrain().isActive(WorkerBrain.SHELTER), "unhired " + plain[0].getBrain().getActiveActivities());
			h.assertValueEqual(0, ShelterHold.count(), "held brains");
		});
		seq.thenExecute(() -> {
			long walked = arrived[0] - won[0], party = backAtWork[0] - arrived[0];
			System.out.println("[#112] walked to the bell in " + walked + " ticks, celebrated " + party + " ticks, "
					+ dev.villageheart.worker.Celebrations.jumps(farmer[0]) + " jumps, " + dev.villageheart.worker.Celebrations.cheers(farmer[0]) + " cheers");
			h.assertTrue(party >= cap - 40 && party <= cap + 100, "celebrated for about " + cap + " ticks: " + party);
			finish(h);
		});
	}

	/**
	 * #118 (Kees, 2026-12-18): a raid starts. A farmer carrying a harvest beside Storage and an unhired villager across the yard both run
	 * straight into their House (the farmer never goes to Storage first). Inside they walk about within the room, never leave it in 600 ticks
	 * of the raid, and the door stays shut while they shelter.
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_home", structure = YARD, skyAccess = true, maxTicks = 6000)
	public void raidEveryoneRunsHomeWalksInsideAndKeepsTheDoorShut(GameTestHelper h) {
		begin(h);
		BlockPos house = new BlockPos(18, 0, 4);
		BlockPos store = new BlockPos(18, 0, 16);
		BlockPos farm = WorkerTestSupport.ORIGIN_A;
		Villager[] who = new Villager[2];
		RoomScan[] scan = new RoomScan[1];
		Raid[] raid = new Raid[1];
		long[] started = {-1}, allIn = {-1};
		boolean[] atStorage = new boolean[1], left = new boolean[2], doorOpen = new boolean[1];
		String[] why = {""};
		List<java.util.Set<BlockPos>> cells = List.of(new java.util.HashSet<>(), new java.util.HashSet<>());
		h.onEachTick(() -> {
			if (started[0] < 0 || who[0] == null || scan[0] == null) return;
			for (BlockPos chest : new BlockPos[] {BuildingTestSupport.inside(store, 0, 0, 3), BuildingTestSupport.inside(store, 4, 0, 3)}) {
				if (who[0].position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(chest))) <= 2.5) atStorage[0] = true;
			}
			boolean bothIn = true;
			for (int i = 0; i < 2; i++) {
				Pos feet = new Pos(who[i].getBlockX(), who[i].getBlockY(), who[i].getBlockZ());
				boolean in = scan[0].contains(feet) || scan[0].contains(new Pos(feet.x(), feet.y() + 1, feet.z()));
				if (allIn[0] >= 0 && !in && !left[i]) {
					left[i] = true;
					why[0] += " villager " + i + " left at " + VillageTestSupport.rel(h, who[i].blockPosition()) + " on tick " + h.getTick();
				}
				if (allIn[0] >= 0) cells.get(i).add(who[i].blockPosition());
				bothIn &= in;
			}
			if (allIn[0] < 0 && bothIn) allIn[0] = h.getTick();
			BlockPos door = new BlockPos(scan[0].door().x(), scan[0].door().y(), scan[0].door().z());
			var state = h.getLevel().getBlockState(door);
			if (allIn[0] >= 0 && h.getTick() - allIn[0] > 40 && state.hasProperty(net.minecraft.world.level.block.DoorBlock.OPEN)
					&& state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) && !doorOpen[0]) {
				doorOpen[0] = true;
				why[0] += " the door was open on tick " + h.getTick();
			}
		});
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			nearHeart(h);
			atTime(h, 3000);
			h.getLevel().getGameRules().set(GameRules.ADVANCE_TIME, false, h.getLevel().getServer());
			LumberTestSupport.grass(h, 0, 0, 31, 31);
			apron(h);
			fenceYard(h);
			WorkerTestSupport.farmhouse(h, farm, 1);
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 2, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.room(h, store, 5, 4);
			h.setBlock(BuildingTestSupport.inside(store, 0, 0, 3), Blocks.CHEST);
			h.setBlock(BuildingTestSupport.inside(store, 4, 0, 3), Blocks.CHEST);
			h.setBlock(BuildingTestSupport.inside(store, 2, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.FARMHOUSE, BuildingTestSupport.markerPos(farm, 5), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
			BuildingTestSupport.placeMarker(h, BuildingType.STORAGE, BuildingTestSupport.markerPos(store, 5), Direction.NORTH);
			FarmTestSupport.field(h, 8, 14, 12, 17, CropKind.WHEAT, 7, false);
		});
		seq = seq.thenWaitUntil(() -> {
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(farm, 5), dev.villageheart.block.MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(store, 5), dev.villageheart.block.MarkerStatus.VALID);
		});
		seq = village(h, seq).thenExecute(() -> {
			who[0] = FarmTestSupport.hire(h, new BlockPos(14, 1, 14));
			who[0].getInventory().addItem(new ItemStack(Items.IRON_HOE));
			who[0].getInventory().addItem(new ItemStack(Items.WHEAT, 40)); // a harvest to take to Storage
			var houses = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE);
			h.assertTrue(houses.size() == 1 && houses.get(0).latestScan().isPresent(), "the house has a cached scan");
			scan[0] = houses.get(0).latestScan().get();
			h.assertTrue(scan[0].door() != null, "the house has a door");
			Pos p = scan[0].positions(RoomContents.BED).get(0);
			who[0].getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(h.getLevel().dimension(), new BlockPos(p.x(), p.y(), p.z())));
			who[1] = WorkerTestSupport.spawnVillager(h, new BlockPos(26, 1, 26));
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 400, "the farmer is at work", () ->
				h.assertTrue(who[0].getBrain().isActive(Activity.WORK), "farmer activity " + who[0].getBrain().getActiveNonCoreActivity().orElse(null)));
		seq = seq.thenExecute(() -> {
			raid[0] = start(h);
			started[0] = h.getTick();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "both are in the house", () -> {
			RaidStart.holdWaves(raid[0]);
			h.assertTrue(allIn[0] >= 0, "not both inside yet: farmer at " + VillageTestSupport.rel(h, who[0].blockPosition()) + ", unhired at "
					+ VillageTestSupport.rel(h, who[1].blockPosition()));
		});
		seq = seq.thenExecuteFor(600, () -> RaidStart.holdWaves(raid[0]));
		seq.thenExecute(() -> {
			h.assertTrue(!atStorage[0], "the farmer went to Storage before it sheltered");
			h.assertTrue(!left[0] && !left[1], "a villager left the house during the raid:" + why[0]);
			h.assertTrue(cells.get(0).size() >= 3 && cells.get(1).size() >= 3, "both walk about inside, not frozen: the farmer stood on " + cells.get(0).size()
					+ " cells, the unhired villager on " + cells.get(1).size());
			h.assertTrue(!doorOpen[0], "the door stays shut while they shelter:" + why[0]);
			raid[0].stop();
			finish(h);
		});
	}

	/** Guards that are not training and not wounded stay out and fight: on duty, awake, never in the shelter. The unhired villager hides. */
	@GameTest(environment = "villageheart-gametest:threat_shelter_guards", structure = YARD, skyAccess = true, maxTicks = 5000)
	public void raidGuardsStayOutAndUnhiredHide(GameTestHelper h) {
		begin(h);
		BlockPos house = new BlockPos(18, 0, 4);
		Villager[] guards = new Villager[2];
		Villager[] plain = new Villager[1];
		RoomScan[] scan = new RoomScan[1];
		Raid[] raid = new Raid[1];
		BlockPos[] marker = new BlockPos[1];
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			nearHeart(h);
			floor(h);
			apron(h);
			atTime(h, 3000);
			h.getLevel().getGameRules().set(GameRules.ADVANCE_TIME, false, h.getLevel().getServer());
			BuildingTestSupport.setTier(h, Tier.VILLAGE);
			marker[0] = BuildingTestSupport.room(h, BARRACKS, 6, 4);
			for (int i = 0; i < 2; i++) {
				h.setBlock(BuildingTestSupport.inside(BARRACKS, i, 0, 0), Blocks.GRINDSTONE.defaultBlockState());
				WorkerTestSupport.bed(h, BuildingTestSupport.inside(BARRACKS, i, 0, 2));
			}
			h.setBlock(BuildingTestSupport.inside(BARRACKS, 5, 0, 0), Blocks.CHEST.defaultBlockState());
			h.setBlock(BuildingTestSupport.inside(BARRACKS, 5, 0, 2), Blocks.CHEST.defaultBlockState());
			h.setBlock(BuildingTestSupport.inside(BARRACKS, 5, 0, 1), Blocks.TORCH.defaultBlockState());
			BuildingTestSupport.placeMarker(h, BuildingType.BARRACKS, marker[0], Direction.NORTH);
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
		});
		seq = seq.thenWaitUntil(() -> {
			BuildingTestSupport.assertStatus(h, marker[0], dev.villageheart.block.MarkerStatus.VALID);
			BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID);
		});
		seq = village(h, seq).thenExecute(() -> {
			for (int i = 0; i < 2; i++) guards[i] = hireGuard(h, BuildingTestSupport.inside(BARRACKS, i, 0, 1), Optional.empty());
			scan[0] = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE).get(0).latestScan().orElseThrow();
			plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(24, 1, 20));
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 800, "both guards are asleep on their night shift", () -> {
			for (Villager g : guards) h.assertTrue(g.isSleeping(), "guard asleep " + g.getBrain().getActiveActivities());
		});
		seq = seq.thenExecute(() -> raid[0] = start(h));
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "both guards are up, on duty and not in the shelter", () -> {
			RaidStart.holdWaves(raid[0]);
			for (Villager g : guards) {
				h.assertTrue(g.getBrain().isActive(GuardActivities.DUTY) && !g.isSleeping(), "guard duty " + g.getBrain().getActiveActivities());
				h.assertTrue(!g.getBrain().isActive(WorkerBrain.SHELTER) && !ShelterHold.holds(g.getBrain()), "guard must not shelter");
			}
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "the unhired villager is in the house", () -> {
			RaidStart.holdWaves(raid[0]);
			inside(h, plain[0], scan[0], "unhired");
			for (Villager g : guards) h.assertTrue(g.getBrain().isActive(GuardActivities.DUTY), "guard still on duty");
		});
		seq.thenExecute(() -> {
			raid[0].stop();
			finish(h);
		});
	}

	/** A vanilla walk target the shelter walk inherited is dropped within this many ticks of the shelter starting (measured: 1, in 15 runs). */
	static final int STALE_TARGET_BOUND = 40;

	/**
	 * #60, #80: a villager can go into the shelter still holding a vanilla walk target from just before (a stroll, the Storage, the bell it
	 * was walking to). Vanilla's core {@code MoveToTargetSink} kept walking to it while the shelter walk ({@code WalkTo}) walked the villager
	 * to the house: each stopped the other's path, and with the bell block itself as the target (never reached) the tug lasted the whole raid.
	 * In CI the villager drifted off the yard and was not in the house after 900 ticks. Here the unhired villager gets that left-over target
	 * (the bell block) the tick its shelter starts: the walk must drop it at once and take the villager into the house.
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_stale_target", structure = YARD, skyAccess = true, maxTicks = 5000)
	public void shelterWalkDropsAStaleVanillaWalkTarget(GameTestHelper h) {
		begin(h);
		BlockPos house = new BlockPos(18, 0, 4);
		Villager[] plain = new Villager[1];
		RoomScan[] scan = new RoomScan[1];
		Raid[] raid = new Raid[1];
		long[] given = {-1}, dropped = {-1};
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			nearHeart(h);
			floor(h);
			apron(h);
			atTime(h, 3000);
			h.getLevel().getGameRules().set(GameRules.ADVANCE_TIME, false, h.getLevel().getServer());
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
		});
		seq = seq.thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID));
		// before the village check: vanilla only counts a bell or bed somebody has claimed
		seq = seq.thenExecute(() -> plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(24, 1, 20)));
		seq = village(h, seq).thenExecute(() -> scan[0] = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE).get(0).latestScan().orElseThrow());
		// the tick the shelter starts, the villager still has a vanilla walk target: the bell block (a target it can never stand in)
		h.onEachTick(() -> {
			Villager v = plain[0];
			if (v == null || v.isRemoved()) return;
			var brain = v.getBrain();
			if (given[0] < 0 && brain.isActive(WorkerBrain.SHELTER)) {
				brain.setMemory(MemoryModuleType.WALK_TARGET, new net.minecraft.world.entity.ai.memory.WalkTarget(h.absolutePos(BuildingTestSupport.BELL), 0.5F, 0));
				given[0] = h.getTick();
			} else if (given[0] >= 0 && dropped[0] < 0 && !brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
				dropped[0] = h.getTick();
			}
		});
		seq = seq.thenExecute(() -> raid[0] = start(h));
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "the unhired villager is in the shelter activity with the old walk target", () -> {
			RaidStart.holdWaves(raid[0]);
			h.assertTrue(given[0] >= 0, "not sheltering yet: " + plain[0].getBrain().getActiveActivities());
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "the unhired villager is in the house", () -> {
			RaidStart.holdWaves(raid[0]);
			inside(h, plain[0], scan[0], "unhired");
		});
		seq.thenExecute(() -> {
			h.assertTrue(dropped[0] >= 0 && dropped[0] - given[0] <= STALE_TARGET_BOUND, "the old walk target was still there "
					+ (dropped[0] < 0 ? "when the villager got in, " + (h.getTick() - given[0]) : String.valueOf(dropped[0] - given[0])) + " ticks after the shelter began");
			raid[0].stop();
			finish(h);
		});
	}

	/**
	 * A zombie siege starts: the bell rings, "The dead are coming!" is a red chat line (no title), and an unhired villager outside goes indoors.
	 * The siege's one zombie has its AI off and is invulnerable, so it stays where it spawned and the siege keeps running for the test.
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_siege", structure = YARD, skyAccess = true, maxTicks = 5000)
	public void siegeRingsBellAndSendsVillagersIndoors(GameTestHelper h) {
		begin(h);
		BlockPos house = new BlockPos(18, 0, 4);
		Villager[] plain = new Villager[1];
		RoomScan[] scan = new RoomScan[1];
		List<Note> notes = new ArrayList<>();
		GameTestSequence seq = safeDay(h, BuildingTestSupport.begin(h)).thenExecute(() -> {
			nearHeart(h);
			listen(notes);
			h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
			ensureDay(h);
			LumberTestSupport.grass(h, 0, 0, 31, 31);
			apron(h);
			fenceYard(h);
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
		});
		seq = seq.thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			scan[0] = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE).get(0).latestScan().orElseThrow();
			plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(24, 1, 20));
			ZombieSiegeGameTests.pad(h, ZombieSiegeGameTests.heartRel(h), 44);
		});
		// A chunk forced this tick is not entity-ticking yet, and a siege that finds no ticking cell on its first try does not try again.
		List<String> exits = watchYardExits(h, plain);
		seq = seq.thenIdle(100).thenExecute(() -> ZombieSiege.startNow(h.getLevel().getServer(), 1));
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "the siege has its zombie", () -> {
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).orElseThrow().threats().siege().isPresent(), "no siege record yet");
			List<Zombie> zombies = h.getLevel().getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(160),
					z -> z.getTags().contains(LureSlots.SIEGE_TAG));
			h.assertTrue(!zombies.isEmpty(), "no siege zombie");
			// No AI keeps it where it spawned, and invulnerable keeps the daylight from burning it: a dead zombie ends the siege and with it the shelter.
			for (Zombie z : zombies) {
				z.setNoAi(true);
				z.setInvulnerable(true);
			}
		});
		seq = seq.thenExecute(() -> {
			h.assertValueEqual(1, VillageBell.rings, "the siege rang the bell once");
			h.assertTrue(VillageBell.lastBell != null && VillageBell.lastBell.equals(h.absolutePos(BuildingTestSupport.BELL)), "the village bell");
			h.assertValueEqual(1L, redLines(notes, ThreatWarnings.SIEGE_START.key()), "the siege start: one bold red chat line");
			h.assertValueEqual(0L, anyTitle(notes), "the siege shows no title at all (owner, 2026-11-12)");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "the unhired villager is in the house", () -> inside(h, plain[0], scan[0], "unhired", exits));
		seq.thenExecute(() -> {
			for (Zombie z : h.getLevel().getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(160),
					z -> z.getTags().contains(LureSlots.SIEGE_TAG))) z.discard();
			finish(h);
		});
	}

	/**
	 * Owner rule: every villager in the claim goes indoors for a siege too, and stays there while it lasts. Two unhired villagers stand
	 * outside, 12 to 25 blocks from a House with two beds. The siege starts: the bell rings once, both are in the House and in the mod's
	 * shelter activity ({@link WorkerBrain#SHELTER}, held by {@link ShelterHold}), and for 650 ticks after the bell they never leave it or
	 * drop the hold. Vanilla's own hide after a bell is short, so only {@code UnhiredShelter} keeps them in for a siege that lasts the
	 * night. The siege ends: they celebrate at the bell (#118), then nobody is held any more.
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_siege_hold", structure = YARD, skyAccess = true, maxTicks = 9000)
	public void siegeKeepsUnhiredVillagersIndoors(GameTestHelper h) {
		begin(h);
		BlockPos house = new BlockPos(18, 0, 4);
		Villager[] plain = new Villager[2];
		RoomScan[] scan = new RoomScan[1];
		long[] bell = new long[1];
		GameTestSequence seq = safeDay(h, BuildingTestSupport.begin(h)).thenExecute(() -> {
			nearHeart(h);
			h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
			ensureDay(h);
			LumberTestSupport.grass(h, 0, 0, 31, 31);
			apron(h);
			fenceYard(h);
			BuildingTestSupport.room(h, house, 5, 4);
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 0, 0, 1));
			WorkerTestSupport.bed(h, BuildingTestSupport.inside(house, 2, 0, 1));
			h.setBlock(BuildingTestSupport.inside(house, 4, 0, 3), Blocks.TORCH);
			BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, BuildingTestSupport.markerPos(house, 5), Direction.NORTH);
		});
		seq = seq.thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(house, 5), dev.villageheart.block.MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			scan[0] = Buildings.valid(h.getLevel().getServer(), BuildingType.HOUSE).get(0).latestScan().orElseThrow();
			plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(24, 1, 20));
			plain[1] = WorkerTestSupport.spawnVillager(h, new BlockPos(10, 1, 24));
			for (Villager v : plain) {
				h.assertTrue(!scan[0].contains(new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ())), "an unhired villager starts outside");
				h.assertTrue(!ShelterHold.holds(v.getBrain()), "nobody is held before the siege");
			}
			ZombieSiegeGameTests.pad(h, ZombieSiegeGameTests.heartRel(h), 44);
		});
		// A chunk forced this tick is not entity-ticking yet, and a siege that finds no ticking cell on its first try does not try again.
		List<String> exits = watchYardExits(h, plain);
		seq = seq.thenIdle(100).thenExecute(() -> {
			ZombieSiege.startNow(h.getLevel().getServer(), 1);
			bell[0] = h.getLevel().getGameTime();
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 200, "the siege has its zombie", () -> {
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).orElseThrow().threats().siege().isPresent(), "no siege record yet");
			List<Zombie> zombies = siegeZombies(h);
			h.assertTrue(!zombies.isEmpty(), "no siege zombie");
			// No AI keeps it where it spawned, and invulnerable keeps the daylight from burning it: a dead zombie ends the siege and with it the shelter.
			for (Zombie z : zombies) {
				z.setNoAi(true);
				z.setInvulnerable(true);
			}
		});
		seq = seq.thenExecute(() -> h.assertValueEqual(1, VillageBell.rings, "the siege rang the bell once"));
		seq = BuildingTestSupport.awaitWithin(h, seq, 900, "both unhired villagers are in the house, held in the shelter activity", () -> {
			for (Zombie z : siegeZombies(h)) {
				z.setNoAi(true);
				z.setInvulnerable(true);
			}
			for (int i = 0; i < 2; i++) {
				inside(h, plain[i], scan[0], "unhired " + (i + 1), exits);
				h.assertTrue(plain[i].getBrain().isActive(WorkerBrain.SHELTER) && ShelterHold.holds(plain[i].getBrain()),
						"unhired " + (i + 1) + " is in the house but not held in the shelter activity: " + plain[i].getBrain().getActiveActivities());
			}
		});
		// From here to 650 ticks after the bell the check is every tick, not a wait: a villager that walks out (or is let go) fails at once.
		seq = seq.thenWaitUntil(() -> h.assertTrue(h.getLevel().getGameTime() - bell[0] >= 600, "waiting for vanilla's hide to have run out"));
		seq = seq.thenExecuteFor(50, () -> {
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).orElseThrow().threats().siege().isPresent(), "the siege is still running");
			h.assertTrue(h.getLevel().getGameTime() - bell[0] >= 600, "past vanilla's hide time");
			for (Zombie z : siegeZombies(h)) {
				z.setNoAi(true);
				z.setInvulnerable(true);
			}
			for (int i = 0; i < 2; i++) {
				inside(h, plain[i], scan[0], "unhired " + (i + 1) + " late", exits);
				h.assertTrue(plain[i].getBrain().isActive(WorkerBrain.SHELTER) && ShelterHold.holds(plain[i].getBrain()),
						"unhired " + (i + 1) + " dropped out of the shelter " + (h.getLevel().getGameTime() - bell[0]) + " ticks after the bell: "
								+ plain[i].getBrain().getActiveActivities());
			}
			h.assertTrue(ShelterHold.count() >= 2, "held brains " + ShelterHold.count());
		});
		// The siege counts a zombie as dead when it is there and not alive (a discarded one reads as unloaded), so kill it.
		seq = seq.thenExecute(() -> {
			for (Zombie z : siegeZombies(h)) {
				z.setInvulnerable(false);
				z.kill(h.getLevel());
			}
		});
		// #118 (Kees, 2026-12-18): when the siege ends they come out and celebrate at the bell first, then nobody is held any more
		seq = BuildingTestSupport.awaitWithin(h, seq, 400, "the siege ended and nobody shelters", () -> {
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).orElseThrow().threats().siege().isEmpty(), "the siege is still recorded");
			for (Villager v : plain) h.assertTrue(!v.getBrain().isActive(WorkerBrain.SHELTER), "unhired still sheltering");
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, dev.villageheart.core.Balance.CELEBRATE_WALK_TICKS + dev.villageheart.core.Balance.CELEBRATE_TICKS + 200,
				"the celebration is over and nobody is held", () -> {
			for (Villager v : plain) h.assertTrue(!v.getBrain().isActive(WorkerBrain.CELEBRATE), "unhired still celebrating");
			h.assertValueEqual(0, ShelterHold.count(), "held brains");
		});
		seq.thenExecute(() -> finish(h));
	}

	private static List<Zombie> siegeZombies(GameTestHelper h) {
		return h.getLevel().getEntitiesOfClass(Zombie.class, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(160),
				z -> z.getTags().contains(LureSlots.SIEGE_TAG));
	}

	/**
	 * No valid House and no valid room is in reach (the old village outside the ring, say). The unhired villager still goes to its own bed
	 * rather than stand in the open: the planner's last resort. It stays there while the raid lasts.
	 */
	@GameTest(environment = "villageheart-gametest:threat_shelter_own_bed", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void unhiredVillagerWithNoHouseGoesToItsOwnBed(GameTestHelper h) {
		begin(h);
		Villager[] plain = new Villager[1];
		Raid[] raid = new Raid[1];
		BlockPos bed = new BlockPos(24, 1, 24);
		GameTestSequence seq = BuildingTestSupport.begin(h).thenExecute(() -> {
			nearHeart(h);
			ensureDay(h);
			LumberTestSupport.grass(h, 0, 0, 31, 31);
			apron(h);
			WorkerTestSupport.bed(h, bed.below());
			BlockPos bell = h.absolutePos(BuildingTestSupport.BELL);
			h.getLevel().getPoiManager().take(type -> type.is(net.minecraft.tags.PoiTypeTags.VILLAGE), (type, pos) -> pos.equals(bell), bell, 1);
		});
		seq = village(h, seq).thenExecute(() -> {
			plain[0] = WorkerTestSupport.spawnVillager(h, new BlockPos(6, 1, 6));
			plain[0].getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(h.getLevel().dimension(), h.absolutePos(bed.below())));
			raid[0] = start(h);
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 700, "the villager is at its own bed", () -> {
			RaidStart.holdWaves(raid[0]);
			h.assertTrue(plain[0].getBrain().isActive(WorkerBrain.SHELTER), "activity " + plain[0].getBrain().getActiveNonCoreActivity().orElse(null));
			double d = plain[0].position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(bed.below())));
			h.assertTrue(d <= 2.5, "distance to the bed " + d);
		});
		seq.thenExecute(() -> {
			raid[0].stop();
			finish(h);
		});
	}

	/**
	 * #57: ground at the yard's level for {@link #APRON} blocks round the 32 by 32 yard. The yard stands two blocks above the world's flat
	 * ground, so a villager that stepped out (a stroll, vanilla's hide after the bell) could never climb back, and its shelter walk ended
	 * below the edge nearest its bed: twice in CI, both times at (19, -2, -2) north of the bed at (19, 1, 7). A real village has no such
	 * cliff. Only cells outside the yard are touched.
	 */
	private static final int APRON = 4;

	private static void apron(GameTestHelper h) {
		for (int x = -APRON; x <= 31 + APRON; x++) for (int z = -APRON; z <= 31 + APRON; z++) {
			if (x >= 0 && x <= 31 && z >= 0 && z <= 31) continue;
			h.setBlock(new BlockPos(x, -2, z), Blocks.DIRT);
			h.setBlock(new BlockPos(x, -1, z), Blocks.GRASS_BLOCK);
			for (int y = 0; y <= 2; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
		}
	}

	/**
	 * #57: a fence ring one block outside the yard, on the apron. CI showed the unhired villager's shelter walk itself leaving the yard to the
	 * north (left on tick 254 at (25, 0, -1), walking to the house at (21, 1, 7)) and ending below the apron's edge. The siege tests use
	 * it (their zombie has no AI, so a fence changes nothing but where the villager can walk), and the celebration test (#112), whose farmer
	 * otherwise took a spot round the bell on the apron and walked off its edge.
	 */
	private static void fenceYard(GameTestHelper h) {
		for (int i = -1; i <= 32; i++) {
			h.setBlock(new BlockPos(i, 0, -1), Blocks.OAK_FENCE);
			h.setBlock(new BlockPos(i, 0, 32), Blocks.OAK_FENCE);
			h.setBlock(new BlockPos(-1, 0, i), Blocks.OAK_FENCE);
			h.setBlock(new BlockPos(32, 0, i), Blocks.OAK_FENCE);
		}
	}

	private static void inside(GameTestHelper h, Villager v, RoomScan scan, String who) {
		inside(h, v, scan, who, List.of());
	}

	/**
	 * #57: the first tick each villager leaves the 32 by 32 yard (or drops below its floor), with its activity and walk target then.
	 * Two siege runs failed with the unhired villager stuck outside the yard, two blocks below the floor, and the message did not say how.
	 */
	private static List<String> watchYardExits(GameTestHelper h, Villager[] vs) {
		List<String> exits = new ArrayList<>();
		boolean[] out = new boolean[vs.length];
		h.onEachTick(() -> {
			for (int i = 0; i < vs.length; i++) {
				Villager v = vs[i];
				if (v == null || out[i] || v.isRemoved()) continue;
				BlockPos r = VillageTestSupport.rel(h, v.blockPosition());
				if (r.getX() >= 0 && r.getX() <= 31 && r.getZ() >= 0 && r.getZ() <= 31 && r.getY() >= 0) continue;
				out[i] = true;
				exits.add("villager " + i + " left the yard on tick " + h.getTick() + " at " + r.toShortString() + " activity "
						+ v.getBrain().getActiveNonCoreActivity().orElse(null) + " walk "
						+ v.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(w -> VillageTestSupport.rel(h, w.getTarget().currentBlockPosition()).toShortString()).orElse("-")
						+ " hurt " + v.getBrain().hasMemoryValue(MemoryModuleType.HURT_BY) + " hostile " + v.getBrain().hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE));
			}
		});
		return exits;
	}

	private static void inside(GameTestHelper h, Villager v, RoomScan scan, String who, List<String> exits) {
		Pos feet = new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ());
		h.assertTrue(scan.contains(feet) || scan.contains(new Pos(feet.x(), feet.y() + 1, feet.z())), who + " is not in the house, at " + VillageTestSupport.rel(h, v.blockPosition())
				+ " on " + h.getLevel().getBlockState(v.blockPosition().below()).getBlock() + " over " + h.getLevel().getBlockState(v.blockPosition().below(2)).getBlock()
				+ " exits " + exits + " activity "
				+ v.getBrain().getActiveNonCoreActivity().orElse(null) + " walk " + v.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(w -> w.getTarget().currentBlockPosition().toShortString()).orElse("-")
				+ " home " + v.getBrain().getMemory(MemoryModuleType.HOME).map(g -> g.pos().toShortString()).orElse("-") + " has shelter " + dev.villageheart.worker.shelter.ShelterRuntime.hasTarget(v));
		h.assertTrue(!h.getLevel().canSeeSky(v.blockPosition()), who + ": the roof hides the sky at " + feet);
	}

	/** Vanilla only starts a raid at a spot it already calls a village. */
	private static GameTestSequence village(GameTestHelper h, GameTestSequence seq) {
		BlockPos at = new BlockPos(3, 0, 1);
		return BuildingTestSupport.awaitWithin(h, seq, 200, "vanilla treats the spot by the Heart as a village", () ->
				h.assertTrue(h.getLevel().isVillage(h.absolutePos(at)), "not a village yet"));
	}

	private static Raid start(GameTestHelper h) {
		h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
		Raid raid = RaidStart.start(BuildingTestSupport.owner(), h.absolutePos(new BlockPos(3, 0, 1)), 1);
		RaidStart.holdWaves(raid);
		return raid;
	}

	private static void finish(GameTestHelper h) {
		h.getLevel().getGameRules().set(GameRules.ADVANCE_TIME, true, h.getLevel().getServer());
		VillageTestSupport.done(h);
		end(h);
	}
	/** These tests need daylight for a few hundred ticks, not a frozen clock: move the clock only when the day is about to end or has not begun. */
	private static void ensureDay(GameTestHelper h) {
		long t = Math.floorMod(h.getLevel().getDayTime(), 24000L);
		if (t < 2000 || t > 8000) atTime(h, 3000);
	}

	/** A time of day on the current day, so the change never looks like a run of missed dawns to a test running beside this one. */
	private static void atTime(GameTestHelper h, int tick) {
		long now = h.getLevel().getDayTime();
		long base = Math.floorDiv(now, 24000L) * 24000L;
		h.getLevel().setDayTime(base + Math.floorMod(tick, 24000));
	}

	/**
	 * Roll days and the siege's end read the game-time day. A test that crosses a multiple of 24000 game ticks would see its pending
	 * threat belong to yesterday, so it waits for a game day with at least 3000 ticks left. The wait is at most 3000 ticks.
	 */
	private static GameTestSequence safeDay(GameTestHelper h, GameTestSequence seq) {
		return seq.thenWaitUntil(() -> h.assertTrue(Math.floorMod(h.getLevel().getGameTime(), 24000L) < 21000, "waiting for the next game day to begin"));
	}


	/** Threat lines go to the players near the Heart, and the claiming owner is placed wherever the test world spawns them. */
	private static void nearHeart(GameTestHelper h) {
		BlockPos p = h.absolutePos(new BlockPos(3, 1, 3));
		BuildingTestSupport.owner().teleportTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
	}
}
