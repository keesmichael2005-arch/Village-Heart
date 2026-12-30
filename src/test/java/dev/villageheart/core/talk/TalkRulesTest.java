package dev.villageheart.core.talk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.WorkerStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The rules of villagers talking (#162): the voice, what fits the moment, the pick, the gaps, the setting and the conversations. */
class TalkRulesTest {
	private static final UUID PLAYER = new UUID(1, 1), OTHER = new UUID(1, 2), VILLAGER = new UUID(2, 1);

	/** A table small enough to reason about: 5 male and 3 female passing lines, one raid line each, and three conversations. */
	private static VoiceLines table() {
		StringBuilder b = new StringBuilder("[");
		for (int i = 1; i <= 5; i++) b.append(line("pass_m" + i, "male", "\"pass\"", 0, 0, 20)).append(',');
		for (int i = 1; i <= 3; i++) b.append(line("pass_f" + i, "female", "\"pass\"", 0, 0, 20)).append(',');
		b.append(line("raid_m1", "male", "\"raid\"", 0, 0, 20)).append(',').append(line("raid_f1", "female", "\"raid\"", 0, 0, 20)).append(',');
		// 1: male, female, male. 2: male, male. 3: female, female.
		b.append(line("chat1_2_f", "female", "\"chat\"", 1, 2, 30)).append(',').append(line("chat1_1_m", "male", "\"chat\"", 1, 1, 40)).append(',')
				.append(line("chat1_3_m", "male", "\"chat\"", 1, 3, 25)).append(',');
		b.append(line("chat2_1_m", "male", "\"chat\"", 2, 1, 40)).append(',').append(line("chat2_2_n", "male", "\"chat\"", 2, 2, 50)).append(',');
		b.append(line("chat3_1_f", "female", "\"chat\"", 3, 1, 150)).append(',').append(line("chat3_2_g", "female", "\"chat\"", 3, 2, 150));
		return VoiceLines.parse(b.append(']').toString());
	}

	private static String line(String id, String gender, String situation, int chat, int part, int ticks) {
		return "{\"id\":\"" + id + "\",\"gender\":\"" + gender + "\",\"situation\":" + situation + (chat > 0 ? ",\"chat\":" + chat + ",\"part\":" + part : "")
				+ ",\"text\":\"Hello " + id + "\",\"seconds\":" + ticks / 20.0 + ",\"loud\":\"" + "5".repeat(ticks) + "\"}";
	}

	// ---- the voice

	@Test
	void aVillagersVoiceIsFixedByItsIdAndBothVoicesAreCommon() {
		int male = 0;
		for (int i = 0; i < 1000; i++) {
			UUID id = new UUID(i * 0x9E3779B97F4A7C15L, ~i);
			assertEquals(Voice.of(id), Voice.of(id));
			if (Voice.of(id) == Voice.MALE) male++;
		}
		assertTrue(male > 430 && male < 570, "about half are male: " + male);
	}

	// ---- the table

	@Test
	void theTableIsReadByVoiceAndSituation() {
		VoiceLines t = table();
		assertEquals(5, t.pool(Situation.PASS, Voice.MALE).size());
		assertEquals(3, t.pool(Situation.PASS, Voice.FEMALE).size());
		assertEquals(List.of(), t.pool(Situation.RAIN, Voice.MALE));
		assertEquals("Hello raid_f1", t.byId("raid_f1").orElseThrow().text());
		assertTrue(t.byId("nobody").isEmpty());
		assertEquals(3, t.conversations().size());
		assertEquals(List.of("chat1_1_m", "chat1_2_f", "chat1_3_m"), t.conversations().get(0).parts().stream().map(VoiceLine::id).toList(), "in the order of their parts");
	}

	@Test
	void theLoudnessFollowsTheDigitsAndIsSilentOutsideTheLine() {
		VoiceLine l = new VoiceLine("x", Voice.MALE, Situation.PASS, 0, 0, "Hi", 0.2, "0990");
		assertEquals(0, l.loudness(0), 1e-6);
		assertEquals(1, l.loudness(1), 1e-6);
		assertEquals(0.5, l.loudness(0.5F), 1e-6, "smooth between two ticks");
		assertEquals(0, l.loudness(-3), 1e-6);
		assertEquals(0, l.loudness(4), 1e-6);
		assertEquals(0, l.loudness(900), 1e-6);
		assertEquals(4, l.ticks());
	}

	// ---- what fits the moment

	@Test
	void theHighestSituationWins() {
		assertEquals(Situation.PASS, Situation.of(false, false, false, false, false, false, false));
		assertEquals(Situation.NIGHT, Situation.of(false, false, false, false, false, false, true));
		assertEquals(Situation.RAIN, Situation.of(false, false, false, false, false, true, true));
		assertEquals(Situation.HUNGRY, Situation.of(false, false, false, false, true, true, true));
		assertEquals(Situation.PROBLEM, Situation.of(false, false, false, true, true, true, true));
		assertEquals(Situation.SHOVED, Situation.of(false, false, true, true, true, true, true));
		assertEquals(Situation.WON, Situation.of(false, true, true, true, true, true, true));
		assertEquals(Situation.RAID, Situation.of(true, true, true, true, true, true, true));
	}

	@Test
	void aProblemIsAMissingToolOrFullStorage() {
		for (WorkerStatus s : WorkerStatus.values()) {
			assertEquals(s == WorkerStatus.NEEDS_TOOL || s == WorkerStatus.STORAGE_FULL, TalkRules.problem(s), s.name());
		}
	}

	@Test
	void nightIsTheWalkHomeAndTheEvening() {
		for (DayPhase p : DayPhase.values()) {
			assertEquals(p == DayPhase.GO_HOME || p == DayPhase.TAVERN || p == DayPhase.SLEEP, TalkRules.night(p), p.name());
		}
	}

	@Test
	void aShoveIsWalkingIntoTheVillagerNotStandingOrTurningAway() {
		assertTrue(TalkRules.shoves(0.2, 0, 0.6, 0), "walking at it");
		assertTrue(TalkRules.shoves(0.15, 0.15, 0.5, 0.1), "walking at it at a slant");
		assertFalse(TalkRules.shoves(0, 0, 0.6, 0), "standing beside it");
		assertFalse(TalkRules.shoves(-0.2, 0, 0.6, 0), "walking away");
		assertFalse(TalkRules.shoves(0, 0.2, 0.6, 0), "walking past");
		assertFalse(TalkRules.shoves(0.05, 0, 0.6, 0), "sneaking up");
		assertFalse(TalkRules.shoves(20, 0, 0.6, 0), "teleported there");
	}

	// ---- the gaps and the setting

	@Test
	void aPlayerHearsAboutOneLineAMinute() {
		assertEquals(900, TalkRules.gap(Situation.PASS, TalkLevel.NORMAL, 0));
		assertEquals(1200, TalkRules.gap(Situation.HUNGRY, TalkLevel.NORMAL, 0.5));
		assertEquals(1500, TalkRules.gap(Situation.NIGHT, TalkLevel.NORMAL, 1));
		assertEquals(Balance.TALK_RAID_GAP, TalkRules.gap(Situation.RAID, TalkLevel.NORMAL, 0.9));
		assertEquals(Balance.TALK_SHOVED_GAP, TalkRules.gap(Situation.SHOVED, TalkLevel.NORMAL, 0.9));
	}

	/** The celebration is over within {@link Balance#CELEBRATE_TICKS}: with the ordinary gap after the raid's last line nobody would mention it. */
	@Test
	void aWonRaidIsTalkedAboutWhileItIsCelebrated() {
		assertEquals(Balance.TALK_RAID_GAP, TalkRules.gap(Situation.WON, TalkLevel.NORMAL, 0.9));
	}

	@Test
	void quietIsThreeTimesTheGapAndLotsAThird() {
		assertEquals(3600, TalkRules.gap(Situation.PASS, TalkLevel.QUIET, 0.5));
		assertEquals(400, TalkRules.gap(Situation.PASS, TalkLevel.LOTS, 0.5));
		assertEquals(600, TalkRules.gap(Situation.RAID, TalkLevel.QUIET, 0.5));
		assertEquals(7200, TalkRules.chatGap(TalkLevel.QUIET));
		assertEquals(2400, TalkRules.chatGap(TalkLevel.NORMAL));
		assertEquals(800, TalkRules.chatGap(TalkLevel.LOTS));
	}

	@Test
	void theGapsRunPerPlayerAndARaidLineComesSooner() {
		TalkMemory m = new TalkMemory();
		assertTrue(m.playerReady(PLAYER, Situation.PASS, TalkLevel.NORMAL, 1000), "nothing said yet");
		m.heard(PLAYER, Situation.PASS, 1000, 0.5);
		assertFalse(m.playerReady(PLAYER, Situation.PASS, TalkLevel.NORMAL, 2199));
		assertTrue(m.playerReady(PLAYER, Situation.PASS, TalkLevel.NORMAL, 2200));
		assertTrue(m.playerReady(OTHER, Situation.PASS, TalkLevel.NORMAL, 1001), "another player's gap is its own");
		assertFalse(m.playerReady(PLAYER, Situation.RAID, TalkLevel.NORMAL, 1199));
		assertTrue(m.playerReady(PLAYER, Situation.RAID, TalkLevel.NORMAL, 1200));
		assertTrue(m.playerReady(PLAYER, Situation.PASS, TalkLevel.LOTS, 1400), "a change of the setting counts at once");
		assertFalse(m.playerReady(PLAYER, Situation.PASS, TalkLevel.QUIET, 4599));
	}

	@Test
	void offMeansNoLineAtAll() {
		TalkMemory m = new TalkMemory();
		for (Situation s : Situation.values()) assertFalse(m.playerReady(PLAYER, s, TalkLevel.OFF, 100_000), s.name());
		assertFalse(m.chatReady(PLAYER, TalkLevel.OFF, 100_000));
	}

	@Test
	void aShoveSkipsThePlayersGapButHasItsOwn() {
		TalkMemory m = new TalkMemory();
		m.heard(PLAYER, Situation.PASS, 1000, 0.5);
		assertTrue(m.playerReady(PLAYER, Situation.SHOVED, TalkLevel.NORMAL, 1001));
		m.heard(PLAYER, Situation.SHOVED, 1001, 0.5);
		assertFalse(m.playerReady(PLAYER, Situation.SHOVED, TalkLevel.NORMAL, 1100));
		assertTrue(m.playerReady(PLAYER, Situation.SHOVED, TalkLevel.NORMAL, 1101));
	}

	@Test
	void aVillagerSpeaksOnceInTwoMinutesButNotInARaidOrWhenShoved() {
		TalkMemory m = new TalkMemory();
		assertTrue(m.villagerReady(VILLAGER, Situation.PASS, 500));
		m.spoke(VILLAGER, 500);
		assertFalse(m.villagerReady(VILLAGER, Situation.PASS, 500 + Balance.TALK_VILLAGER_GAP - 1));
		assertTrue(m.villagerReady(VILLAGER, Situation.PASS, 500 + Balance.TALK_VILLAGER_GAP));
		assertTrue(m.villagerReady(VILLAGER, Situation.RAID, 501));
		assertTrue(m.villagerReady(VILLAGER, Situation.SHOVED, 501));
	}

	@Test
	void aConversationHasItsOwnGapPerPlayer() {
		TalkMemory m = new TalkMemory();
		assertTrue(m.chatReady(PLAYER, TalkLevel.NORMAL, 100));
		m.heardChat(PLAYER, table().conversations().get(0), 100);
		assertFalse(m.chatReady(PLAYER, TalkLevel.NORMAL, 100 + Balance.TALK_CHAT_GAP - 1));
		assertTrue(m.chatReady(PLAYER, TalkLevel.NORMAL, 100 + Balance.TALK_CHAT_GAP));
		assertTrue(m.chatReady(OTHER, TalkLevel.NORMAL, 101));
	}

	@Test
	void aPlayerWhoLeftIsForgotten() {
		TalkMemory m = new TalkMemory();
		m.heard(PLAYER, Situation.PASS, 1000, 0.5);
		m.forget(PLAYER);
		assertTrue(m.playerReady(PLAYER, Situation.PASS, TalkLevel.NORMAL, 1001));
	}

	// ---- the pick

	@Test
	void aLineIsNotRepeatedUntilHalfOfItsPoolHasBeenUsed() {
		VoiceLines t = table();
		for (Voice voice : Voice.values()) {
			List<VoiceLine> pool = t.pool(Situation.PASS, voice);
			int half = (pool.size() + 1) / 2;
			TalkMemory m = new TalkMemory();
			Random r = new Random(7);
			List<String> said = new ArrayList<>();
			for (int i = 0; i < 400; i++) {
				VoiceLine l = m.pick(PLAYER, pool, r.nextDouble()).orElseThrow();
				List<String> last = said.subList(Math.max(0, said.size() - half), said.size());
				assertFalse(last.contains(l.id()), l.id() + " again after " + last);
				m.used(PLAYER, l);
				said.add(l.id());
			}
			assertEquals(pool.size(), new HashSet<>(said).size(), "every line is said");
		}
	}

	@Test
	void theUsedLinesArePerPlayerAndPerPool() {
		VoiceLines t = table();
		TalkMemory m = new TalkMemory();
		List<VoiceLine> pool = t.pool(Situation.PASS, Voice.FEMALE);
		VoiceLine first = m.pick(PLAYER, pool, 0).orElseThrow();
		m.used(PLAYER, first);
		assertEquals(first, m.pick(OTHER, pool, 0).orElseThrow(), "the other player has not heard it");
		assertNotEquals(first, m.pick(PLAYER, pool, 0).orElseThrow());
		m.used(PLAYER, t.byId("raid_f1").orElseThrow());
		m.used(PLAYER, t.byId("pass_m1").orElseThrow());
		assertNotEquals(first, m.pick(PLAYER, pool, 0).orElseThrow(), "lines of other pools do not count");
	}

	@Test
	void aPoolOfOneRepeatsAndAnEmptyOneSaysNothing() {
		TalkMemory m = new TalkMemory();
		List<VoiceLine> one = table().pool(Situation.RAID, Voice.MALE);
		m.used(PLAYER, one.get(0));
		assertEquals(one.get(0), m.pick(PLAYER, one, 0.99).orElseThrow());
		assertTrue(m.pick(PLAYER, List.of(), 0.5).isEmpty());
	}

	// ---- to each other

	@Test
	void aConversationFitsThePairsVoicesInEitherOrder() {
		VoiceLines t = table();
		TalkMemory m = new TalkMemory();
		Set<Integer> mixed = new HashSet<>(), men = new HashSet<>(), women = new HashSet<>();
		Random r = new Random(3);
		for (int i = 0; i < 200; i++) {
			Conversation.Casting a = m.pickChat(PLAYER, t.conversations(), Voice.FEMALE, Voice.MALE, r.nextDouble()).orElseThrow();
			mixed.add(a.chat().number());
			assertFalse(a.firstStarts(), "conversation 1 is started by a man: the second of this pair");
			men.add(m.pickChat(PLAYER, t.conversations(), Voice.MALE, Voice.MALE, r.nextDouble()).orElseThrow().chat().number());
			women.add(m.pickChat(PLAYER, t.conversations(), Voice.FEMALE, Voice.FEMALE, r.nextDouble()).orElseThrow().chat().number());
		}
		assertEquals(Set.of(1), mixed);
		assertEquals(Set.of(2), men);
		assertEquals(Set.of(3), women);
		assertTrue(m.pickChat(PLAYER, List.of(), Voice.MALE, Voice.MALE, 0.5).isEmpty());
		assertTrue(m.pickChat(PLAYER, t.conversations().subList(1, 2), Voice.MALE, Voice.FEMALE, 0.5).isEmpty(), "none for this pair");
	}

	@Test
	void thePartsFollowEachOtherEightTicksApart() {
		Conversation c = table().conversations().get(0);
		List<Conversation.Cue> cues = c.cues();
		assertEquals(List.of(0, 48, 86), cues.stream().map(Conversation.Cue::at).toList());
		assertEquals(List.of(true, false, true), cues.stream().map(Conversation.Cue::starter).toList(), "the two take turns");
		assertEquals(111, c.ticks(), "until the last part ends");
	}

	@Test
	void theStopIsCapped() {
		Conversation c = table().conversations().get(2);
		assertEquals(308, c.ticks());
		assertEquals(Balance.TALK_CHAT_MAX, c.stopTicks());
		assertEquals(111, table().conversations().get(0).stopTicks());
	}

	// ---- one at a time

	@Test
	void twoLinesClashWhenOnePlayerIsNearBoth() {
		assertTrue(TalkRules.clash(16, 3));
		assertFalse(TalkRules.clash(16.1, 3), "the other one is far off");
		assertFalse(TalkRules.clash(3, 17));
	}

	// ---- the setting

	@Test
	void theSettingGoesRoundAndReadsBack() {
		assertEquals(List.of(TalkLevel.OFF, TalkLevel.QUIET, TalkLevel.NORMAL, TalkLevel.LOTS), List.of(TalkLevel.values()));
		assertEquals(TalkLevel.OFF, TalkLevel.LOTS.next());
		assertEquals(TalkLevel.LOTS, TalkLevel.NORMAL.next());
		for (TalkLevel l : TalkLevel.values()) {
			assertEquals(l, TalkLevel.byId(l.id()).orElseThrow());
			assertEquals(l, TalkLevel.byOrdinal(l.ordinal()));
		}
		assertTrue(TalkLevel.byId("loud").isEmpty());
		assertEquals(TalkLevel.OFF, TalkLevel.byOrdinal(-1), "a number no setting has: say nothing");
		assertEquals(TalkLevel.OFF, TalkLevel.byOrdinal(99));
	}
}
