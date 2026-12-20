package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** #148: a scroll area of the Heart book stops only at the top of a row, so its first row always starts at the area's top. */
class ScrollStopsTest {
	/** The Market's contracts column in the trade_contracts shot: a heading, three town contracts, a heading, two posted ones; 67 px high. */
	private static final int[] CONTRACTS = {11, 28, 28, 28, 11, 18, 18};
	private static final int COLUMN_H = 67;

	@Test
	void theEndOfTheContractsColumnIsTheTopOfARow() {
		ScrollStops s = ScrollStops.rows(COLUMN_H, CONTRACTS);
		assertArrayEquals(new int[] {0, 11, 39, 67, 95, 106, 124}, s.tops());
		int content = 142;
		// the old end, content less the column (75), was 8 px into the third contract: that contract was hidden, a hole above "You ask"
		assertTrue(s.max() >= content - COLUMN_H, "the last row shows whole: " + s.max());
		assertEquals(95, s.max(), "the end starts at the \"You ask\" heading");
		assertEquals(95, s.snap(Integer.MAX_VALUE));
		assertEquals(67, s.snap(75), "an offset inside a row moves up to that row's top");
	}

	@Test
	void everyOffsetSnapsToARowTop() {
		ScrollStops s = ScrollStops.rows(COLUMN_H, CONTRACTS);
		List<Integer> tops = java.util.Arrays.stream(s.tops()).boxed().toList();
		for (int o = -20; o < 200; o++) assertTrue(tops.contains(s.snap(o)), "offset " + o + " snapped to " + s.snap(o));
		assertEquals(0, s.snap(-5));
		assertEquals(39, s.snap(66));
	}

	@Test
	void theWheelMovesOneRowANotchAndStopsAtTheEnds() {
		ScrollStops s = ScrollStops.uniform(30, 5, 12); // rows at 0, 12, 24, 36, 48; 60 high in 30
		assertEquals(36, s.max(), "the first top from which the rest (36..60) fits in 30");
		assertEquals(12, s.step(0, 1));
		assertEquals(36, s.step(0, 3));
		assertEquals(36, s.step(0, 9), "not past the end");
		assertEquals(0, s.step(24, -5), "not past the top");
		assertEquals(24, s.step(30, 0), "a step of none still snaps");
		assertEquals(12, s.step(30, -1), "from inside a row: its top, then one up");
	}

	@Test
	void contentThatFitsDoesNotScroll() {
		ScrollStops s = ScrollStops.uniform(100, 3, 12);
		assertEquals(0, s.max());
		assertEquals(0, s.snap(40));
		assertEquals(0, s.step(0, 2));
		assertEquals(0, ScrollStops.rows(50).max(), "an empty list");
	}

	@Test
	void showingARowMovesTheLeastThatShowsItWhole() {
		ScrollStops s = ScrollStops.uniform(30, 10, 12); // 120 high in 30: max 96
		assertEquals(96, s.max());
		// below the area: the least stop from which its bottom fits (row 60..72: from 48, rows 48..78 fit 30? no: 72 - 30 = 42, up to 48)
		int o = s.show(0, 60, 12);
		assertEquals(48, o);
		assertTrue(60 >= o && 72 <= o + 30, "row 5 whole from " + o);
		// above the area: up to its top
		assertEquals(12, s.show(96, 12, 12));
		// already whole: no move
		assertEquals(24, s.show(24, 36, 12));
		// rows of different heights: the guide's chapters and wrapped tasks
		ScrollStops g = ScrollStops.rows(40, 13, 11, 20, 11, 13, 11, 20);
		for (int top : new int[] {0, 13, 24, 44, 55, 68, 79}) {
			int h = top == 24 || top == 79 ? 20 : top == 0 || top == 55 ? 13 : 11;
			for (int from : g.tops()) {
				int at = g.show(from, top, h);
				assertTrue(top >= at && top + h <= at + 40, "row at " + top + " shown whole from " + from + ": offset " + at);
				assertEquals(at, g.snap(at), "a stop");
			}
		}
	}

	@Test
	void aLastRowTallerThanTheAreaShowsFromItsTop() {
		ScrollStops s = ScrollStops.rows(20, 12, 40);
		assertEquals(12, s.max());
		assertEquals(12, s.show(0, 12, 40));
	}

	@Test
	void aPageOfLinesStopsOnlyWhereNoLineIsCut() {
		// a villager page: name 0..9, job 11..20 with its XP bar 12..18, a heading 23..34 (its words 23..32, its rule 32..33), a line 34..43
		List<int[]> spans = List.of(new int[] {0, 9}, new int[] {11, 20}, new int[] {12, 18}, new int[] {23, 32}, new int[] {23, 34},
				new int[] {32, 33}, new int[] {34, 43}, new int[] {43, 52});
		ScrollStops s = ScrollStops.spans(54, 20, spans);
		assertArrayEquals(new int[] {0, 11, 23, 34, 43}, s.tops(), "not inside the job line (its bar) nor between a heading and its rule");
		assertEquals(34, s.max());
		assertEquals(11, s.step(0, 1));
		assertEquals(23, s.snap(30));
	}
}
