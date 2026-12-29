package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.appeal.AppealHint;
import dev.villageheart.core.appeal.AppealPart;
import dev.villageheart.core.building.BuildingType;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** #134: the appeal lines of the Heart book: a House's page and the Village page. */
class AppealLinesTest {
	private static BuildingRow row(String type, RowStatus status, Optional<AppealRow> appeal) {
		return new BuildingRow(type, 1, 64, 0, status, List.of(), 0, DetailKind.HOMES, 1, 0, appeal);
	}

	private static List<String> house(int score, AppealPart part, int have, int need) {
		return english(AppealLines.house(row("house", RowStatus.VALID, Optional.of(new AppealRow(score, Optional.of(new AppealHint(part, have, need)))))));
	}

	private static List<String> english(List<CaravanLines.Text> texts) { return texts.stream().map(CaravanLines.Text::english).toList(); }

	@Test void aHousesPageSaysItsScoreItsBandAndWhatWouldHelpMost() {
		assertEquals(List.of("Appeal 62 (Lovely)", "Brighter floor: 6 dark spots"), house(62, AppealPart.LIGHT, 6, 0));
		assertEquals(List.of("Appeal 59 (Cosy)", "Brighter floor: 1 dark spot"), house(59, AppealPart.LIGHT, 1, 0));
		assertEquals(List.of("Appeal 39 (Plain)", "More room: 3 beds on 14 floor"), house(39, AppealPart.SPACE, 3, 14));
		assertEquals(List.of("Appeal 19 (Bleak)", "More room: 1 bed on 4 floor"), house(19, AppealPart.SPACE, 1, 4));
		assertEquals(List.of("Appeal 80 (Splendid)", "Decorate: flower pots, paintings, carpets and more"), house(80, AppealPart.DECOR, 2, 0));
		assertEquals(List.of("Appeal 40 (Cosy)", "Add windows: 1 of 3"), house(40, AppealPart.WINDOWS, 1, 3));
	}

	@Test void aHouseWithNothingToAddHasNoHint() {
		assertEquals(List.of("Appeal 100 (Splendid)"), english(AppealLines.house(row("house", RowStatus.VALID, Optional.of(new AppealRow(100, Optional.empty()))))));
	}

	@Test void aHouseNotScoredYetSaysSo() {
		for (RowStatus s : new RowStatus[] {RowStatus.VALID, RowStatus.UNCHECKED, RowStatus.DEFERRED}) {
			assertEquals(List.of("Appeal: not scored yet"), english(AppealLines.house(row("house", s, Optional.empty()))), s.name());
		}
	}

	@Test void anInvalidHouseAndEveryOtherBuildingSayNothing() {
		assertEquals(List.of(), AppealLines.house(row("house", RowStatus.INVALID, Optional.empty())));
		assertEquals(List.of(), AppealLines.house(row("house", RowStatus.INVALID, Optional.of(new AppealRow(62, Optional.empty())))));
		for (BuildingType t : BuildingType.values()) {
			if (t != BuildingType.HOUSE) assertEquals(List.of(), AppealLines.house(row(t.id(), RowStatus.VALID, Optional.empty())), t.id());
		}
	}

	@Test void theVillagePageSaysTheScoreTheHousesAverageAndTheOutdoorParts() {
		AppealView v = new AppealView(56, 62, 50, 38, 51);
		assertEquals("Appeal 56 (Cosy)", AppealLines.village(v).english());
		assertEquals(List.of("Houses' average 62", "Roads 50, light 38", "Flowers and trees 51"), english(AppealLines.villageParts(v)));
	}

	@Test void withNoHousesTheVillagePageSaysSo() {
		AppealView v = new AppealView(18, AppealView.NOT_SCORED, 50, 38, 51);
		assertEquals("Appeal 18 (Bleak)", AppealLines.village(v).english());
		assertEquals(List.of("No House scored yet", "Roads 50, light 38", "Flowers and trees 51"), english(AppealLines.villageParts(v)));
	}

	@Test void beforeTheFirstSurveyTheVillagePageSaysWhenItComes() {
		assertEquals("Appeal: not scored yet", AppealLines.village(AppealView.NONE).english());
		assertEquals(List.of("No House scored yet", "Scored at the next dawn"), english(AppealLines.villageParts(AppealView.NONE)));
		AppealView houses = new AppealView(AppealView.NOT_SCORED, 95, AppealView.NOT_SCORED, AppealView.NOT_SCORED, AppealView.NOT_SCORED);
		assertEquals(List.of("Houses' average 95", "Scored at the next dawn"), english(AppealLines.villageParts(houses)));
	}

	@Test void theTooltipNamesTheSharesOfTheRules() {
		assertEquals("Out of 100: 60% the average of its Houses, 40% its outdoors (roads that join buildings, light, and flowers and trees by the roads).",
				AppealLines.villageTip().english());
	}

	/** Nothing in the book is cut off: every village line fits the page whole; beside "Today" the longest form that fits is written. */
	@Test void everyVillageLineFitsThePage() {
		for (AppealView v : new AppealView[] {AppealView.NONE, new AppealView(100, 100, 100, 100, 100), new AppealView(88, AppealView.NOT_SCORED, 88, 88, 88)}) {
			assertTrue(width(AppealLines.village(v)) <= HeartBook.PAGE_W, AppealLines.village(v).english());
			for (CaravanLines.Text t : AppealLines.villageParts(v)) assertTrue(width(t) <= HeartBook.PAGE_W, t.english());
		}
		int room = HeartBook.PAGE_W - BookFont.width(HeartTexts.english("book.today")) - AppealLines.GAP;
		assertEquals("Appeal 56 (Cosy)", beside(new AppealView(56, 62, 50, 38, 51), room));
		assertEquals("Appeal 100", beside(new AppealView(100, 100, 100, 100, 100), room));
		assertEquals("Appeal: -", beside(AppealView.NONE, room));
	}

	private static String beside(AppealView v, int room) {
		CaravanLines.Text t = CaravanLines.choose(AppealLines.villageShort(v), AppealLinesTest::width, room);
		assertTrue(width(t) <= room, t.english());
		return t.english();
	}

	private static int width(CaravanLines.Text t) { return BookFont.width(t.english()); }
}
