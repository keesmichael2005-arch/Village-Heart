package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.heart.CaravanLines.Text;
import dev.villageheart.core.mood.Mood;
import dev.villageheart.core.mood.MoodBand;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.mood.VillageMood;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** #133: the mood lines of the Heart book: a villager's page and the Village page. */
class MoodLinesTest {
	/** A villager's page while it scrolls: 6 pixels narrower. */
	private static final int SCROLLED_W = HeartBook.PAGE_W - 6;

	private static String why(MoodKind kind, String... args) { return MoodLines.reason(new MoodReason(kind, 10, List.of(args))).english(); }

	private static VillageMood village(int average, MoodKind kind, int villagers) {
		return new VillageMood(OptionalInt.of(average), Optional.of(new VillageMood.Complaint(kind, villagers)));
	}

	private static int width(Text t) { return BookFont.width(t.english()); }

	// ---- a villager's page ---------------------------------------------------------------------------

	@Test void theHeadingIsTheScoreAndItsBand() {
		assertEquals("Mood 0 (Miserable)", MoodLines.score(0).english());
		assertEquals("Mood 19 (Miserable)", MoodLines.score(19).english());
		assertEquals("Mood 20 (Unhappy)", MoodLines.score(20).english());
		assertEquals("Mood 40 (Content)", MoodLines.score(40).english());
		assertEquals("Mood 72 (Happy)", MoodLines.score(72).english());
		assertEquals("Mood 100 (Joyful)", MoodLines.score(100).english());
	}

	@Test void everyReasonHasItsLine() {
		assertEquals("Cooked dinner", why(MoodKind.COOKED_DINNER));
		assertEquals("Varied food: 4 kinds", why(MoodKind.VARIED_FOOD, "4"));
		assertEquals("House appeal 62", why(MoodKind.NICE_HOUSE, "62"));
		assertEquals("House appeal 20", why(MoodKind.POOR_HOUSE, "20"));
		assertEquals("Tavern last night", why(MoodKind.TAVERN));
		assertEquals("Friend: Bram", why(MoodKind.FRIENDS, "Bram"));
		assertEquals("Friends: Bram, Til, Os", why(MoodKind.FRIENDS, "Bram", "Til", "Os"));
		assertEquals("Won a raid", why(MoodKind.RAID_WON));
		assertEquals("New baby Pip", why(MoodKind.NEW_BABY, "Pip"));
		assertEquals("Missed dinner", why(MoodKind.MISSED_DINNER, "1"));
		assertEquals("Missed dinners (2+)", why(MoodKind.MISSED_DINNER, "2"));
		assertEquals("No home", why(MoodKind.NO_HOME));
		assertEquals("Not paid", why(MoodKind.UNPAID));
		assertEquals("Disliked coworker: Os", why(MoodKind.DISLIKED_COWORKERS, "Os"));
		assertEquals("Disliked coworkers: Os, Til", why(MoodKind.DISLIKED_COWORKERS, "Os", "Til"));
		assertEquals("Grieving Bramda", why(MoodKind.FRIEND_DIED, "Bramda"));
		assertEquals("Grieving Bramda (family)", why(MoodKind.FAMILY_DIED, "Bramda"));
	}

	/** An event whose villager had no name still reads as a sentence. */
	@Test void aReasonWithoutItsNameSaysWho() {
		assertEquals("New baby", why(MoodKind.NEW_BABY));
		assertEquals("Grieving a friend", why(MoodKind.FRIEND_DIED));
		assertEquals("Grieving family", why(MoodKind.FAMILY_DIED));
	}

	/** Every kind there is, also one added later, has a text; the fixed ones fit beside their points on one line of a scrolled page. */
	@Test void noKindIsWithoutALineAndTheFixedOnesFit() {
		Set<MoodKind> named = Set.of(MoodKind.FRIENDS, MoodKind.DISLIKED_COWORKERS, MoodKind.NEW_BABY, MoodKind.FRIEND_DIED, MoodKind.FAMILY_DIED);
		for (MoodKind k : MoodKind.values()) {
			String line = why(k, k == MoodKind.VARIED_FOOD ? "12" : "100");
			assertFalse(line.isBlank() || line.contains("%"), k + ": " + line);
			if (!named.contains(k)) assertTrue(BookFont.width(line) <= SCROLLED_W - MoodLines.TEXT_X, k + ": " + line);
		}
	}

	/** The longest names the village gives wrap between words, at most one name a line, never inside a name. */
	@Test void theLongestNamesWrapBetweenWords() {
		String longest = "Brammund";
		assertEquals(VillagerNames.maxLength(), longest.length());
		for (MoodKind k : new MoodKind[] {MoodKind.FRIENDS, MoodKind.DISLIKED_COWORKERS, MoodKind.FAMILY_DIED, MoodKind.FRIEND_DIED, MoodKind.NEW_BABY}) {
			boolean crowd = k == MoodKind.FRIENDS || k == MoodKind.DISLIKED_COWORKERS;
			String line = crowd ? why(k, longest, longest, longest) : why(k, longest);
			int w = SCROLLED_W - MoodLines.TEXT_X;
			List<String> lines = BookWrap.lines(line, w, w, BookFont::width);
			assertTrue(lines.size() <= 3, lines.toString());
			assertEquals(line, String.join(" ", lines), "no name is split");
			for (String l : lines) assertTrue(BookFont.width(l) <= w, l);
		}
	}

	@Test void pointsHaveTheirSignAndFitTheirColumn() {
		assertEquals("+10", MoodLines.points(10));
		assertEquals("-15", MoodLines.points(-15));
		assertEquals("+5", MoodLines.points(5));
		for (int p : new int[] {Balance.MOOD_MISSED_MORE * Balance.MOOD_TRAIT_DOUBLE, Balance.MOOD_HOUSE_BEST * Balance.MOOD_TRAIT_DOUBLE, Balance.MOOD_NEW_BABY}) {
			assertTrue(BookFont.width(MoodLines.points(p)) <= MoodLines.POINTS_W, MoodLines.points(p));
		}
	}

	@Test void aLongListIsCutAtSixUnlessOnlyOneMoreFollows() {
		assertEquals(0, MoodLines.shown(view(0, 0)));
		assertEquals(6, MoodLines.shown(view(6, 0)));
		assertEquals(7, MoodLines.shown(view(7, 0)), "a line for the seventh is as high as a line that says there is one more");
		assertEquals(6, MoodLines.shown(view(8, 0)));
		assertEquals(6, MoodLines.shown(view(16, 3)));
	}

	private static MoodView view(int reasons, int more) {
		List<MoodReason> r = new ArrayList<>();
		for (int i = 0; i < reasons; i++) r.add(new MoodReason(MoodKind.TAVERN, 10, List.of()));
		return new MoodView(50, r, more);
	}

	@Test void theTooltipOfAVillagerSaysHowItMoves() {
		assertEquals("Every morning the mood moves a third of the way to 50 plus these points.", MoodLines.personTip().english());
		assertEquals(3, Balance.MOOD_STEP_PART, "the text says a third");
	}

	/** The wire caps: the strongest reasons stay, the others are counted; long names are cut to a name's length. */
	@Test void theViewKeepsTheStrongestReasonsAndCountsTheRest() {
		List<MoodReason> many = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_MOOD_REASONS + 4; i++) many.add(new MoodReason(MoodKind.FAMILY_DIED, -25 + i, List.of("N" + i)));
		MoodView v = MoodView.of(new Mood(12, many));
		assertEquals(12, v.score());
		assertEquals(many.subList(0, HeartLimits.MAX_MOOD_REASONS), v.reasons());
		assertEquals(4, v.more());
		MoodView names = MoodView.of(new Mood(50, List.of(new MoodReason(MoodKind.FRIENDS, 12, List.of("x".repeat(90), "b", "c", "d")))));
		assertEquals(List.of("x".repeat(HeartLimits.MAX_NAME), "b", "c"), names.reasons().get(0).args());
		assertEquals(0, names.more());
		assertTrue(HeartLimits.MAX_MOOD_ARGS >= Math.max(Balance.MOOD_FRIENDS_MAX, Balance.MOOD_DISLIKED_MAX), "every name that counts is sent");
	}

	// ---- the Village page ----------------------------------------------------------------------------

	@Test void theVillageSaysItsAverageAndItsMostCommonComplaint() {
		VillageMood v = village(62, MoodKind.NO_HOME, 3);
		assertEquals("Mood 62 (Happy)", MoodLines.village(v).orElseThrow().english());
		assertEquals("3 complain: no home", MoodLines.complaint(v).orElseThrow().english());
		assertEquals("1 complains: no home", MoodLines.complaint(village(62, MoodKind.NO_HOME, 1)).orElseThrow().english());
		assertEquals(List.of("Mood 62 (Happy)", "3 complain: no home",
				"The average of everyone in the village, and the complaint most of them share. A villager's page on People has all its reasons."),
				MoodLines.villageTip(v).stream().map(Text::english).toList());
	}

	@Test void everyMinusHasItsComplaint() {
		Set<String> lines = new HashSet<>();
		MoodKind[] minus = {MoodKind.MISSED_DINNER, MoodKind.NO_HOME, MoodKind.POOR_HOUSE, MoodKind.UNPAID, MoodKind.DISLIKED_COWORKERS,
				MoodKind.FRIEND_DIED, MoodKind.FAMILY_DIED};
		for (MoodKind k : minus) lines.add(MoodLines.complaint(village(30, k, 2)).orElseThrow().english());
		assertEquals(Set.of("2 complain: no dinner", "2 complain: no home", "2 complain: poor House", "2 complain: not paid", "2 complain: a coworker",
				"2 mourn a friend", "2 mourn family"), lines);
		assertEquals("1 mourns a friend", MoodLines.complaint(village(30, MoodKind.FRIEND_DIED, 1)).orElseThrow().english());
		assertEquals("1 mourns family", MoodLines.complaint(village(30, MoodKind.FAMILY_DIED, 1)).orElseThrow().english());
	}

	@Test void withNobodyTheVillagePageSaysNothing() {
		assertEquals(Optional.empty(), MoodLines.village(VillageMood.NONE));
		assertEquals(Optional.empty(), MoodLines.complaint(VillageMood.NONE));
	}

	@Test void withNoComplaintOnlyTheTooltipSaysSo() {
		VillageMood v = new VillageMood(OptionalInt.of(85), Optional.empty());
		assertEquals("Mood 85 (Joyful)", MoodLines.village(v).orElseThrow().english());
		assertEquals(Optional.empty(), MoodLines.complaint(v));
		assertEquals("Nobody complains", MoodLines.villageTip(v).get(1).english());
	}

	/** Nothing in the book is cut off: beside the word Today, on a line of its own, or sharing the heading with the appeal's score. */
	@Test void everyVillageLineFitsWhereItIsWritten() {
		int beside = HeartBook.PAGE_W - BookFont.width(HeartTexts.english("book.today")) - AppealLines.GAP;
		for (int score = 0; score <= Balance.MOOD_MAX; score++) {
			VillageMood v = new VillageMood(OptionalInt.of(score), Optional.empty());
			assertTrue(width(MoodLines.village(v).orElseThrow()) <= beside, "mood " + score);
			for (int appeal = AppealView.NOT_SCORED; appeal <= 100; appeal++) {
				MoodLines.Shared s = MoodLines.shared(new AppealView(appeal, 0, 0, 0, 0), v, MoodLinesTest::width, beside);
				assertTrue(width(s.appeal()) + AppealLines.GAP + width(s.mood()) <= beside, s.appeal().english() + " " + s.mood().english());
				assertTrue(s.appeal().english().startsWith("Appeal"), s.appeal().english());
				if (score < 100 || appeal < 100) assertEquals("Mood " + score, s.mood().english());
			}
		}
		MoodLines.Shared most = MoodLines.shared(new AppealView(100, 100, 100, 100, 100), new VillageMood(OptionalInt.of(100), Optional.empty()),
				MoodLinesTest::width, beside);
		assertEquals("Appeal 100", most.appeal().english());
		assertEquals(MoodBand.JOYFUL.displayName(), most.mood().english(), "the two longest numbers: the mood's word instead");
		for (MoodKind k : MoodKind.values()) {
			for (int n : new int[] {1, 9, 100, 888}) {
				Optional<Text> c = MoodLines.complaint(village(30, k, n));
				if (c.isPresent()) assertTrue(width(c.get()) <= HeartBook.PAGE_W, c.get().english());
			}
		}
	}
}
