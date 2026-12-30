package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.heart.PeopleView.PersonRow;
import dev.villageheart.core.heart.PersonPage.LinkRow;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The Population tab's list and page, and the team effect when hiring or moving (#132). */
class PeoplePagesTest {
	private static UUID id(int i) { return new UUID(0xAA00L + i, i); }

	private static People book() {
		return People.EMPTY.start(1).see(id(1), "Bram", 1, true).see(id(2), "Til", 1, true).see(id(3), "Os", 1, true)
				.withTraits(id(1), Traits.of(Trait.HARD_WORKER, Trait.CHATTY))
				.withScore(id(1), id(2), 42, 1).withScore(id(1), id(3), -35, 1);
	}

	@Test
	void theTeamTextSaysThePercentOrNothing() {
		assertEquals(Optional.empty(), PeoplePages.teamText(0));
		TextLine up = PeoplePages.teamText(5).orElseThrow();
		assertEquals("gui.villageheart.heart.team", up.key());
		assertEquals(List.of("+5"), up.args());
		assertEquals("Team %s%%", up.fallback());
		assertEquals(List.of("-10"), PeoplePages.teamText(-10).orElseThrow().args());
		assertEquals(HeartTexts.english("team"), up.fallback(), "the screen and the lang file agree");
	}

	@Test
	void theListIsSortedByNameWithTraitsAndTeams() {
		var residents = List.of(new PeoplePages.Resident(id(1), "Bram", "farmer", 2, PersonRow.WORKER),
				new PeoplePages.Resident(id(2), "Til", "farmer", 1, PersonRow.WORKER),
				new PeoplePages.Resident(id(4), "Ada", "", 0, PersonRow.BABY));
		PeopleView v = PeoplePages.view(book(), residents, Map.of(id(1), List.of(id(2), id(3)), id(2), List.of(id(1))), true);
		assertEquals(List.of("Ada", "Bram", "Til"), v.living().stream().map(PersonRow::name).toList());
		PersonRow bram = v.row(id(1)).orElseThrow();
		assertEquals(Trait.HARD_WORKER.ordinal(), bram.traitA());
		assertEquals(Trait.CHATTY.ordinal(), bram.traitB());
		assertEquals(-5, bram.team(), "one liked (+5) and one disliked (-10)");
		assertEquals(List.of(new PeopleView.MateRow("Til", 42), new PeopleView.MateRow("Os", -35)), bram.mates());
		assertEquals(5, v.row(id(2)).orElseThrow().team());
		assertEquals(PersonRow.BABY, v.row(id(4)).orElseThrow().kind());
		assertEquals(Traits.roll(id(4)).list().get(0).ordinal(), v.row(id(4)).orElseThrow().traitA(), "a villager the book has not seen: its roll");
		PeopleView off = PeoplePages.view(book(), residents, Map.of(id(1), List.of(id(2), id(3))), false);
		assertEquals(0, off.row(id(1)).orElseThrow().team(), "neutral while the people switch is off");
	}

	@Test
	void theRememberedAreListedNewestFirst() {
		People b = book().died(id(3), "miner", "minecraft:zombie", 4).died(id(2), "", "minecraft:fall", 6);
		PeopleView v = PeoplePages.view(b, List.of(), Map.of(), true);
		assertEquals(List.of("Til", "Os"), v.remembered().stream().map(PersonRow::name).toList());
		assertEquals(PersonRow.DEAD, v.remembered().get(1).kind());
		assertEquals(4, v.remembered().get(1).day());
		assertEquals("miner", v.remembered().get(1).jobId());
	}

	@Test
	void thePageHasTraitsFamilyFriendsDislikesAndTheStory() {
		People b = book().born(id(5), "Kid", List.of(id(1), id(2)), 3);
		var now = Optional.of(new PeoplePages.Resident(id(1), "Bram", "farmer", 2, PersonRow.WORKER));
		PersonPage p = PeoplePages.page(b, id(1), now, 10, "", List.of()).orElseThrow();
		assertEquals("Bram", p.name());
		assertEquals(10, p.days(), "days 1 to 10");
		assertEquals(Trait.HARD_WORKER.ordinal(), p.traitA());
		assertEquals(List.of(new LinkRow(id(5), "Kid", LinkRow.CHILD, 0, false)), p.family());
		assertEquals(LinkRow.BEST, p.friends().get(0).relation());
		assertEquals(42, p.friends().get(0).score());
		assertEquals(-35, p.dislikes().get(0).score());
		assertEquals(StoryKind.CHILD_BORN.ordinal(), p.story().get(0).kind(), "newest first");
		PersonPage kid = PeoplePages.page(b, id(5), Optional.empty(), 10, "", List.of()).orElseThrow();
		assertEquals(2, kid.family().size());
		assertEquals(LinkRow.PARENT, kid.family().get(0).relation());
		assertTrue(PeoplePages.page(b, id(99), Optional.empty(), 10, "", List.of()).isEmpty(), "nobody by that id");
	}

	@Test
	void eachPlaceShowsHowTheVillagerWouldGetOnThere() {
		HeartLocation a = new HeartLocation("minecraft:overworld", 1, 64, 1), c = new HeartLocation("minecraft:overworld", 9, 64, 9);
		var rows = PeoplePages.places(book(), id(1), List.of(new PeoplePages.PlaceFact(a, "farmhouse", 1, List.of(id(2))),
				new PeoplePages.PlaceFact(c, "farmhouse", 2, List.of(id(3)))), true);
		assertEquals(5, rows.get(0).team(), "with a friend: Team +5%");
		assertEquals(-10, rows.get(1).team(), "with a dislike: Team -10%");
		assertEquals(List.of(new PeopleView.MateRow("Os", -35)), rows.get(1).mates());
		assertEquals(2, rows.get(1).free());
	}

	/** #133: everyone in the village has a mood on its page, with or without a job; the remembered have none. */
	@Test
	void theLivingHaveAMoodAndTheRememberedNone() {
		MoodView mood = new MoodView(72, List.of(new MoodReason(MoodKind.TAVERN, 10, List.of())), 0);
		People b = book().born(id(5), "Kid", List.of(id(1)), 3).died(id(3), "miner", "minecraft:zombie", 4);
		for (int kind : new int[] {PersonRow.WORKER, PersonRow.UNEMPLOYED, PersonRow.NITWIT, PersonRow.BABY}) {
			var now = Optional.of(new PeoplePages.Resident(id(5), "Kid", "", 0, kind));
			PersonPage p = PeoplePages.page(b, id(5), now, 10, "", List.of()).orElseThrow().withMood(mood);
			assertEquals(Optional.of(mood), p.mood(), "kind " + kind);
			assertEquals("Kid", p.name());
		}
		PersonPage dead = PeoplePages.page(b, id(3), Optional.empty(), 10, "", List.of()).orElseThrow();
		assertEquals(PersonRow.DEAD, dead.kind());
		assertEquals(Optional.empty(), dead.withMood(mood).mood());
	}
}
