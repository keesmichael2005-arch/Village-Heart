package dev.villageheart.core.history;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SeriesTest {
	/** The ids are keys in players' saves and the order is the wire's: append only, never rename. */
	@Test void idsAndOrderArePinned() {
		assertEquals(List.of("population", "workers", "food_days", "treasury", "babies", "wages", "births", "deaths", "settlers", "caravan", "appeal", "mood"),
				Arrays.stream(Series.values()).map(Series::id).toList());
		for (Series s : Series.values()) assertEquals(Optional.of(s), Series.byId(s.id()));
		assertEquals(Optional.empty(), Series.byId("reputation"));
	}

	@Test void fourAreShownFirst() {
		assertEquals(List.of(Series.POPULATION, Series.WORKERS, Series.FOOD_DAYS, Series.TREASURY), Arrays.stream(Series.values()).filter(Series::shownFirst).toList());
	}

	@Test void valuesAreWrittenShort() {
		assertEquals("3.5", Series.FOOD_DAYS.format(35));
		assertEquals("0.0", Series.FOOD_DAYS.format(0));
		assertEquals("999.9", Series.FOOD_DAYS.format(9_999));
		assertEquals("999+", Series.FOOD_DAYS.format(10_000));
		assertEquals("999+", Series.FOOD_DAYS.format(Integer.MAX_VALUE));
		assertEquals("35", Series.POPULATION.format(35));
		assertEquals("99999", Series.TREASURY.format(99_999));
		assertEquals("123k", Series.TREASURY.format(123_456));
	}
}
