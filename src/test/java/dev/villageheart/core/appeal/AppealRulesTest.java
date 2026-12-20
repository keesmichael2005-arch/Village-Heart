package dev.villageheart.core.appeal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Village appeal (#134): the four House parts, the outdoor parts, the 60/40 mix, the bands and the hint. Every number is in {@link Balance}. */
class AppealRulesTest {
	private static final double EPS = 1e-9;

	private static HouseFacts facts(int floor, int lit, int beds, int decor, int windows) {
		return new HouseFacts(floor, lit, beds, decor, windows);
	}

	@Test
	void theNumbersAreKees() {
		assertEquals(25, Balance.APPEAL_PART_POINTS);
		assertEquals(8, Balance.APPEAL_LIT_LEVEL);
		assertEquals(4, Balance.APPEAL_SPACE_NONE_PER_BED);
		assertEquals(12, Balance.APPEAL_SPACE_FULL_PER_BED);
		assertEquals(0.85, Balance.APPEAL_DECOR_FALLOFF, EPS);
		assertEquals(2, Balance.APPEAL_WINDOWS_MIN);
		assertEquals(8, Balance.APPEAL_FLOOR_PER_WINDOW);
		assertEquals(0.6, Balance.APPEAL_HOUSES_SHARE, EPS);
		assertEquals(4, Balance.APPEAL_GREENERY_REACH);
	}

	@Test
	void lightIsTheShareOfLitFloor() {
		assertEquals(25.0, AppealRules.house(facts(20, 20, 1, 0, 0)).light(), EPS);
		assertEquals(12.5, AppealRules.house(facts(20, 10, 1, 0, 0)).light(), EPS);
		assertEquals(0.0, AppealRules.house(facts(20, 0, 1, 0, 0)).light(), EPS);
		assertEquals(0.0, AppealRules.house(facts(0, 0, 1, 0, 0)).light(), EPS, "no floor: no light points");
	}

	@Test
	void spaceIsFloorPerBedFromFourToTwelve() {
		assertEquals(0.0, AppealRules.house(facts(4, 0, 1, 0, 0)).space(), EPS);
		assertEquals(0.0, AppealRules.house(facts(3, 0, 1, 0, 0)).space(), EPS);
		assertEquals(12.5, AppealRules.house(facts(8, 0, 1, 0, 0)).space(), EPS);
		assertEquals(25.0, AppealRules.house(facts(12, 0, 1, 0, 0)).space(), EPS);
		assertEquals(25.0, AppealRules.house(facts(40, 0, 1, 0, 0)).space(), EPS);
		assertEquals(25.0 * (14 / 3.0 - 4) / 8, AppealRules.house(facts(14, 0, 3, 0, 0)).space(), EPS, "3 beds on 14 floor");
		assertEquals(25.0, AppealRules.house(facts(24, 0, 2, 0, 0)).space(), EPS);
	}

	@Test
	void decorationGivesLessAndLessPerItem() {
		assertEquals(0.0, AppealRules.house(facts(10, 0, 1, 0, 0)).decor(), EPS);
		assertEquals(4, Math.round(AppealRules.house(facts(10, 0, 1, 1, 0)).decor()), "one item about 4");
		assertEquals(14, Math.round(AppealRules.house(facts(10, 0, 1, 5, 0)).decor()), "five about 14");
		assertEquals(20, Math.round(AppealRules.house(facts(10, 0, 1, 10, 0)).decor()), "ten about 20");
		assertEquals(24, Math.round(AppealRules.house(facts(10, 0, 1, 20, 0)).decor()), "twenty about 24");
		double forty = AppealRules.house(facts(10, 0, 1, 40, 0)).decor();
		assertTrue(forty < 25.0 && forty > AppealRules.house(facts(10, 0, 1, 20, 0)).decor(), "never past the cap: " + forty);
	}

	@Test
	void windowsAreFullAtTwoOrOneInEightFloor() {
		assertEquals(2, AppealRules.windowsNeeded(12));
		assertEquals(2, AppealRules.windowsNeeded(16));
		assertEquals(3, AppealRules.windowsNeeded(17));
		assertEquals(5, AppealRules.windowsNeeded(40));
		assertEquals(0.0, AppealRules.house(facts(12, 0, 1, 0, 0)).windows(), EPS);
		assertEquals(12.5, AppealRules.house(facts(12, 0, 1, 0, 1)).windows(), EPS);
		assertEquals(25.0, AppealRules.house(facts(12, 0, 1, 0, 2)).windows(), EPS);
		assertEquals(15.0, AppealRules.house(facts(40, 0, 1, 0, 3)).windows(), EPS);
		assertEquals(25.0, AppealRules.house(facts(40, 0, 1, 0, 30)).windows(), EPS, "more glass than needed: still 25");
	}

	@Test
	void theHouseScoreIsTheFourPartsAddedUp() {
		HouseScore s = AppealRules.house(facts(20, 20, 1, 0, 0));
		assertEquals(50, s.total(), "a lit, roomy, bare House");
		assertEquals(AppealBand.COSY, s.band());
		HouseScore best = AppealRules.house(facts(24, 24, 1, 60, 6));
		assertEquals(100, best.total());
		assertEquals(AppealBand.SPLENDID, best.band());
		assertEquals(0, AppealRules.house(facts(4, 0, 1, 0, 0)).total());
		assertEquals(s.light(), s.part(AppealPart.LIGHT), EPS);
		assertEquals(s.space(), s.part(AppealPart.SPACE), EPS);
		assertEquals(s.decor(), s.part(AppealPart.DECOR), EPS);
		assertEquals(s.windows(), s.part(AppealPart.WINDOWS), EPS);
	}

	@Test
	void bands() {
		assertEquals(AppealBand.BLEAK, AppealBand.of(0));
		assertEquals(AppealBand.BLEAK, AppealBand.of(19));
		assertEquals(AppealBand.PLAIN, AppealBand.of(20));
		assertEquals(AppealBand.PLAIN, AppealBand.of(39));
		assertEquals(AppealBand.COSY, AppealBand.of(40));
		assertEquals(AppealBand.COSY, AppealBand.of(59));
		assertEquals(AppealBand.LOVELY, AppealBand.of(60));
		assertEquals(AppealBand.LOVELY, AppealBand.of(79));
		assertEquals(AppealBand.SPLENDID, AppealBand.of(80));
		assertEquals(AppealBand.SPLENDID, AppealBand.of(100));
		assertEquals("Cosy", AppealBand.COSY.displayName());
	}

	@Test
	void theHintNamesThePartMissingTheMostPointsWithItsNumbers() {
		// light misses 7.5, decor misses 25 * 0.85^3 = 15.4
		AppealHint decor = AppealRules.hint(facts(20, 14, 1, 3, 2)).orElseThrow();
		assertEquals(AppealPart.DECOR, decor.part());
		assertEquals(3, decor.have());
		// all lit, decorated and glazed, but 3 beds on 14 floor
		AppealHint space = AppealRules.hint(facts(14, 14, 3, 40, 2)).orElseThrow();
		assertEquals(AppealPart.SPACE, space.part());
		assertEquals(3, space.have(), "beds");
		assertEquals(14, space.need(), "floor");
		AppealHint dark = AppealRules.hint(facts(20, 14, 1, 40, 3)).orElseThrow();
		assertEquals(AppealPart.LIGHT, dark.part());
		assertEquals(6, dark.have(), "dark spots");
		AppealHint glass = AppealRules.hint(facts(40, 40, 1, 40, 1)).orElseThrow();
		assertEquals(AppealPart.WINDOWS, glass.part());
		assertEquals(1, glass.have());
		assertEquals(5, glass.need());
		assertFalse(AppealRules.hint(facts(20, 20, 1, 40, 3)).isPresent(), "nothing misses a whole point: no hint");
	}

	@Test
	void aTieGoesToTheFirstPart() {
		// light misses 12.5 (8 of 16 dark), windows miss 12.5 (1 of 2)
		assertEquals(AppealPart.LIGHT, AppealRules.hint(facts(16, 8, 1, 60, 1)).orElseThrow().part());
	}

	@Test
	void outdoorsIsThreeEqualThirds() {
		OutdoorScore o = AppealRules.outdoor(new OutdoorFacts(4, 2, 100, 50, 400, 100, 0));
		assertEquals(50.0, o.roads(), EPS);
		assertEquals(25.0 + 12.5, o.light(), EPS, "half lit roads, half any light on the ground");
		assertEquals(0.0, o.greenery(), EPS);
		assertEquals((50.0 + 37.5) / 3, o.value(), EPS);
		assertEquals(29, o.total());
	}

	@Test
	void outdoorsWithNothingIsZero() {
		OutdoorScore o = AppealRules.outdoor(OutdoorFacts.NONE);
		assertEquals(0.0, o.value(), EPS);
		assertEquals(0.0, AppealRules.outdoor(new OutdoorFacts(1, 0, 0, 0, 0, 0, 0)).roads(), EPS, "one building links to nothing");
	}

	@Test
	void greeneryGivesLessAndLessPerOne() {
		double one = AppealRules.outdoor(new OutdoorFacts(0, 0, 0, 0, 0, 0, 1)).greenery();
		double ten = AppealRules.outdoor(new OutdoorFacts(0, 0, 0, 0, 0, 0, 10)).greenery();
		double hundred = AppealRules.outdoor(new OutdoorFacts(0, 0, 0, 0, 0, 0, 100)).greenery();
		assertEquals(100.0 * (1 - Balance.APPEAL_GREENERY_FALLOFF), one, EPS);
		assertTrue(one < ten && ten < hundred && hundred < 100.0, one + " " + ten + " " + hundred);
		assertTrue((ten - one) / 9 > (hundred - ten) / 90, "the curve flattens");
	}

	@Test
	void theVillageIsSixtyPercentHousesAndFortyOutdoors() {
		assertEquals(42, AppealRules.village(50.0, (50.0 + 37.5) / 3), "0.6 * 50 + 0.4 * 29.17 = 41.7");
		assertEquals(40, AppealRules.village(0.0, 100.0), "no House: the Houses part is 0");
		assertEquals(60, AppealRules.village(100.0, 0.0));
		assertEquals(100, AppealRules.village(100.0, 100.0));
	}

	@Test
	void theBookAveragesItsHousesAndWaitsForTheOutdoors() {
		HeartLocation a = new HeartLocation("minecraft:overworld", 1, 64, 1);
		HeartLocation b = new HeartLocation("minecraft:overworld", 9, 64, 1);
		AppealBook book = AppealBook.EMPTY.withHouse(a, facts(20, 20, 1, 0, 0)).withHouse(b, facts(24, 24, 1, 60, 6));
		assertEquals(75.0, book.housesAverage(), EPS);
		assertTrue(book.village().isEmpty(), "not scored yet: the outdoors waits for the dawn");
		AppealBook scored = book.withOutdoor(new OutdoorFacts(4, 2, 100, 50, 400, 100, 0));
		assertEquals(Math.round(0.6 * 75.0 + 0.4 * (87.5 / 3)), scored.village().getAsInt());
		assertEquals(0.0, AppealBook.EMPTY.housesAverage(), EPS);
		assertEquals(1, scored.withoutHouse(a).houses().size());
		assertTrue(scored.house(b).isPresent());
		assertTrue(scored.withoutHouse(b).house(b).isEmpty(), "an invalid House has no score");
		assertEquals(book, book.withHouse(a, facts(20, 20, 1, 0, 0)), "the same facts change nothing");
		assertEquals(List.of(a, b), scored.sortedHouses(), "saved in marker order");
	}

	@Test
	void factsAreKeptInRange() {
		HouseFacts f = new HouseFacts(-3, 9, -1, -2, -5);
		assertEquals(new HouseFacts(0, 0, 0, 0, 0), f);
		assertEquals(5, new HouseFacts(5, 9, 1, 0, 0).litFloor(), "never more lit than floor");
		OutdoorFacts o = new OutdoorFacts(2, 5, 3, 9, 4, 8, -1);
		assertEquals(2, o.linked());
		assertEquals(3, o.litRoadCells());
		assertEquals(4, o.litGroundCells());
		assertEquals(0, o.greenery());
	}
}
