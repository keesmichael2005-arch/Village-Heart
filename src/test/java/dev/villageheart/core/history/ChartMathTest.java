package dev.villageheart.core.history;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class ChartMathTest {
	private static HistoryRow row(long day, int treasury) { return new HistoryRow(day, false, false, Map.of(Series.TREASURY, treasury)); }

	@Test void theWindowIsTheNewestRows() {
		List<HistoryRow> rows = List.of(row(1, 0), row(2, 0), row(3, 0));
		assertEquals(rows.subList(1, 3), ChartMath.window(rows, 2));
		assertEquals(rows, ChartMath.window(rows, 7));
		assertEquals(rows, ChartMath.window(rows, 0), "0 is all of them");
		assertEquals(List.of(), ChartMath.window(List.of(), 7));
	}

	@Test void daysSpreadOverTheWholeStrip() {
		assertEquals(0, ChartMath.x(0, 7, 130));
		assertEquals(129, ChartMath.x(6, 7, 130));
		assertEquals(64, ChartMath.x(0, 1, 130), "a lone day in the middle");
	}

	@Test void theMouseFindsTheDayDrawnUnderIt() {
		for (int n : new int[] {1, 2, 7, 30, 120}) {
			for (int i = 0; i < n; i++) assertEquals(OptionalInt.of(i), ChartMath.rowAt(ChartMath.x(i, n, 130), n, 130), i + " of " + n);
			for (int px = 0; px < 130; px++) {
				int i = ChartMath.rowAt(px, n, 130).orElseThrow();
				assertTrue(i >= 0 && i < n, px + " of " + n);
			}
		}
		assertTrue(ChartMath.rowAt(-1, 7, 130).isEmpty());
		assertTrue(ChartMath.rowAt(130, 7, 130).isEmpty());
		assertTrue(ChartMath.rowAt(5, 0, 130).isEmpty());
	}

	@Test void aStripRunsFromNothingToItsOwnHighest() {
		assertEquals(18, ChartMath.y(0, 50, 19));
		assertEquals(0, ChartMath.y(50, 50, 19));
		assertEquals(9, ChartMath.y(25, 50, 19));
		assertEquals(18, ChartMath.y(0, 0, 19), "all zeros lie on the floor");
		assertEquals(0, ChartMath.y(Integer.MAX_VALUE, Integer.MAX_VALUE, 19));
	}

	@Test void theHighestSkipsWhatWasNotRecorded() {
		HistoryRow none = new HistoryRow(2, false, false, Map.of());
		assertEquals(OptionalInt.of(9), ChartMath.max(List.of(row(1, 4), none, row(3, 9)), Series.TREASURY));
		assertEquals(OptionalInt.empty(), ChartMath.max(List.of(none), Series.TREASURY));
		assertEquals(OptionalInt.of(0), ChartMath.max(List.of(row(1, 0)), Series.TREASURY), "a recorded 0 is a value");
	}

	@Test void theLineBreaksOverSkippedAndUnrecordedDays() {
		List<HistoryRow> rows = List.of(row(1, 4), row(2, 5), row(4, 6), new HistoryRow(5, false, false, Map.of()), row(6, 7), row(3, 7));
		assertFalse(ChartMath.joined(rows, 0, Series.TREASURY));
		assertTrue(ChartMath.joined(rows, 1, Series.TREASURY));
		assertFalse(ChartMath.joined(rows, 2, Series.TREASURY), "day 3 was not recorded");
		assertFalse(ChartMath.joined(rows, 3, Series.TREASURY));
		assertFalse(ChartMath.joined(rows, 4, Series.TREASURY));
		assertFalse(ChartMath.joined(rows, 5, Series.TREASURY), "the clock was set back");
		assertFalse(ChartMath.joined(rows, 6, Series.TREASURY));
	}
}
