package dev.villageheart.core.people;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** How relationships move and what they do (#132). */
class RelationRulesTest {
	private static UUID id(int i) { return new UUID(0x51EE_0000L + i, i * 0x9E3779B97F4A7C15L); }

	/** Two plain villagers (no Chatty or Shy) that do not clash. */
	private static UUID[] friendlyPair() {
		for (int i = 0; i < 1000; i++) {
			UUID a = id(2 * i), b = id(2 * i + 1);
			if (!RelationRules.clash(a, b)) return new UUID[] {a, b};
		}
		throw new AssertionError("no friendly pair");
	}

	private static UUID[] clashingPair() {
		for (int i = 0; i < 1000; i++) {
			UUID a = id(2 * i), b = id(2 * i + 1);
			if (RelationRules.clash(a, b)) return new UUID[] {a, b};
		}
		throw new AssertionError("no clashing pair");
	}

	private static People plain(UUID... ids) {
		People p = People.EMPTY.start(1);
		for (UUID x : ids) p = p.see(x, "v" + x.getLeastSignificantBits(), 1, false).withTraits(x, Traits.of(Trait.STURDY, Trait.BRAVE));
		return p;
	}

	@Test
	void eventsAddTheirPoints() {
		UUID[] ab = friendlyPair();
		People p = plain(ab);
		p = p.event(ab[0], ab[1], RelationEvent.GREETING, 1);
		assertEquals(1, p.score(ab[0], ab[1]));
		p = p.event(ab[0], ab[1], RelationEvent.BELL_CHAT, 1).event(ab[1], ab[0], RelationEvent.TAVERN_TABLE, 1);
		assertEquals(5, p.score(ab[0], ab[1]), "either order: one score per pair");
		p = p.event(ab[0], ab[1], RelationEvent.WORKED_TOGETHER, 2).event(ab[0], ab[1], RelationEvent.RAID_TOGETHER, 2);
		assertEquals(11, p.score(ab[0], ab[1]));
	}

	@Test
	void chattyAndShyScaleEachChange() {
		UUID[] ab = friendlyPair();
		People p = plain(ab).withTraits(ab[0], Traits.of(Trait.CHATTY, Trait.BRAVE));
		p = p.event(ab[0], ab[1], RelationEvent.BELL_CHAT, 1);
		assertEquals(30, p.tenths(ab[0], ab[1]), "chatty: 2 x 1.5 = 3 points");
		p = plain(ab).withTraits(ab[0], Traits.of(Trait.SHY, Trait.BRAVE)).withTraits(ab[1], Traits.of(Trait.SHY, Trait.STURDY));
		p = p.event(ab[0], ab[1], RelationEvent.GREETING, 1);
		assertEquals(3, p.tenths(ab[0], ab[1]), "two shy: 1 x 0.5 x 0.5 = a quarter point (in tenths, rounded)");
	}

	@Test
	void aboutOnePairInSixClashesForLifeAndTheirEventsCountAgainstThem() {
		int clashes = 0, n = 6000;
		for (int i = 0; i < n; i++) {
			UUID a = id(3 * i), b = id(3 * i + 7);
			boolean c = RelationRules.clash(a, b);
			assertEquals(c, RelationRules.clash(b, a), "symmetric");
			assertEquals(c, RelationRules.clash(a, b), "fixed");
			if (c) clashes++;
		}
		double share = clashes / (double) n;
		assertTrue(share > 1.0 / Balance.RELATION_CLASH_ONE_IN - 0.03 && share < 1.0 / Balance.RELATION_CLASH_ONE_IN + 0.03, "about 1 in 6: " + share);
		UUID[] ab = clashingPair();
		People p = plain(ab).event(ab[0], ab[1], RelationEvent.BELL_CHAT, 1);
		assertEquals(-2, p.score(ab[0], ab[1]), "a clashing pair drifts to dislike");
		assertFalse(RelationRules.clash(ab[0], ab[0]), "nobody clashes with itself");
	}

	@Test
	void scoresAreCapped() {
		UUID[] ab = friendlyPair();
		People p = plain(ab);
		for (int i = 0; i < 40; i++) p = p.event(ab[0], ab[1], RelationEvent.RAID_TOGETHER, 1);
		assertEquals(100, p.score(ab[0], ab[1]));
		UUID[] cd = clashingPair();
		People q = plain(cd);
		for (int i = 0; i < 40; i++) q = q.event(cd[0], cd[1], RelationEvent.RAID_TOGETHER, 1);
		assertEquals(-100, q.score(cd[0], cd[1]));
	}

	@Test
	void withNoEventsAScoreFadesAPointEveryTwoDays() {
		assertEquals(100, RelationRules.fade(100, 0, 10, 11), "one day later: no fade yet");
		assertEquals(90, RelationRules.fade(100, 0, 10, 12), "two days: one point");
		assertEquals(100, RelationRules.fade(100, 0, 10, 13));
		assertEquals(90, RelationRules.fade(100, 0, 10, 14));
		assertEquals(-90, RelationRules.fade(-100, 0, 10, 12), "a dislike fades up");
		assertEquals(0, RelationRules.fade(5, 0, 10, 12), "never past 0");
		assertEquals(400, RelationRules.fade(400, 400, 10, 12), "family stays at its start");
		UUID[] ab = friendlyPair();
		People p = plain(ab);
		for (int i = 0; i < 3; i++) p = p.event(ab[0], ab[1], RelationEvent.TAVERN_TABLE, 1); // 6 on day 1
		for (long d = 2; d <= 6; d++) p = p.dayPass(d, List.of());
		assertEquals(4, p.score(ab[0], ab[1]), "days 3 and 5 faded a point each");
		for (long d = 7; d <= 14; d++) p = p.dayPass(d, List.of());
		assertEquals(0, p.score(ab[0], ab[1]));
		assertTrue(p.bonds().isEmpty(), "a pair at 0 is not stored");
	}

	@Test
	void eachDayInTheSameBuildingCounts() {
		UUID[] ab = friendlyPair();
		People p = plain(ab).dayPass(2, List.of(List.of(ab[0], ab[1])));
		assertEquals(1, p.score(ab[0], ab[1]));
	}

	@Test
	void thresholdsFriendsBestFriendAndDislikes() {
		assertTrue(RelationRules.friend(30));
		assertFalse(RelationRules.friend(29));
		assertTrue(RelationRules.dislike(-30));
		assertFalse(RelationRules.dislike(-29));
		UUID[] ab = friendlyPair();
		UUID c = id(9001);
		for (int i = 9001; RelationRules.clash(ab[0], c); i += 2) c = id(i);
		People p = plain(ab[0], ab[1], c);
		for (int i = 0; i < 6; i++) p = p.event(ab[0], ab[1], RelationEvent.RAID_TOGETHER, 3);
		assertEquals(Optional.of(ab[1]), p.bestFriend(ab[0]));
		assertTrue(p.person(ab[0]).orElseThrow().story().has(StoryKind.NEW_FRIEND), "crossing +30 writes a new friend");
		assertTrue(p.person(ab[0]).orElseThrow().story().has(StoryKind.BEST_FRIEND));
		for (int i = 0; i < 8; i++) p = p.event(ab[0], c, RelationEvent.RAID_TOGETHER, 4);
		assertEquals(Optional.of(c), p.bestFriend(ab[0]), "the highest score is the best friend");
		assertEquals(2, p.friends(ab[0]).size());
		UUID[] cd = clashingPair();
		People q = plain(cd);
		for (int i = 0; i < 6; i++) q = q.event(cd[0], cd[1], RelationEvent.RAID_TOGETHER, 3);
		assertEquals(1, q.dislikes(cd[0]).size());
		assertEquals(-30, q.dislikes(cd[0]).get(0).score());
		assertTrue(q.person(cd[1]).orElseThrow().story().has(StoryKind.NEW_DISLIKE));
	}

	@Test
	void familyStartsAt40AndNeverClashes() {
		UUID[] cd = clashingPair();
		People p = plain(cd[0]).born(cd[1], "Baby", List.of(cd[0]), 5);
		assertEquals(Balance.RELATION_FAMILY_START, p.score(cd[0], cd[1]));
		assertTrue(p.family(cd[0], cd[1]));
		assertFalse(p.clash(cd[0], cd[1]), "family is never a clash");
		p = p.event(cd[0], cd[1], RelationEvent.BELL_CHAT, 5);
		assertEquals(42, p.score(cd[0], cd[1]), "family events count for them");
		for (long d = 6; d <= 30; d++) p = p.dayPass(d, List.of());
		assertEquals(40, p.score(cd[0], cd[1]), "family fades back to 40, no lower");
	}

	@Test
	void theCoworkerFactorAndItsCaps() {
		assertEquals(1.0, RelationRules.coworkerFactor(0, 0), 1e-9);
		assertEquals(1.05, RelationRules.coworkerFactor(1, 0), 1e-9);
		assertEquals(1.10, RelationRules.coworkerFactor(2, 0), 1e-9);
		assertEquals(1.10, RelationRules.coworkerFactor(5, 0), 1e-9, "liked: cap +10%");
		assertEquals(0.90, RelationRules.coworkerFactor(0, 1), 1e-9);
		assertEquals(0.80, RelationRules.coworkerFactor(0, 2), 1e-9);
		assertEquals(0.80, RelationRules.coworkerFactor(0, 4), 1e-9, "disliked: cap -20%");
		assertEquals(0.95, RelationRules.coworkerFactor(1, 1), 1e-9);
		assertEquals(5, RelationRules.percent(1.05));
		assertEquals(-10, RelationRules.percent(0.90));
		// the worst case of the plan: Lazy with two disliked coworkers
		assertEquals(0.72, TraitEffects.workSpeed(Traits.of(Trait.LAZY, Trait.BRAVE)) * RelationRules.coworkerFactor(0, 2), 1e-9);
	}

	@Test
	void theTeamOfAWorkerNamesWhoItLikesAndDislikes() {
		UUID[] ab = friendlyPair();
		UUID[] cd = clashingPair();
		People p = plain(ab[0], ab[1], cd[0], cd[1]);
		for (int i = 0; i < 7; i++) p = p.event(ab[0], ab[1], RelationEvent.RAID_TOGETHER, 1);
		People.Team t = p.team(ab[0], List.of(ab[0], ab[1], cd[0]));
		assertEquals(5, t.percent());
		assertEquals(1, t.mates().size());
		assertEquals(ab[1], t.mates().get(0).id());
		assertEquals(35, t.mates().get(0).score());
		assertEquals(People.Team.NONE, p.team(cd[0], List.of(cd[1])), "nothing at 0");
	}
}
