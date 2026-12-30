package dev.villageheart.core.history;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.market.TripResult;
import dev.villageheart.core.people.People;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** #139: what a dawn writes into the village's history. */
class HistoryRulesTest {
	private static final UUID MA = new UUID(1, 1), PA = new UUID(1, 2);
	private static final People PARENTS = People.EMPTY.start(1).see(MA, "Ma", 1, true).see(PA, "Pa", 1, true);

	private static HistoryRules.Dawn dawn(long day, People people, long deaths, TripResult trip, int raid, int siege) {
		return new HistoryRules.Dawn(day, 9, 4, 2, 35, 120, 6, people, deaths, Optional.ofNullable(trip), raid, siege, OptionalInt.of(61), OptionalInt.of(54));
	}

	private static HistoryRules.Dawn quiet(long day) { return dawn(day, PARENTS, 0, null, -1, -1); }

	private static TripResult trip(long n, int emeralds, int rewards) {
		return new TripResult(n, 10, emeralds, List.of(), 0, false, true, List.of(), rewards, 0, 0);
	}

	private static HistoryRow last(VillageHistory h) { return h.rows().get(h.rows().size() - 1); }

	private static People born(People p, int id, long day) { return p.born(new UUID(2, id), "Kid" + id, List.of(MA, PA), day); }

	@Test void aDawnWritesTheVillagesNumbers() {
		HistoryRow r = last(HistoryRules.record(VillageHistory.EMPTY, quiet(5)));
		assertEquals(5, r.day());
		assertEquals(9, r.value(Series.POPULATION).orElseThrow());
		assertEquals(4, r.value(Series.WORKERS).orElseThrow());
		assertEquals(2, r.value(Series.BABIES).orElseThrow());
		assertEquals(35, r.value(Series.FOOD_DAYS).orElseThrow());
		assertEquals(120, r.value(Series.TREASURY).orElseThrow());
		assertEquals(6, r.value(Series.WAGES).orElseThrow());
		assertEquals(61, r.value(Series.APPEAL).orElseThrow());
		assertEquals(54, r.value(Series.MOOD).orElseThrow());
		assertEquals(0, r.value(Series.BIRTHS).orElseThrow());
		assertFalse(r.marked());
	}

	@Test void nobodyToFeedAndNoHousesAreNotRecorded() {
		HistoryRow r = last(HistoryRules.record(VillageHistory.EMPTY,
				new HistoryRules.Dawn(5, 0, 0, 0, -1, 0, 0, People.EMPTY, 0, Optional.empty(), -1, -1, OptionalInt.empty(), OptionalInt.empty())));
		assertTrue(r.value(Series.FOOD_DAYS).isEmpty());
		assertTrue(r.value(Series.APPEAL).isEmpty());
		assertTrue(r.value(Series.MOOD).isEmpty());
		assertEquals(0, r.value(Series.POPULATION).orElseThrow(), "nobody is a number");
	}

	/** An old save's first dawn: its 12 deaths, its last trip and its last raid did not happen that day. */
	@Test void theFirstRowDoesNotCountThePast() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, dawn(40, PARENTS, 12, trip(7, 50, 3), 30, 31));
		assertTrue(last(h).value(Series.DEATHS).isEmpty(), "not recorded, not 12 and not 0");
		assertTrue(last(h).value(Series.CARAVAN).isEmpty());
		assertFalse(last(h).marked());
		h = HistoryRules.record(h, dawn(41, PARENTS, 13, trip(7, 50, 3), 30, 31));
		assertEquals(1, last(h).value(Series.DEATHS).orElseThrow());
		assertEquals(0, last(h).value(Series.CARAVAN).orElseThrow(), "trip 7 was before the history");
		assertFalse(last(h).raid() || last(h).siege());
	}

	@Test void aTripIsCountedOnce() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, quiet(1));
		h = HistoryRules.record(h, dawn(2, PARENTS, 0, trip(1, 20, 5), -1, -1));
		assertEquals(25, last(h).value(Series.CARAVAN).orElseThrow(), "sales and contract rewards");
		h = HistoryRules.record(h, dawn(3, PARENTS, 0, trip(1, 20, 5), -1, -1));
		assertEquals(0, last(h).value(Series.CARAVAN).orElseThrow());
		h = HistoryRules.record(h, dawn(4, PARENTS, 0, trip(2, 20, 5), -1, -1));
		assertEquals(25, last(h).value(Series.CARAVAN).orElseThrow(), "the next trip counts, though it brought the same");
	}

	@Test void raidsSiegesAndDeathsMarkTheirDayOnly() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, quiet(1));
		h = HistoryRules.record(h, dawn(2, PARENTS, 2, null, 0, -1));
		assertTrue(last(h).raid(), "a raid that ended on game day 0");
		assertFalse(last(h).siege());
		assertEquals(2, last(h).deaths());
		h = HistoryRules.record(h, dawn(3, PARENTS, 2, null, 0, 2));
		assertFalse(last(h).raid());
		assertTrue(last(h).siege());
		h = HistoryRules.record(h, dawn(4, PARENTS, 2, null, 0, 2));
		assertFalse(last(h).marked());
	}

	@Test void birthsAndSettlersCountOnTheDayTheyCame() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, quiet(4));
		People p = born(born(PARENTS, 1, 5), 2, 5).see(new UUID(3, 1), "New", 5, false);
		h = HistoryRules.record(h, dawn(5, p, 0, null, -1, -1));
		assertEquals(2, last(h).value(Series.BIRTHS).orElseThrow());
		assertEquals(1, last(h).value(Series.SETTLERS).orElseThrow());
		h = HistoryRules.record(h, dawn(6, p, 0, null, -1, -1));
		assertEquals(0, last(h).value(Series.BIRTHS).orElseThrow());
		assertEquals(0, last(h).value(Series.SETTLERS).orElseThrow());
	}

	@Test void aBirthCountsThoughTheChildDied() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, quiet(4));
		People p = born(PARENTS, 1, 5).died(new UUID(2, 1), "", "minecraft:zombie", 5);
		h = HistoryRules.record(h, dawn(5, p, 1, null, -1, -1));
		assertEquals(1, last(h).value(Series.BIRTHS).orElseThrow());
		assertEquals(1, last(h).deaths());
	}

	/** The Heart was unloaded on days 5 to 7: no rows, and what happened then lands on the next row. */
	@Test void skippedDaysAddUpInTheNextRow() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, quiet(4));
		People p = born(born(PARENTS, 1, 6), 2, 8);
		h = HistoryRules.record(h, dawn(8, p, 3, null, -1, -1));
		assertEquals(List.of(4L, 8L), h.rows().stream().map(HistoryRow::day).toList());
		assertEquals(2, last(h).value(Series.BIRTHS).orElseThrow());
		assertEquals(3, last(h).deaths());
	}

	/** {@code /time set day} turns the day back: rows are kept as they came, and a repeated day counts nobody twice. */
	@Test void aClockSetBackLosesNothingAndCountsNobodyTwice() {
		VillageHistory h = HistoryRules.record(VillageHistory.EMPTY, quiet(4));
		People p = born(PARENTS, 1, 5);
		h = HistoryRules.record(h, dawn(5, p, 0, null, -1, -1));
		h = HistoryRules.record(h, dawn(6, p, 0, null, -1, -1));
		h = HistoryRules.record(h, dawn(5, p, 0, null, -1, -1));
		assertEquals(List.of(4L, 5L, 6L, 5L), h.rows().stream().map(HistoryRow::day).toList());
		assertEquals(0, last(h).value(Series.BIRTHS).orElseThrow(), "the child of day 5 was counted already");
		h = HistoryRules.record(h, dawn(6, born(p, 2, 6), 0, null, -1, -1));
		assertEquals(1, last(h).value(Series.BIRTHS).orElseThrow(), "a new child on the repeated day counts");
	}

	@Test void onlyTheLastDaysAreKept() {
		assertEquals(120, Balance.HISTORY_DAYS);
		VillageHistory h = VillageHistory.EMPTY;
		for (int d = 1; d <= 125; d++) h = HistoryRules.record(h, quiet(d));
		assertEquals(120, h.rows().size());
		assertEquals(6, h.rows().get(0).day());
		assertEquals(125, last(h).day());
	}
}
