package dev.villageheart.gametest;

import static dev.villageheart.gametest.BuildingTestSupport.*;
import static dev.villageheart.gametest.TavernTestSupport.*;

import dev.villageheart.block.MarkerStatus;
import dev.villageheart.core.Balance;
import dev.villageheart.core.tavern.TavernEvening;
import dev.villageheart.tavern.TavernAttachments;
import dev.villageheart.tavern.TavernShow;
import dev.villageheart.tavern.Taverns;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.world.VillageClaims;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;
import dev.villageheart.core.building.Reason;
import dev.villageheart.core.building.Thing;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;

/** The Tavern (#116): the building, the evening there, the music and the cheerful morning. Helpers in {@link TavernTestSupport}. */
public class TavernGameTests {
	private static final String Y = YARD;

	// ---- the building (step 2) ------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:tavern_valid", structure = Y, skyAccess = true, maxTicks = 400)
	public void aTavernWithTablesNoteBlockAndJukeboxIsValid(GameTestHelper h) {
		BlockPos[] marker = new BlockPos[1];
		GameTestSequence seq = begin(h).thenExecute(() -> marker[0] = tavern(h, 2));
		seq = awaitWithin(h, seq, 40, "green", () -> {
			assertStatus(h, marker[0], MarkerStatus.VALID);
			h.assertTrue(reasons(h, marker[0]).isEmpty(), "no reasons: " + reasons(h, marker[0]));
		});
		seq.thenExecute(() -> VillageTestSupport.done(h));
	}

	@GameTest(environment = "villageheart-gametest:tavern_one_table", structure = Y, skyAccess = true, maxTicks = 400)
	public void aMissingTableSaysNeeds1MoreTable(GameTestHelper h) {
		BlockPos[] marker = new BlockPos[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			marker[0] = tavern(h, 1);
			// a fence alone and a plate on the floor are no tables
			h.setBlock(BuildingTestSupport.inside(ORIGIN, 4, 0, 2), net.minecraft.world.level.block.Blocks.OAK_FENCE);
			h.setBlock(BuildingTestSupport.inside(ORIGIN, 3, 0, 3), net.minecraft.world.level.block.Blocks.OAK_PRESSURE_PLATE);
		});
		seq = awaitWithin(h, seq, 40, "red", () -> assertStatus(h, marker[0], MarkerStatus.INVALID));
		seq = seq.thenExecute(() -> {
			h.assertValueEqual(List.of(Reason.needsMore(1, Thing.TABLE)), reasons(h, marker[0]), "reasons");
			h.assertValueEqual("Needs 1 more table", reasons(h, marker[0]).get(0).message(), "message");
			table(h, TABLE_B);
		});
		seq = awaitWithin(h, seq, 40, "green with the second table", () -> assertStatus(h, marker[0], MarkerStatus.VALID));
		seq.thenExecute(() -> VillageTestSupport.done(h));
	}

	// ---- the evening (step 4) -------------------------------------------------------------------

	private static final int WALK = 600;

	/** Three goers: the bell meeting at 9500, then at 10000 each walks to the tavern and stands at its own spot at a table. */
	@GameTest(environment = "villageheart-gametest:tavern_goers_walk", structure = Y, skyAccess = true, maxTicks = 2400)
	public void goersWalkToTheTavernAfterTheMeeting(GameTestHelper h) {
		Villager[] v = new Villager[3];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			for (int i = 0; i < v.length; i++) v[i] = worker(h, i, true);
			at(h, 9500);
		});
		seq = awaitWithin(h, seq, 40, "the meeting at 9500", () -> {
			for (Villager x : v) h.assertTrue(active(x, Activity.MEET), "MEET: " + what(h, x));
		});
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_MEET_END));
		seq = awaitWithin(h, seq, 40, "off to the tavern at 10000", () -> {
			for (Villager x : v) h.assertTrue(active(x, WorkerBrain.TAVERN), "TAVERN: " + what(h, x));
		});
		seq = awaitWithin(h, seq, WALK, "each at its own spot at a table", () -> {
			Set<BlockPos> taken = new HashSet<>();
			for (Villager x : v) {
				BlockPos s = spotOf(h, x);
				h.assertTrue(s != null && inTavern(h, x), "at a table: " + what(h, x));
				h.assertTrue(taken.add(s), "a spot of its own: " + s);
			}
		});
		seq = seq.thenIdle(100).thenExecute(() -> {
			for (Villager x : v) h.assertTrue(spotOf(h, x) != null && active(x, WorkerBrain.TAVERN), "still at its table: " + what(h, x));
		});
		seq.thenExecute(() -> finish(h));
	}

	/**
	 * #118 with #116: a siege starts in the evening while two goers stand at their tables. They leave the tavern evening at once and shelter
	 * (here the tavern is the only valid room, so it is their shelter too); nobody stays in the TAVERN activity.
	 */
	@GameTest(environment = "villageheart-gametest:tavern_siege", structure = Y, skyAccess = true, maxTicks = 2400)
	public void aSiegeInTheEveningSendsTheGoersToShelter(GameTestHelper h) {
		Villager[] v = new Villager[2];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			for (int i = 0; i < v.length; i++) v[i] = worker(h, i, true);
			at(h, Balance.TAVERN_MEET_END);
		});
		seq = awaitWithin(h, seq, WALK, "both at a table", () -> {
			for (Villager x : v) h.assertTrue(spotOf(h, x) != null && active(x, WorkerBrain.TAVERN), "at a table: " + what(h, x));
		});
		seq = seq.thenExecute(() -> {
			// a recorded siege with one zombie still to kill: it stays on (no zombie is needed for the shelter rule) as long as sieges are on
			// and the world is not peaceful, which an earlier test of the run may have left otherwise
			h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
			h.getLevel().getGameRules().set(dev.villageheart.siege.SiegeGamerules.SIEGES, true, h.getLevel().getServer());
			int day = dev.villageheart.core.siege.ThreatRoll.day(h.getLevel().getGameTime());
			VillageClaims.data(h.getLevel().getServer()).update(s -> s.withThreats(s.threats().withSiege(
					java.util.Optional.of(new dev.villageheart.core.siege.SiegeRecord(day, List.of(), 1, 0, 0)))));
		});
		seq = awaitWithin(h, seq, 100, "both shelter", () -> {
			for (Villager x : v) {
				h.assertTrue(active(x, WorkerBrain.SHELTER) && !active(x, WorkerBrain.TAVERN), "sheltering: " + what(h, x) + " siege "
						+ VillageClaims.current(h.getLevel().getServer()).map(st -> st.threats().siege().toString()).orElse("no village"));
				h.assertTrue(dev.villageheart.worker.shelter.ShelterRuntime.hasTarget(x), "with a shelter to go to: " + what(h, x));
			}
		});
		seq.thenExecute(() -> {
			VillageClaims.data(h.getLevel().getServer()).update(s -> s.withThreats(s.threats().withSiege(java.util.Optional.empty())));
			finish(h);
		});
	}

	/** One goer and one home-goer: at 10000 the home-goer leaves the bell for home, the goer for the tavern. */
	@GameTest(environment = "villageheart-gametest:tavern_home_goers", structure = Y, skyAccess = true, maxTicks = 2000)
	public void homeGoersGoHomeAt10000(GameTestHelper h) {
		Villager[] v = new Villager[2];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			v[0] = worker(h, 0, true);
			v[1] = worker(h, 1, false);
			at(h, 9900);
		});
		seq = awaitWithin(h, seq, 40, "both at the meeting at 9900", () -> {
			for (Villager x : v) h.assertTrue(active(x, Activity.MEET), "MEET: " + what(h, x));
		});
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_MEET_END));
		seq = awaitWithin(h, seq, 40, "the goer to the tavern, the other home", () -> {
			h.assertTrue(active(v[0], WorkerBrain.TAVERN), "goer: " + what(h, v[0]));
			h.assertTrue(active(v[1], WorkerBrain.GO_HOME), "home-goer: " + what(h, v[1]));
		});
		seq = awaitWithin(h, seq, WALK, "the home-goer at its bed", () -> {
			BlockPos home = v[1].getBrain().getMemory(MemoryModuleType.HOME).map(g -> g.pos()).orElse(null);
			h.assertTrue(home != null && v[1].position().distanceTo(Vec3.atBottomCenterOf(home)) <= 2.0, "near its bed: " + what(h, v[1]) + " home " + home);
			h.assertFalse(inTavern(h, v[1]), "not at the tavern");
		});
		seq.thenExecute(() -> finish(h));
	}

	/** A goer at its table stays through dinner until 13000, then walks home and goes to bed. */
	@GameTest(environment = "villageheart-gametest:tavern_until_13000", structure = Y, skyAccess = true, maxTicks = 2400)
	public void goersStayUntil13000ThenSleep(GameTestHelper h) {
		Villager[] v = new Villager[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			v[0] = worker(h, 0, true);
			at(h, Balance.TAVERN_MEET_END);
		});
		seq = awaitWithin(h, seq, WALK + 40, "at a table", () -> h.assertTrue(spotOf(h, v[0]) != null, "at a table: " + what(h, v[0])));
		seq = seq.thenExecute(() -> at(h, 12_000));
		seq = seq.thenIdle(60).thenExecute(() -> {
			h.assertTrue(active(v[0], WorkerBrain.TAVERN), "still at the tavern at 12000 (others sleep): " + what(h, v[0]));
			h.assertTrue(spotOf(h, v[0]) != null, "at its table: " + what(h, v[0]));
			h.assertFalse(v[0].isSleeping(), "awake");
			at(h, 12_990);
		});
		seq = seq.thenIdle(5).thenExecute(() -> h.assertTrue(active(v[0], WorkerBrain.TAVERN), "at 12995: " + what(h, v[0])));
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_LEAVE));
		seq = awaitWithin(h, seq, 40, "leaves at 13000", () -> h.assertTrue(active(v[0], Activity.REST), "REST: " + what(h, v[0])));
		seq = awaitWithin(h, seq, WALK, "asleep in its bed", () -> h.assertTrue(v[0].isSleeping(), "sleeping: " + what(h, v[0])));
		seq.thenExecute(() -> finish(h));
	}

	/**
	 * The tool goes back in the worker's own evening (DESIGN section 4): a goer puts its hoe back into its Farmhouse chest as soon as its
	 * meeting ends at 10000, and only then walks to the tavern. It never stands in the tavern with the hoe in its pocket.
	 */
	@GameTest(environment = "villageheart-gametest:tavern_tool_goer", structure = Y, skyAccess = true, maxTicks = 3000)
	public void aTavernGoerPutsItsToolBackBeforeTheTavern(GameTestHelper h) {
		Villager[] v = new Villager[1];
		String[] bad = {null};
		h.onEachTick(() -> {
			if (v[0] == null || bad[0] != null) return;
			if (inTavern(h, v[0]) && dev.villageheart.worker.pocket.Pockets.holdingTool(v[0])) bad[0] = "@" + h.getTick() + " in the tavern with the hoe: " + what(h, v[0]);
		});
		BlockPos[] farm = new BlockPos[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> farm[0] = farmhouse(h));
		seq = seq.thenWaitUntil(() -> assertStatus(h, farm[0], MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			v[0] = farmerWithHoe(h, 0, true);
			at(h, 9_900);
		});
		seq = awaitWithin(h, seq, 40, "the meeting at 9900, the hoe in the pocket", () -> {
			h.assertTrue(active(v[0], Activity.MEET), "MEET: " + what(h, v[0]));
			h.assertTrue(dev.villageheart.worker.pocket.Pockets.holdingTool(v[0]), "the hoe is still carried during the meeting");
		});
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_MEET_END));
		seq = awaitWithin(h, seq, WALK, "the hoe back in the Farmhouse chest", () -> {
			h.assertTrue(active(v[0], WorkerBrain.TAVERN), "TAVERN: " + what(h, v[0]));
			h.assertFalse(dev.villageheart.worker.pocket.Pockets.holdingTool(v[0]), "the hoe left the pocket: " + what(h, v[0]));
			h.assertValueEqual(1, hoesInChest(h, v[0]), "the hoe is in its chest");
		});
		seq = awaitWithin(h, seq, WALK, "then at a table", () -> h.assertTrue(spotOf(h, v[0]) != null, "at a table: " + what(h, v[0])));
		seq = seq.thenExecute(() -> {
			h.assertTrue(bad[0] == null, String.valueOf(bad[0]));
			h.assertTrue(Math.floorMod(h.getLevel().getDayTime(), (long) Balance.DAY_TICKS) < Balance.HOME_START, "all before 11000");
		});
		seq.thenExecute(() -> finish(h));
	}

	/** A home-goer in a tavern village leaves the bell at 10000 and puts its hoe back from then on, not from 11000. */
	@GameTest(environment = "villageheart-gametest:tavern_tool_home_goer", structure = Y, skyAccess = true, maxTicks = 3000)
	public void aHomeGoerPutsItsToolBackFrom10000(GameTestHelper h) {
		Villager[] v = new Villager[1];
		BlockPos[] farm = new BlockPos[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> farm[0] = farmhouse(h));
		seq = seq.thenWaitUntil(() -> assertStatus(h, farm[0], MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			v[0] = farmerWithHoe(h, 0, false);
			at(h, 9_900);
		});
		seq = awaitWithin(h, seq, 40, "the meeting at 9900", () -> h.assertTrue(active(v[0], Activity.MEET), "MEET: " + what(h, v[0])));
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_MEET_END));
		seq = awaitWithin(h, seq, WALK, "the hoe back in the Farmhouse chest at 10000", () -> {
			h.assertTrue(active(v[0], WorkerBrain.GO_HOME), "GO_HOME: " + what(h, v[0]));
			h.assertFalse(dev.villageheart.worker.pocket.Pockets.holdingTool(v[0]), "the hoe left the pocket: " + what(h, v[0]));
			h.assertValueEqual(1, hoesInChest(h, v[0]), "the hoe is in its chest");
		});
		seq = awaitWithin(h, seq, WALK, "then home at its bed", () -> {
			BlockPos home = v[0].getBrain().getMemory(MemoryModuleType.HOME).map(g -> g.pos()).orElse(null);
			h.assertTrue(home != null && v[0].position().distanceTo(Vec3.atBottomCenterOf(home)) <= 2.0, "near its bed: " + what(h, v[0]) + " home " + home);
			h.assertTrue(Math.floorMod(h.getLevel().getDayTime(), (long) Balance.DAY_TICKS) < Balance.HOME_START, "all before 11000");
		});
		seq.thenExecute(() -> finish(h));
	}

	/** Without a tavern the evening is as before: the meeting until 11000, home until 12000. */
	@GameTest(environment = "villageheart-gametest:tavern_none", structure = Y, skyAccess = true, maxTicks = 1200)
	public void noTavernKeepsTheOldEvening(GameTestHelper h) {
		Villager[] v = new Villager[1];
		GameTestSequence seq = evening(h, false).thenExecute(() -> {
			v[0] = worker(h, 0, true);
			at(h, 10_500);
		});
		seq = seq.thenIdle(40).thenExecute(() -> {
			h.assertTrue(active(v[0], Activity.MEET), "still the meeting at 10500: " + what(h, v[0]));
			h.assertValueEqual(TavernEvening.Plan.NO_TAVERN, Taverns.plan(h.getLevel(), v[0]), "plan");
			at(h, 10_990);
		});
		seq = seq.thenIdle(5).thenExecute(() -> h.assertTrue(active(v[0], Activity.MEET), "MEET at 10995"));
		seq = seq.thenExecute(() -> at(h, Balance.HOME_START));
		seq = awaitWithin(h, seq, 40, "home at 11000", () -> h.assertTrue(active(v[0], WorkerBrain.GO_HOME), "GO_HOME: " + what(h, v[0])));
		seq = seq.thenExecute(() -> at(h, Balance.SLEEP_START));
		seq = awaitWithin(h, seq, 40, "rest at 12000", () -> h.assertTrue(active(v[0], Activity.REST), "REST: " + what(h, v[0])));
		seq.thenExecute(() -> finish(h));
	}

	/** A guard keeps its shift: on duty in the tavern hours it never goes, while a farmer does. */
	@GameTest(environment = "villageheart-gametest:tavern_guard", structure = Y, skyAccess = true, maxTicks = 2400)
	public void guardOnDutyDoesNotGo(GameTestHelper h) {
		Villager[] v = new Villager[2];
		boolean[] watch = {false};
		String[] bad = {null};
		h.onEachTick(() -> {
			if (!watch[0] || v[1] == null || bad[0] != null) return;
			if (active(v[1], WorkerBrain.TAVERN) || inTavern(h, v[1])) bad[0] = "@" + h.getTick() + " the guard went: " + what(h, v[1]);
		});
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			GuardTestSupport.buildBarracks(h, 1);
			GuardTestSupport.placeBarracks(h);
		});
		seq = seq.thenWaitUntil(() -> GuardTestSupport.assertBarracksValid(h));
		seq = seq.thenExecute(() -> {
			v[0] = worker(h, 0, true);
			v[1] = GuardTestSupport.hireGuard(h, STARTS[1], java.util.Optional.of(dev.villageheart.core.guard.Shift.DAY));
			Taverns.setGoesForTest(v[1].getUUID(), true);
			at(h, Balance.TAVERN_MEET_END);
			watch[0] = true;
		});
		seq = awaitWithin(h, seq, WALK + 40, "the farmer at a table", () -> h.assertTrue(spotOf(h, v[0]) != null, "farmer at a table: " + what(h, v[0])));
		seq = seq.thenIdle(100).thenExecute(() -> {
			h.assertTrue(bad[0] == null, String.valueOf(bad[0]));
			h.assertTrue(v[1].getBrain().isActive(dev.villageheart.worker.guard.GuardActivities.DUTY), "the guard is on duty: " + what(h, v[1]));
			h.assertValueEqual(TavernEvening.Plan.NO_TAVERN, Taverns.plan(h.getLevel(), v[1]), "a guard's plan");
		});
		seq.thenExecute(() -> finish(h));
	}

	/** A raid sends a goer at its table to shelter (the tavern does not hold it); once the raid is over it goes back to the tavern. */
	@GameTest(environment = "villageheart-gametest:tavern_shelter", structure = Y, skyAccess = true, maxTicks = 2000)
	public void raidSendsTavernGoersToShelter(GameTestHelper h) {
		Villager[] v = new Villager[1];
		net.minecraft.world.entity.raid.Raid[] raid = new net.minecraft.world.entity.raid.Raid[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			v[0] = worker(h, 0, true);
			at(h, Balance.TAVERN_MEET_END);
		});
		seq = awaitWithin(h, seq, WALK + 40, "at a table", () -> h.assertTrue(spotOf(h, v[0]) != null, "at a table: " + what(h, v[0])));
		seq = seq.thenExecute(() -> {
			at(h, 11_500);
			h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
			raid[0] = dev.villageheart.gametest.raid.RaidStart.start(owner(), h.absolutePos(new BlockPos(3, 0, 1)), 1);
			dev.villageheart.gametest.raid.RaidStart.holdWaves(raid[0]);
		});
		seq = awaitWithin(h, seq, 100, "to shelter", () -> {
			dev.villageheart.gametest.raid.RaidStart.holdWaves(raid[0]);
			h.assertTrue(active(v[0], WorkerBrain.SHELTER), "SHELTER: " + what(h, v[0]));
		});
		seq = seq.thenExecute(() -> dev.villageheart.gametest.raid.RaidStart.stopAll(h.getLevel(), h.absolutePos(BlockPos.ZERO), 160));
		seq = awaitWithin(h, seq, 100, "back to the tavern after the raid", () -> h.assertTrue(active(v[0], WorkerBrain.TAVERN), "TAVERN: " + what(h, v[0])));
		seq.thenExecute(() -> finish(h));
	}

	// ---- the music (step 5) ---------------------------------------------------------------------

	private static net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox(GameTestHelper h) {
		return (net.minecraft.world.level.block.entity.JukeboxBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(JUKEBOX));
	}

	private static BlockPos marker(GameTestHelper h) { return h.absolutePos(BuildingTestSupport.markerPos(ORIGIN, W)); }

	private static boolean stalPlays(GameTestHelper h) {
		var p = jukebox(h).getSongPlayer();
		var stal = h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.JUKEBOX_SONG)
				.getOrThrow(net.minecraft.world.item.JukeboxSongs.STAL).value();
		return p.isPlaying() && stal.equals(p.getSong());
	}

	/** A performer night: at 11300 one of the goers walks to the note block and plays; the other faces it. */
	@GameTest(environment = "villageheart-gametest:tavern_performer", structure = Y, skyAccess = true, maxTicks = 2400)
	public void performerPlaysAtTheNoteBlock(GameTestHelper h) {
		Villager[] v = new Villager[2];
		Villager[] performer = new Villager[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			dev.villageheart.tavern.TavernMusicSystem.setPerformerNightForTest(true);
			v[0] = worker(h, 0, true);
			v[1] = worker(h, 1, true);
			at(h, Balance.TAVERN_MEET_END);
		});
		seq = awaitWithin(h, seq, WALK + 40, "both at a table", () -> {
			for (Villager x : v) h.assertTrue(spotOf(h, x) != null, "at a table: " + what(h, x));
		});
		seq = seq.thenExecute(() -> {
			h.assertValueEqual(0, dev.villageheart.tavern.TavernMusicSystem.notesPlayed(marker(h)), "nobody plays before 11300");
			at(h, Balance.TAVERN_PERFORM_START);
		});
		seq = awaitWithin(h, seq, 40, "a performer picked", () -> {
			java.util.UUID p = dev.villageheart.tavern.TavernMusicSystem.performerOf(marker(h));
			h.assertTrue(p != null, "a performer");
			performer[0] = p.equals(v[0].getUUID()) ? v[0] : v[1];
			h.assertTrue(p.equals(performer[0].getUUID()), "the performer is a goer");
		});
		seq = awaitWithin(h, seq, 400, "the performer plays at the note block", () -> {
			h.assertTrue(performer[0].distanceToSqr(Vec3.atCenterOf(h.absolutePos(NOTE_BLOCK))) <= 2.6 * 2.6, "beside the note block: " + what(h, performer[0]));
			h.assertTrue(dev.villageheart.tavern.TavernMusicSystem.notesPlayed(marker(h)) >= 4, "notes played: "
					+ dev.villageheart.tavern.TavernMusicSystem.notesPlayed(marker(h)));
		});
		seq = seq.thenIdle(60).thenExecute(() -> {
			Villager listener = performer[0] == v[0] ? v[1] : v[0];
			h.assertTrue(spotOf(h, listener) != null, "the listener stays at its table: " + what(h, listener));
			var look = listener.getBrain().getMemory(MemoryModuleType.LOOK_TARGET);
			h.assertTrue(look.isPresent() && look.get() instanceof net.minecraft.world.entity.ai.behavior.EntityTracker et && et.getEntity() == performer[0],
					"the listener faces the performer: " + look);
			h.assertFalse(dev.villageheart.tavern.TavernMusicSystem.jukeboxOn(marker(h)), "the jukebox is quiet");
		});
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_LEAVE));
		seq = seq.thenIdle(40).thenExecute(() -> {
			h.assertTrue(!active(performer[0], WorkerBrain.TAVERN), "the performer left at 13000: " + what(h, performer[0]));
			h.assertFalse(stalPlays(h), "no Stal after 13000");
		});
		seq.thenExecute(() -> finish(h));
	}

	/** A night without a performer: the empty jukebox plays Stal from 10000 and stops at 13000. */
	@GameTest(environment = "villageheart-gametest:tavern_jukebox", structure = Y, skyAccess = true, maxTicks = 1200)
	public void jukeboxPlaysStalWhenNobodyPerforms(GameTestHelper h) {
		Villager[] v = new Villager[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			dev.villageheart.tavern.TavernMusicSystem.setPerformerNightForTest(false);
			v[0] = worker(h, 0, true);
			at(h, 9_500);
		});
		seq = seq.thenIdle(20).thenExecute(() -> {
			h.assertFalse(stalPlays(h), "quiet during the meeting");
			at(h, Balance.TAVERN_MEET_END);
		});
		seq = awaitWithin(h, seq, 20, "Stal from 10000", () -> {
			h.assertTrue(stalPlays(h), "Stal plays");
			h.assertTrue(dev.villageheart.tavern.TavernMusicSystem.jukeboxOn(marker(h)), "the tavern started it");
			h.assertTrue(jukebox(h).getTheItem().isEmpty(), "no disc needed");
		});
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_PERFORM_START + 200));
		seq = seq.thenIdle(20).thenExecute(() -> h.assertTrue(stalPlays(h), "still playing at 11500: nobody performs tonight"));
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_LEAVE));
		seq = awaitWithin(h, seq, 20, "stops at 13000", () -> {
			h.assertFalse(stalPlays(h), "quiet after 13000");
			h.assertFalse(dev.villageheart.tavern.TavernMusicSystem.jukeboxOn(marker(h)), "off");
		});
		// a player's disc: vanilla plays it and the tavern leaves that jukebox alone
		seq = seq.thenExecute(() -> {
			at(h, 10_500);
			jukebox(h).setTheItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MUSIC_DISC_CAT));
		});
		seq = seq.thenIdle(20).thenExecute(() -> {
			h.assertFalse(stalPlays(h), "the player's disc, not Stal");
			h.assertTrue(jukebox(h).getSongPlayer().isPlaying(), "the disc plays");
			h.assertFalse(dev.villageheart.tavern.TavernMusicSystem.jukeboxOn(marker(h)), "the tavern does not drive it");
			at(h, Balance.TAVERN_LEAVE);
		});
		seq = seq.thenIdle(20).thenExecute(() -> {
			h.assertTrue(jukebox(h).getSongPlayer().isPlaying(), "the player's disc is not stopped at 13000");
			jukebox(h).setTheItem(net.minecraft.world.item.ItemStack.EMPTY);
		});
		seq.thenExecute(() -> finish(h));
	}

	/** A performer night: Stal plays until the performer starts at the note block, then the jukebox is quiet. */
	@GameTest(environment = "villageheart-gametest:tavern_jukebox_quiet", structure = Y, skyAccess = true, maxTicks = 2400)
	public void jukeboxStopsWhileSomeonePerforms(GameTestHelper h) {
		Villager[] v = new Villager[1];
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			dev.villageheart.tavern.TavernMusicSystem.setPerformerNightForTest(true);
			v[0] = worker(h, 0, true);
			at(h, Balance.TAVERN_MEET_END);
		});
		seq = awaitWithin(h, seq, WALK + 40, "at a table, Stal playing", () -> {
			h.assertTrue(spotOf(h, v[0]) != null, "at a table: " + what(h, v[0]));
			h.assertTrue(stalPlays(h), "Stal before the performer");
		});
		seq = seq.thenExecute(() -> at(h, Balance.TAVERN_PERFORM_START));
		seq = awaitWithin(h, seq, 400, "the performer plays and the jukebox is quiet", () -> {
			h.assertTrue(dev.villageheart.tavern.TavernMusicSystem.notesPlayed(marker(h)) > 0, "notes: " + what(h, v[0]));
			h.assertFalse(stalPlays(h), "Stal stopped");
		});
		seq.thenExecute(() -> finish(h));
	}

	// ---- the cheerful morning (step 6) ----------------------------------------------------------

	/**
	 * Dinner at the tavern: the goer shows eating a bread it ate, then puts it away, and the next morning it is Cheerful (x1.25) until noon.
	 * A home-goer that ate the same dinner at home is not.
	 */
	@GameTest(environment = "villageheart-gametest:tavern_cheerful", structure = Y, skyAccess = true, maxTicks = 2400)
	public void aTavernNightGivesACheerfulMorning(GameTestHelper h) {
		Villager[] v = new Villager[2];
		long[] day = new long[1];
		BlockPos store = WorkerTestSupport.ORIGIN_A;
		GameTestSequence seq = evening(h, true).thenExecute(() -> {
			BuildingTestSupport.room(h, store, 5, 4);
			for (int i : new int[] {0, 4}) {
				BlockPos c = BuildingTestSupport.inside(store, i, 0, 3);
				h.setBlock(c, net.minecraft.world.level.block.Blocks.CHEST);
				((net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(c, net.minecraft.world.level.block.entity.ChestBlockEntity.class))
						.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 16));
			}
			h.setBlock(BuildingTestSupport.inside(store, 2, 0, 3), net.minecraft.world.level.block.Blocks.TORCH);
			placeMarker(h, dev.villageheart.core.building.BuildingType.STORAGE, BuildingTestSupport.markerPos(store, 5), net.minecraft.core.Direction.NORTH);
		});
		seq = seq.thenWaitUntil(() -> assertStatus(h, BuildingTestSupport.markerPos(store, 5), MarkerStatus.VALID));
		seq = seq.thenExecute(() -> {
			v[0] = worker(h, 0, true);
			v[1] = worker(h, 1, false);
			at(h, Balance.TAVERN_MEET_END);
			day[0] = TavernEvening.day(h.getLevel().getDayTime());
		});
		seq = awaitWithin(h, seq, WALK + 40, "the goer at a table", () -> h.assertTrue(spotOf(h, v[0]) != null, "at a table: " + what(h, v[0])));
		seq = seq.thenExecute(() -> {
			at(h, Balance.DINNER_TICK);
			h.assertTrue(v[0].getMainHandItem().isEmpty(), "empty-handed before dinner: " + v[0].getMainHandItem());
			var village = VillageClaims.current(h.getLevel().getServer()).orElseThrow();
			dev.villageheart.food.Dinner.serve(h.getLevel(), village, day[0]);
			h.assertTrue(TavernShow.eating(v[0]), "the goer shows eating");
			h.assertTrue(v[0].getMainHandItem().is(net.minecraft.world.item.Items.BREAD), "a bread in its hand: " + v[0].getMainHandItem());
			h.assertValueEqual(day[0], TavernAttachments.ateAtTavernDay(v[0]), "ate at the tavern today");
			h.assertValueEqual(dev.villageheart.core.job.WorkSpeed.NEVER_AT_TAVERN, TavernAttachments.ateAtTavernDay(v[1]), "the home-goer ate at home");
			h.assertFalse(v[1].getMainHandItem().is(net.minecraft.world.item.Items.BREAD), "no show for the home-goer");
		});
		seq = seq.thenIdle(Balance.TAVERN_EAT_TICKS + 10).thenExecute(() -> {
			h.assertFalse(TavernShow.eating(v[0]), "the show is over");
			h.assertTrue(v[0].getMainHandItem().isEmpty(), "the bread is put away: " + v[0].getMainHandItem());
			h.assertFalse(Taverns.cheerful(v[0]), "not cheerful the same evening");
			// the next morning
			h.getLevel().setDayTime((day[0] + 1) * Balance.DAY_TICKS + 2_000);
		});
		seq = awaitWithin(h, seq, 40, "cheerful in the morning", () -> {
			var d = dev.villageheart.worker.WorkerAttachments.get(v[0]).orElseThrow();
			h.assertTrue(d.needs().cheerful(), "cheerful: " + what(h, v[0]));
			h.assertTrue(Math.abs(d.needs().speed() - Balance.CHEERFUL_SPEED) < 1e-9, "x1.25: " + d.needs().speed());
			h.assertTrue(active(v[0], Activity.WORK), "at work: " + what(h, v[0]));
			h.assertValueEqual(dev.villageheart.core.heart.ActivityKind.CHEERFUL,
					dev.villageheart.core.heart.ActivityKind.WORKING.withMood(d.needs().cheerful()), "the Villagers tab row");
		});
		seq = seq.thenIdle(25).thenExecute(() -> {
			var other = dev.villageheart.worker.WorkerAttachments.get(v[1]).orElseThrow();
			h.assertFalse(other.needs().cheerful(), "the home-goer is not cheerful");
			h.getLevel().setDayTime((day[0] + 1) * Balance.DAY_TICKS + Balance.CHEERFUL_END);
		});
		seq = awaitWithin(h, seq, 40, "over at noon", () -> {
			var d = dev.villageheart.worker.WorkerAttachments.get(v[0]).orElseThrow();
			h.assertFalse(d.needs().cheerful(), "no longer cheerful: " + what(h, v[0]));
			h.assertTrue(Math.abs(d.needs().speed() - 1.0) < 1e-9, "x1: " + d.needs().speed());
		});
		seq.thenExecute(() -> finish(h));
	}
}
