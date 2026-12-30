package dev.villageheart.gametest;

import static dev.villageheart.gametest.VillageWalkGameTests.WALK_YARD;
import static dev.villageheart.gametest.VillageWalkGameTests.finish;
import static dev.villageheart.gametest.VillageWalkGameTests.floor;
import static dev.villageheart.gametest.VillageWalkGameTests.ring;
import static dev.villageheart.gametest.VillageWalkGameTests.startScene;
import static dev.villageheart.gametest.VillageWalkGameTests.walker;

import dev.villageheart.block.ModBlocks;
import dev.villageheart.core.Balance;
import dev.villageheart.core.ClaimRules;
import dev.villageheart.core.siege.SiegeRecord;
import dev.villageheart.core.siege.ThreatRoll;
import dev.villageheart.core.talk.Situation;
import dev.villageheart.core.talk.TalkLevel;
import dev.villageheart.core.talk.Voice;
import dev.villageheart.core.talk.VoiceLine;
import dev.villageheart.core.talk.VoiceLines;
import dev.villageheart.gametest.VillageWalkGameTests.Leg;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.siege.SiegeGamerules;
import dev.villageheart.talk.TalkPayload;
import dev.villageheart.talk.Talks;
import dev.villageheart.talk.VoiceBook;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Layer 2: villagers talk (#162, plan docs/plans/villager-talk.md steps 2 and 3): who speaks, when, and what the players near it are sent.
 * Each scene stands on open grass in a claim of its own at noon, with a table of made-up lines (the recordings are {@code VoiceLinesTest}'s).
 */
public class TalkGameTests {
	/** A line sent to a player: when (game time), by which villager (entity id), which line. */
	private record Said(long at, ServerPlayer to, int villager, String line) {}

	/** Ticks a made-up line lasts. */
	private static final int LINE = 40;

	/** The recorder of the talk test that ran last, or null. */
	private static HeartNetwork.Sender recorder;

	/** Takes this class's recorder out, also after a failed test ({@code VillageTestSupport.reset}); another test's stays. */
	static void stopRecording() {
		if (recorder == null) return;
		HeartNetwork.Sender installed = HeartNetwork.setSenderForTest(null);
		if (installed != recorder) HeartNetwork.setSenderForTest(installed);
		recorder = null;
	}

	/** Three lines for every situation and voice, and one conversation of three parts for every pair of voices: {@code chat<n>_<part>}. */
	private static VoiceLines table() {
		StringBuilder b = new StringBuilder("[");
		for (Situation s : Situation.values()) for (Voice v : Voice.values()) for (int i = 0; i < 3; i++) {
			b.append(line(s.id() + "_" + v.name().toLowerCase(java.util.Locale.ROOT) + i, v, "\"" + s.id() + "\"", 0, 0)).append(',');
		}
		int n = 0;
		for (Voice a : Voice.values()) for (Voice o : Voice.values()) {
			n++;
			for (int part = 1; part <= 3; part++) b.append(line("chat" + n + "_" + part, part == 2 ? o : a, "\"chat\"", n, part)).append(',');
		}
		return VoiceLines.parse(b.substring(0, b.length() - 1) + "]");
	}

	private static String line(String id, Voice v, String situation, int chat, int part) {
		return "{\"id\":\"" + id + "\",\"gender\":\"" + v.name().toLowerCase(java.util.Locale.ROOT) + "\",\"situation\":" + situation + ",\"chat\":" + chat
				+ ",\"part\":" + part + ",\"text\":\"" + id + "\",\"seconds\":2.0,\"loud\":\"" + "5".repeat(LINE) + "\"}";
	}

	/** A claim round {@code heart} on open grass x 1 to 60, z 1 to 40, at noon in dry weather; every line sent is written to {@code said}. */
	private static GameTestSequence scene(GameTestHelper h, BlockPos heart, List<Said> said) {
		VillageTestSupport.reset(h);
		return startScene(h, () -> {
			floor(h, 1, 1, 60, 40);
			ring(h, 0, 0, 61, 41, 1);
			var level = h.getLevel();
			level.setBlock(h.absolutePos(heart), ModBlocks.VILLAGE_HEART.defaultBlockState(), 3);
			level.setBlock(h.absolutePos(heart.offset(2, 0, 0)), Blocks.BELL.defaultBlockState(), 3);
			ServerPlayer owner = VillageTestSupport.player(h, "talk-owner", GameType.CREATIVE); // has told no setting: hears nothing
			stand(h, owner, new BlockPos(2, 0, 38));
			h.assertValueEqual(ClaimRules.Result.CLAIMED, VillageClaims.claim(level, h.absolutePos(heart), owner), "the claim");
			level.setDayTime(level.getDayTime() / Balance.DAY_TICKS * Balance.DAY_TICKS + 5000);
			VoiceBook.setForTest(table());
			recorder = (p, payload) -> {
				if (payload instanceof TalkPayload t) said.add(new Said(level.getGameTime(), p, t.villager(), t.line()));
			};
			HeartNetwork.setSenderForTest(recorder);
		});
	}

	private static ServerPlayer listener(GameTestHelper h, BlockPos at, TalkLevel level) {
		ServerPlayer p = VillageTestSupport.player(h, "talk-listener", GameType.SURVIVAL);
		stand(h, p, at);
		Talks.setLevel(p, level);
		return p;
	}

	private static void stand(GameTestHelper h, ServerPlayer p, BlockPos at) {
		Vec3 v = Vec3.atBottomCenterOf(h.absolutePos(at));
		p.snapTo(v.x, v.y, v.z);
	}

	private static float headOffPlayer(Villager v, ServerPlayer p) {
		return Math.abs(net.minecraft.util.Mth.wrapDegrees(LivelyGameTests.yawTo(v.position(), p.position()) - v.getYHeadRot()));
	}

	// ---- to the player ----------------------------------------------------------------------------------------------------------------

	/**
	 * A player walks past a villager standing in the village, 3 blocks off. Within {@link Balance#TALK_RANGE} the villager says one line that
	 * fits an ordinary passing, in its own voice, with its head turned to the player, and nothing more while the player stands beside it
	 * for another 200 ticks (the player's gap and the villager's own).
	 */
	@GameTest(environment = "villageheart-gametest:talk_pass", structure = WALK_YARD, skyAccess = true, maxTicks = 600)
	public void villagerSpeaksToAPassingPlayer(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		Villager[] v = new Villager[1];
		ServerPlayer[] p = new ServerPlayer[1];
		double[] x = {10};
		double[] spokeAt = {-1}, bestHead = {999};
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 30), said).thenExecute(() -> v[0] = walker(h, new BlockPos(30, 0, 20))).thenIdle(10);
		seq = seq.thenExecute(() -> p[0] = listener(h, new BlockPos(10, 0, 17), TalkLevel.NORMAL));
		seq = seq.thenWaitUntil(() -> {
			if (x[0] < 32) x[0] += 0.2; // a walking player's pace
			Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 0, 17)));
			p[0].snapTo(at.x + x[0], at.y, at.z);
			if (!said.isEmpty()) {
				if (spokeAt[0] < 0) spokeAt[0] = v[0].distanceTo(p[0]);
				bestHead[0] = Math.min(bestHead[0], headOffPlayer(v[0], p[0]));
			}
			h.assertTrue(x[0] >= 32, "the player walks past");
		});
		seq.thenIdle(200).thenExecute(() -> {
			h.assertValueEqual(1, said.size(), "lines said to the player who walked past: " + said);
			Said s = said.get(0);
			h.assertTrue(s.to() == p[0] && s.villager() == v[0].getId(), "said by the villager to the player: " + s);
			VoiceLine l = VoiceBook.lines().byId(s.line()).orElseThrow();
			h.assertValueEqual(Situation.PASS, l.situation(), "an ordinary passing");
			h.assertValueEqual(Voice.of(v[0].getUUID()), l.voice(), "in the villager's own voice");
			h.assertTrue(spokeAt[0] <= Balance.TALK_RANGE + 0.5, "said near the player: " + spokeAt[0]);
			h.assertTrue(bestHead[0] <= 15, "its head turned to the player: " + bestHead[0] + " degrees off at best");
			finish(h);
		});
	}

	/**
	 * A villager has just said its passing line. A siege starts: the next line comes within the raid gap, not after the ordinary one, and is a
	 * raid line; so is the one after it, from the same villager.
	 */
	@GameTest(environment = "villageheart-gametest:talk_raid", structure = WALK_YARD, skyAccess = true, maxTicks = 1200)
	public void aRaidLineBeatsAPassingLine(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		MinecraftServer server = h.getLevel().getServer();
		Villager[] v = new Villager[1];
		ServerPlayer[] p = new ServerPlayer[1];
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 30), said).thenExecute(() -> {
			v[0] = walker(h, new BlockPos(30, 0, 20));
			p[0] = listener(h, new BlockPos(30, 0, 17), TalkLevel.NORMAL);
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(!said.isEmpty(), "the passing line")).thenExecute(() -> {
			h.assertTrue(said.get(0).line().startsWith("pass_"), "a passing line first: " + said);
			// in a siege a villager runs for the nearest shelter, and a room another test left standing in the claim is one: it stays beside the player
			v[0].setNoAi(true);
			server.setDifficulty(Difficulty.NORMAL, true);
			h.getLevel().getGameRules().set(SiegeGamerules.SIEGES, true, server);
			int day = ThreatRoll.day(h.getLevel().getGameTime());
			// a recorded siege with one zombie to kill: it stays on without one here (TavernGameTests)
			VillageClaims.data(server).update(s -> s.withThreats(s.threats().withSiege(Optional.of(new SiegeRecord(day, List.of(), 1, 0, 0)))));
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(said.size() >= 3, "two lines in the siege, so far " + said + "; siege on: "
				+ VillageClaims.current(server).map(x -> x.threats().siege().isPresent()).orElse(false) + ", the villager alive: " + v[0].isAlive() + ", asleep: "
				+ v[0].isSleeping() + ", " + v[0].distanceTo(p[0]) + " blocks off, in sight: " + v[0].hasLineOfSight(p[0])));
		seq.thenExecute(() -> {
			long most = Math.round(Balance.TALK_RAID_GAP * (1 + Balance.TALK_PLAYER_GAP_SPREAD)) + 2 * Balance.TALK_SCAN_TICKS;
			for (int i = 1; i < 3; i++) {
				h.assertTrue(said.get(i).line().startsWith("raid_"), "a raid line: " + said);
				long gap = said.get(i).at() - said.get(i - 1).at();
				h.assertTrue(gap <= most, "within the raid gap of " + most + ": " + gap + " ticks after the last, " + said);
			}
			h.assertFalse(said.get(1).line().equals(said.get(2).line()), "not the same line twice: " + said);
			VillageClaims.data(server).update(s -> s.withThreats(s.threats().withSiege(Optional.empty())));
			finish(h);
		});
	}

	/** A baby and a sleeping villager beside the player say nothing for 100 ticks; a grown villager that is awake then speaks at once. */
	@GameTest(environment = "villageheart-gametest:talk_quiet", structure = WALK_YARD, skyAccess = true, maxTicks = 400)
	public void babiesAndSleepersStayQuiet(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		Villager[] v = new Villager[3];
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 30), said).thenExecute(() -> {
			v[0] = walker(h, new BlockPos(28, 0, 17));
			v[0].setBaby(true);
			v[1] = walker(h, new BlockPos(32, 0, 17));
			v[1].setNoAi(true);
			WorkerTestSupport.bed(h, new BlockPos(32, 0, 17)); // its head at z 18: a sleeper without a bed wakes up
			v[1].startSleeping(h.absolutePos(new BlockPos(32, 0, 18)));
			listener(h, new BlockPos(30, 0, 17), TalkLevel.LOTS);
		});
		seq = seq.thenIdle(100).thenExecute(() -> {
			h.assertTrue(v[0].isBaby() && v[1].isSleeping(), "still a baby and a sleeper");
			h.assertTrue(said.isEmpty(), "quiet: " + said);
			v[2] = walker(h, new BlockPos(30, 0, 20));
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(!said.isEmpty(), "the grown villager speaks"));
		seq.thenExecute(() -> {
			h.assertValueEqual(v[2].getId(), said.get(0).villager(), "who spoke");
			finish(h);
		});
	}

	/** To a player whose setting is Off, or whose client has told none, nobody speaks and nothing is sent. Turned on, a villager speaks. */
	@GameTest(environment = "villageheart-gametest:talk_off", structure = WALK_YARD, skyAccess = true, maxTicks = 400)
	public void offMeansNoLines(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		ServerPlayer[] p = new ServerPlayer[1];
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 30), said).thenExecute(() -> {
			walker(h, new BlockPos(30, 0, 20));
			p[0] = listener(h, new BlockPos(30, 0, 17), TalkLevel.OFF);
			stand(h, VillageTestSupport.player(h, "talk-untold", GameType.SURVIVAL), new BlockPos(28, 0, 17));
		});
		seq = seq.thenIdle(100).thenExecute(() -> {
			h.assertTrue(said.isEmpty(), "nothing is sent: " + said);
			Talks.setLevel(p[0], TalkLevel.NORMAL);
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(!said.isEmpty(), "turned on, the villager speaks"));
		seq.thenExecute(() -> {
			h.assertTrue(said.stream().allMatch(s -> s.to() == p[0]), "only the player who turned it on hears it: " + said);
			finish(h);
		});
	}

	/**
	 * The same villager walks the same 40 blocks twice, past a player standing 3 blocks off its way: first to a player who has it Off, then to
	 * one it speaks to. It says its line on the way, no step of it slower than 0.1 blocks while it speaks (it walks 0.14 a tick), and from its
	 * first step it takes as long as before (at most 5 ticks apart). Timed from the first step: how long the route planner thinks before it
	 * differs from walk to walk (0 to 17 ticks), talking or not.
	 */
	@GameTest(environment = "villageheart-gametest:talk_walk", structure = WALK_YARD, skyAccess = true, maxTicks = 1500)
	public void talkingNeverStopsAWalk(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		Villager[] v = new Villager[1];
		ServerPlayer[] p = new ServerPlayer[1];
		UUID id = new UUID(0x7A1CL, 0x7A1CL);
		long[] first = {-1, -1}, took = {-1, -1};
		int[] walk = {-1}, spoken = {0};
		double[] slowest = {99};
		Vec3[] last = {null};
		h.onEachTick(() -> {
			if (walk[0] < 0) return;
			Vec3 at = v[0].position();
			double step = last[0] == null ? 0 : at.distanceTo(last[0]);
			last[0] = at;
			if (step > 0.01 && first[walk[0]] < 0) first[walk[0]] = h.getLevel().getGameTime();
			if (Talks.talking(v[0])) {
				spoken[0]++;
				slowest[0] = Math.min(slowest[0], step);
			}
		});
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 30), said)
				.thenExecute(() -> p[0] = listener(h, new BlockPos(30, 0, 17), TalkLevel.OFF));
		for (int k = 0; k < 2; k++) {
			int i = k;
			seq = seq.thenExecute(() -> {
				if (v[0] != null) v[0].discard();
			}).thenIdle(5).thenExecute(() -> {
				v[0] = walker(h, new BlockPos(10, 0, 20), id);
				WalkTo.setLivelyForTest(v[0], 1.0, 0.0);
				Talks.setLevel(p[0], i == 0 ? TalkLevel.OFF : TalkLevel.NORMAL);
			}).thenIdle(5).thenExecute(() -> {
				last[0] = null;
				walk[0] = i;
			});
			long[] t = {-1};
			seq = Walk3dGameTests.walk(h, seq, v, null, new WalkTo(), new BlockPos(50, 0, 20), new Leg(), t, i == 0 ? "in silence" : "talking");
			seq = seq.thenExecute(() -> {
				took[i] = h.getLevel().getGameTime() - first[i];
				walk[0] = -1;
			});
		}
		seq.thenExecute(() -> {
			h.assertValueEqual(1, said.size(), "one line, on the second walk: " + said);
			h.assertTrue(spoken[0] >= LINE - 2 && slowest[0] >= 0.1, "it walked on while it spoke: " + spoken[0] + " ticks, the slowest step " + slowest[0]);
			h.assertTrue(first[0] > 0 && first[1] > 0 && Math.abs(took[1] - took[0]) <= 5, "as long as in silence: " + took[0] + " against " + took[1] + " ticks");
			finish(h);
		});
	}

	// ---- to each other ----------------------------------------------------------------------------------------------------------------

	/** When each of the two stood greeting, and the ends of the longest stand. */
	private static final class Greet {
		final long[] from = {-1, -1}, to = {-1, -1};
		boolean faced;

		void observe(GameTestHelper h, LivelyGameTests.Two two) {
			long now = h.getLevel().getGameTime();
			for (int i = 0; i < 2; i++) if (WalkTo.greeting(two.v[i])) {
				if (from[i] < 0) from[i] = now;
				to[i] = now;
			}
			if (from[0] >= 0 && now - from[0] >= 20 && WalkTo.greeting(two.v[0]) && LivelyGameTests.faceEachOther(two.v[0], two.v[1])) faced = true;
		}

		long ticks(int i) { return to[i] - from[i] + 1; }
	}

	/** Two walkers pass each other, (10, 19) to (50, 19) and (50, 21) to (10, 21), and greet for certain (as in LivelyGameTests). */
	private static GameTestSequence pass(GameTestHelper h, GameTestSequence seq, LivelyGameTests.Two two, Greet greet) {
		seq = seq.thenExecute(() -> {
			two.v[0] = walker(h, new BlockPos(10, 0, 19));
			two.v[1] = walker(h, new BlockPos(50, 0, 21));
			for (Villager x : two.v) WalkTo.setLivelyForTest(x, 1.0, 1.0);
		});
		return two.walk(h, seq, new BlockPos(50, 0, 19), new BlockPos(10, 0, 21), () -> greet.observe(h, two));
	}

	/**
	 * Two villagers passing each other stop to greet, with a player 12 blocks off (out of {@link Balance#TALK_RANGE}, so nobody speaks to it).
	 * They have a conversation: its three parts in order, from the two in turn, each {@link Balance#TALK_CHAT_PAUSE} ticks after the last one
	 * ended. They stand face to face until it is over, then both walk on and arrive (no stall, no stuck chat).
	 */
	@GameTest(environment = "villageheart-gametest:talk_greet", structure = WALK_YARD, skyAccess = true, maxTicks = 1500)
	public void aGreetingPairHasAConversationAndWalksOn(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		LivelyGameTests.Two two = new LivelyGameTests.Two();
		Greet greet = new Greet();
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 34), said).thenExecute(() -> listener(h, new BlockPos(30, 0, 7), TalkLevel.NORMAL));
		pass(h, seq, two, greet).thenExecute(() -> {
			h.assertValueEqual(3, said.size(), "the parts of one conversation: " + said);
			for (int i = 0; i < 3; i++) {
				h.assertTrue(said.get(i).line().equals(said.get(0).line().replace("_1", "_" + (i + 1))), "its parts in order: " + said);
				if (i > 0) h.assertValueEqual((long) LINE + Balance.TALK_CHAT_PAUSE, said.get(i).at() - said.get(i - 1).at(), "ticks between two parts: " + said);
				Villager who = said.get(i).villager() == two.v[0].getId() ? two.v[0] : two.v[1];
				h.assertValueEqual(who.getId(), said.get(i).villager(), "said by one of the two: " + said);
				h.assertValueEqual(Voice.of(who.getUUID()), VoiceBook.lines().byId(said.get(i).line()).orElseThrow().voice(), "in its own voice");
			}
			h.assertTrue(said.get(0).villager() == said.get(2).villager() && said.get(0).villager() != said.get(1).villager(), "in turn: " + said);
			int whole = 3 * LINE + 2 * Balance.TALK_CHAT_PAUSE;
			for (int i = 0; i < 2; i++) h.assertTrue(Math.abs(greet.ticks(i) - whole) <= 3, "walker " + i + " stood " + greet.ticks(i) + " ticks for " + whole);
			h.assertTrue(greet.faced, "they faced each other");
			finish(h);
		});
	}

	/** The same pair with the only player 27 blocks off, out of hearing: the ordinary short greeting, and nothing is said. */
	@GameTest(environment = "villageheart-gametest:talk_alone", structure = WALK_YARD, skyAccess = true, maxTicks = 1500)
	public void noPlayerNearNoConversation(GameTestHelper h) {
		List<Said> said = new ArrayList<>();
		LivelyGameTests.Two two = new LivelyGameTests.Two();
		Greet greet = new Greet();
		ServerPlayer[] p = new ServerPlayer[1];
		GameTestSequence seq = scene(h, new BlockPos(30, 0, 34), said).thenExecute(() -> {
			p[0] = listener(h, new BlockPos(30, 0, 7), TalkLevel.NORMAL);
			Vec3 at = p[0].position();
			p[0].snapTo(at.x, at.y + 24, at.z); // above the yard: 27 blocks from where they meet
			p[0].setNoGravity(true);
		});
		pass(h, seq, two, greet).thenExecute(() -> {
			h.assertTrue(p[0].distanceTo(two.v[0]) > Balance.TALK_HEAR_RANGE, "the player is out of hearing");
			h.assertTrue(said.isEmpty(), "nothing is said: " + said);
			for (int i = 0; i < 2; i++) h.assertTrue(greet.from[i] >= 0 && greet.ticks(i) <= Balance.GREET_TICKS_MAX + 2,
					"walker " + i + " greeted as always: " + greet.ticks(i) + " ticks");
			finish(h);
		});
	}
}
