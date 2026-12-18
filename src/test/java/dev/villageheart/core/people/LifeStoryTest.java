package dev.villageheart.core.people;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Life stories, families and the remembered (#132). */
class LifeStoryTest {
	private static UUID id(int i) { return new UUID(0x10F3_0000L + i, i); }

	@Test
	void aStoryKeepsAtMost40NewestFirst() {
		LifeStory s = LifeStory.EMPTY;
		for (int d = 1; d <= 60; d++) s = s.add(StoryEntry.of(StoryKind.LEVEL_UP, d, "farmer", "2"));
		assertEquals(Balance.STORY_MAX, s.size());
		assertEquals(60, s.entries().get(0).day(), "newest first");
		assertEquals(21, s.entries().get(39).day(), "the oldest went first");
	}

	@Test
	void bornAndTheFoundingAlwaysStay() {
		LifeStory s = LifeStory.EMPTY.add(StoryEntry.of(StoryKind.BORN, 1, "Ma", "Pa"));
		for (int d = 2; d <= 80; d++) s = s.add(StoryEntry.of(StoryKind.HIRED, d, "farmer"));
		assertEquals(Balance.STORY_MAX, s.size());
		assertEquals(StoryKind.BORN, s.entries().get(39).kind(), "born stays at the end");
		assertEquals(80, s.entries().get(0).day());
		LifeStory f = LifeStory.EMPTY.add(StoryEntry.of(StoryKind.FOUNDING, 1));
		for (int d = 2; d <= 80; d++) f = f.add(StoryEntry.of(StoryKind.FIRED, d, "farmer"));
		assertTrue(f.has(StoryKind.FOUNDING));
	}

	@Test
	void argsAreCut() {
		StoryEntry e = StoryEntry.of(StoryKind.NEW_FRIEND, 1, "x".repeat(100), "b", "c");
		assertEquals(2, e.args().size());
		assertEquals(StoryEntry.MAX_ARG, e.args().get(0).length());
	}

	@Test
	void theFirstCensusOfAFreshClaimIsTheFoundingLaterOnesArrive() {
		People p = People.EMPTY.start(3).see(id(1), "A", 3, true).see(id(2), "B", 3, false).see(id(3), "C", 5, false);
		assertEquals(Origin.FOUNDING, p.person(id(1)).orElseThrow().origin());
		assertTrue(p.person(id(1)).orElseThrow().story().has(StoryKind.FOUNDING));
		assertEquals(Origin.BEFORE, p.person(id(2)).orElseThrow().origin(), "seen on the day the book started: lived here before");
		assertEquals(Origin.ARRIVED, p.person(id(3)).orElseThrow().origin());
		assertEquals(StoryKind.ARRIVED, p.person(id(3)).orElseThrow().story().entries().get(0).kind());
		assertEquals(p.person(id(3)).orElseThrow().traits(), Traits.roll(id(3)), "traits rolled from the id");
		People q = p.see(id(3), "Cee", 9, false);
		assertEquals("Cee", q.person(id(3)).orElseThrow().name(), "the name follows its tag");
		assertEquals(1, q.person(id(3)).orElseThrow().story().size(), "seeing again adds nothing to the story");
	}

	@Test
	void aBirthRecordsTheParentsAndTheParentsTheChild() {
		People p = People.EMPTY.start(1).see(id(1), "Ma", 1, false).see(id(2), "Pa", 1, false).born(id(3), "Kid", List.of(id(1), id(2)), 4);
		Person kid = p.person(id(3)).orElseThrow();
		assertEquals(Origin.BORN, kid.origin());
		assertEquals(List.of(id(1), id(2)), kid.parents());
		assertEquals(List.of("Ma", "Pa"), kid.story().entries().get(0).args());
		assertEquals(List.of(id(3)), p.person(id(1)).orElseThrow().children());
		assertEquals(StoryKind.CHILD_BORN, p.person(id(2)).orElseThrow().story().entries().get(0).kind());
		assertEquals(40, p.score(id(1), id(3)));
		assertEquals(40, p.score(id(2), id(3)));
	}

	@Test
	void aDeathIsRememberedAndFriendsAndFamilyAreTold() {
		People p = People.EMPTY.start(1).see(id(1), "Ma", 1, false).see(id(2), "Pal", 1, false).see(id(4), "Other", 1, false)
				.born(id(3), "Kid", List.of(id(1)), 2).withScore(id(1), id(2), 50, 2).withScore(id(1), id(4), 10, 2);
		p = p.died(id(1), "minecraft:farmer", "minecraft:zombie", 7);
		assertTrue(p.person(id(1)).isEmpty(), "no longer living");
		Remembered r = p.remembered(id(1)).orElseThrow();
		assertEquals(StoryKind.DIED, r.person().story().entries().get(0).kind());
		assertEquals(7, r.diedDay());
		assertEquals("minecraft:zombie", r.cause());
		assertEquals(StoryKind.FRIEND_DIED, p.person(id(2)).orElseThrow().story().entries().get(0).kind());
		assertEquals(List.of("Ma"), p.person(id(2)).orElseThrow().story().entries().get(0).args());
		assertEquals(StoryKind.FAMILY_DIED, p.person(id(3)).orElseThrow().story().entries().get(0).kind());
		assertFalse(p.person(id(4)).orElseThrow().story().has(StoryKind.FRIEND_DIED), "a score of 10 is no friend");
		assertTrue(p.bondsOf(id(1)).isEmpty(), "the dead keep no bonds");
		assertEquals("Ma", p.nameOf(id(1)), "the remembered keep their name");
		assertEquals(p, p.see(id(1), "Ma", 8, false), "the dead do not come back");
	}

	@Test
	void theRememberedKeepTheLast32() {
		People p = People.EMPTY.start(1);
		for (int i = 0; i < 40; i++) p = p.see(id(i), "V" + i, 1, false).died(id(i), "", "x", 2 + i);
		assertEquals(Balance.REMEMBERED_MAX, p.remembered().size());
		assertEquals(id(39), p.remembered().get(0).person().id(), "newest first");
		assertTrue(p.remembered(id(0)).isEmpty(), "the oldest went");
	}
}
