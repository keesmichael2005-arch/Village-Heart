package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.AppealHint;
import dev.villageheart.core.appeal.AppealPart;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.appeal.OutdoorFacts;
import dev.villageheart.core.heart.VillageFacts.BuildingFact;
import dev.villageheart.core.stock.StorageAlert;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** #134: what the Heart snapshot says about appeal: each House's score and hint, and the village's score with its parts. */
class HeartSnapshotAppealTest {
	/** 14 floor, 8 of it lit, 3 beds, no decoration, 1 window: light 14.3, space 2.1, decoration 0, windows 12.5. */
	private static final HouseFacts BARE = new HouseFacts(14, 8, 3, 0, 1);
	/** Light 25, space 25, decoration 20.1, windows 25: 95. */
	private static final HouseFacts FINE = new HouseFacts(24, 24, 2, 10, 3);
	/** 2 of 4 buildings on a road; half the road cells and a quarter of the ground lit; 14 flowers and trees. */
	private static final OutdoorFacts OUTDOOR = new OutdoorFacts(4, 2, 40, 20, 100, 25, 14);

	private static HeartLocation at(int x) { return new HeartLocation("minecraft:overworld", x, 64, 0); }

	private static BuildingFact house(int x, RowStatus status, Optional<HouseFacts> facts) {
		return new BuildingFact("house", x, 64, 0, status, List.of(), DetailKind.HOMES, 1, 0, facts);
	}

	private static VillageFacts village(AppealBook book, BuildingFact... buildings) {
		return HeartSnapshotBuilderTest.facts(List.of(), List.of(buildings), HeartSnapshotBuilderTest.stock(StorageAlert.OK, 0), 1, 0, List.of())
				.withAppeal(book);
	}

	private static BuildingRow only(BuildingFact b) {
		return HeartSnapshotBuilder.build(village(AppealBook.EMPTY, b), Rank.RESIDENT).buildings().get(0);
	}

	@Test void aScoredHouseHasItsScoreAndTheHintOfItsWorstPart() {
		assertEquals(Optional.of(new AppealRow(29, Optional.of(new AppealHint(AppealPart.DECOR, 0, 0)))), only(house(1, RowStatus.VALID, Optional.of(BARE))).appeal());
		assertEquals(Optional.of(new AppealRow(95, Optional.of(new AppealHint(AppealPart.DECOR, 10, 0)))), only(house(1, RowStatus.VALID, Optional.of(FINE))).appeal());
	}

	@Test void aHouseWithNoFactsIsNotScored() {
		assertEquals(Optional.empty(), only(house(1, RowStatus.VALID, Optional.empty())).appeal());
	}

	@Test void anInvalidHouseHasNoScoreEvenWithOldFacts() {
		assertEquals(Optional.empty(), only(house(1, RowStatus.INVALID, Optional.of(FINE))).appeal());
	}

	@Test void aHouseThatCannotBeCheckedNowKeepsItsLastScore() {
		assertEquals(95, only(house(1, RowStatus.DEFERRED, Optional.of(FINE))).appeal().orElseThrow().score());
	}

	@Test void theVillageHasItsScoreTheHousesAverageAndTheOutdoorParts() {
		AppealBook book = AppealBook.EMPTY.withHouse(at(1), BARE).withHouse(at(2), FINE).withOutdoor(OUTDOOR);
		AppealView v = HeartSnapshotBuilder.build(village(book), Rank.OWNER).overview().appeal();
		// Houses (29 + 95) / 2 = 62; roads 50; light 50 x 0.5 + 50 x 0.25 = 37.5; flowers and trees 100 x (1 - 0.95^14) = 51.2
		assertEquals(new AppealView(56, 62, 50, 38, 51), v);
		assertEquals(book.village().orElseThrow(), v.village(), "the same number the Charts write down");
	}

	@Test void theVillageIsNotScoredBeforeTheFirstSurveyButItsHousesAre() {
		AppealView v = HeartSnapshotBuilder.build(village(AppealBook.EMPTY.withHouse(at(1), FINE)), Rank.OWNER).overview().appeal();
		assertFalse(v.scored());
		assertEquals(95, v.houses());
		assertEquals(AppealView.NONE, HeartSnapshotBuilder.build(village(AppealBook.EMPTY), Rank.OWNER).overview().appeal());
	}

	@Test void withNoHousesTheVillageStillHasItsOutdoors() {
		AppealView v = HeartSnapshotBuilder.build(village(AppealBook.EMPTY.withOutdoor(OUTDOOR)), Rank.OWNER).overview().appeal();
		assertEquals(new AppealView(18, AppealView.NOT_SCORED, 50, 38, 51), v);
	}

	@Test void everyRankSeesTheVillagesAppealAndOnlyResidentsTheHouses() {
		AppealBook book = AppealBook.EMPTY.withHouse(at(1), FINE).withOutdoor(OUTDOOR);
		VillageFacts f = village(book, house(1, RowStatus.VALID, Optional.of(FINE)));
		HeartSnapshot visitor = HeartSnapshotBuilder.build(f, Rank.VISITOR), resident = HeartSnapshotBuilder.build(f, Rank.RESIDENT);
		assertTrue(visitor.overview().appeal().scored());
		assertEquals(visitor.overview(), resident.overview());
		assertTrue(visitor.buildings().isEmpty());
	}
}
