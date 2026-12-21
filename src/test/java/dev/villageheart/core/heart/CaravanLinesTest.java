package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * #155, Kees 2026-12-21 ("the market one has words cut off"): the caravan's lines on the Market are short, each designed to fit the right
 * page whole in every state, the longest numbers included; names only in the tooltips.
 */
class CaravanLinesTest {
	private static final TradeView.LastTrip NORMAL = new TradeView.LastTrip(3, 136, 6, 1, false, false, 0, 0, 0, 0);

	private static TradeView view(int phase, int daysLeft, long nextTrip, int merchants, boolean sendGuard, int guards, int used, int max, int cost,
			List<TradeView.RumourRow> rumours, TradeView.LastTrip last) {
		return new TradeView(phase, daysLeft, nextTrip, merchants, sendGuard, guards, 15, List.of(), 0, List.of(), used, max, cost, rumours, last,
				List.of(), List.of());
	}

	private static List<String> lines(TradeView tv) {
		List<String> out = new ArrayList<>();
		for (CaravanLines.Line l : CaravanLines.of(tv)) out.add(shown(l).english());
		return out;
	}

	/** The form the screen writes, at the default font's widths. */
	private static CaravanLines.Text shown(CaravanLines.Line l) {
		return CaravanLines.choose(l.forms(), t -> BookFont.width(t.english()), CaravanLines.room());
	}

	private static String tip(CaravanLines.Line l) {
		StringBuilder b = new StringBuilder();
		for (CaravanLines.Text t : l.tip()) b.append(b.length() > 0 ? " " : "").append(t.english());
		return b.toString();
	}

	@Test void eachStateHasItsShortLine() {
		assertEquals(List.of("No merchant hired", "No guard: 1 in 4 robbed", "Orders: 0/0 slots, 0e", "No trip yet", "No news this cycle"),
				lines(view(0, 0, 1, 0, true, 0, 0, 0, 0, List.of(), TradeView.LastTrip.NONE)));
		assertEquals("Waiting for prep day", lines(view(0, 0, 1, 1, true, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(0));
		assertEquals("Prep: leaves tomorrow", lines(view(1, 0, 3, 1, true, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(0));
		assertEquals("Away: home in 2 days", lines(view(2, 2, 3, 1, true, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(0));
		assertEquals("Away: home in 1 day", lines(view(2, 1, 3, 1, true, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(0));
		assertEquals("Away: home today", lines(view(2, 0, 3, 1, true, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(0));
		assertEquals("Guard off: 1 in 4 robbed", lines(view(1, 0, 3, 1, false, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(1));
		assertEquals("Guard goes with it", lines(view(1, 0, 3, 1, true, 1, 0, 27, 0, List.of(), TradeView.LastTrip.NONE)).get(1));
		assertEquals("Orders: 1/27 slots, 3e", lines(view(1, 0, 3, 1, true, 1, 1, 27, 3, List.of(), TradeView.LastTrip.NONE)).get(2));
		assertEquals("Last trip: +6e, 1 order", lines(view(1, 0, 4, 1, true, 1, 0, 27, 0, List.of(), NORMAL)).get(3));
		assertEquals("Last trip: robbed",
				lines(view(1, 0, 4, 1, true, 1, 0, 27, 0, List.of(), new TradeView.LastTrip(3, 0, 0, 0, true, false, 0, 0, 0, 0))).get(3));
		var rumours = List.of(new TradeView.RumourRow("Saltmere", "minecraft:wheat", true), new TradeView.RumourRow("Oakfield", "minecraft:iron_ingot", false),
				new TradeView.RumourRow("Saltmere", "minecraft:sand", false));
		assertEquals("News from 2 towns", lines(view(1, 0, 3, 1, true, 1, 0, 27, 0, rumours, NORMAL)).get(4));
		assertEquals("News from 1 town", lines(view(1, 0, 3, 1, true, 1, 0, 27, 0, rumours.subList(0, 1), NORMAL)).get(4));
	}

	@Test void aLongerFormGivesWayToAShorterOneWhenTheNumbersGrow() {
		assertEquals("Orders: 27/27, 9999e", lines(view(1, 0, 3, 1, true, 1, 27, 27, 9999, List.of(), NORMAL)).get(2));
		assertEquals("Orders: 999/999, 123ke", lines(view(1, 0, 3, 37, true, 1, 999, 999, 123_456, List.of(), NORMAL)).get(2));
		assertEquals("999/999 slots, 99999ke", lines(view(1, 0, 3, 37, true, 1, 999, 999, 99_999_999, List.of(), NORMAL)).get(2));
		assertEquals("Last trip: +9999e",
				lines(view(1, 0, 999, 1, true, 1, 0, 27, 0, List.of(), new TradeView.LastTrip(998, 9999, 9999, 27, false, true, 0, 0, 0, 0))).get(3));
	}

	@Test void theWholeSentenceIsInTheTooltip() {
		List<CaravanLines.Line> prep = CaravanLines.of(view(1, 0, 3, 1, false, 0, 1, 27, 3, List.of(), NORMAL));
		assertEquals("Prep day: caravan 3 leaves at the next start of work. Check its chest.", tip(prep.get(0)));
		assertEquals("Unguarded: no guard is hired, 1 trip in 4 is robbed", tip(prep.get(1)));
		assertEquals("Orders: 1 of 27 chest slots, cost 3 emeralds (fee on sales 1.5%)", tip(prep.get(2)));
		assertEquals("Last trip 3: sold 136 items for 6 emeralds; 1 order came home.", tip(prep.get(3)));
		assertEquals("No news from the other towns this cycle", tip(prep.get(4)));
		assertTrue(CaravanLines.of(view(1, 0, 3, 1, true, 1, 0, 27, 0, List.of(new TradeView.RumourRow("Saltmere", "minecraft:wheat", true)), NORMAL))
				.get(4).rumourTip(), "the screen lists the rumours in the news line's tooltip");
		var all = new TradeView.LastTrip(5, 10, 20, 2, false, true, 1, 4, 2, 16);
		assertEquals("Last trip 5: sold 10 items for 20 emeralds; 2 orders came home. 1 order left off: the treasury could not pay or the chests "
				+ "could not carry them. Contracts: 4 emeralds in rewards, 2 emeralds charged, 16 goods came in for your posted contracts.",
				tip(CaravanLines.of(view(2, 1, 6, 1, true, 1, 0, 27, 0, List.of(), all)).get(3)));
	}

	@Test void namesStayOffTheLines() {
		var rumours = List.of(new TradeView.RumourRow("Saltmere", "minecraft:wheat", true), new TradeView.RumourRow("Oakfield", "minecraft:sand", false));
		for (String line : lines(view(1, 0, 3, 1, true, 1, 0, 27, 0, rumours, NORMAL))) {
			assertFalse(line.contains("Saltmere") || line.contains("Oakfield") || line.contains("wheat") || line.contains("sand"), line);
		}
	}

	/** Every state the trade view can produce, the longest numbers included: every line fits the page whole, none ends in "…". */
	@Test void everyLineFitsThePageInEveryState() {
		int room = CaravanLines.room();
		assertEquals(126, room, "the right page is 136 px, less the icon and its gap");
		int[] days = {0, 1, 2, 3, 999};
		long[] trips = {1, 9, 99, 999};
		int[][] slots = {{0, 0}, {1, 27}, {27, 27}, {54, 54}, {999, 999}};
		int[] costs = {0, 3, 99, 9999, 99_999, 123_456, 99_999_999, Integer.MAX_VALUE};
		List<TradeView.LastTrip> lasts = new ArrayList<>();
		lasts.add(TradeView.LastTrip.NONE);
		for (long trip : trips) {
			lasts.add(new TradeView.LastTrip(trip, 0, 0, 0, true, false, 0, 0, 0, 0));
			for (int e : new int[] {0, 6, 9999, 99_999, Integer.MAX_VALUE}) {
				for (int imports : new int[] {0, 1, 27, 999}) {
					lasts.add(new TradeView.LastTrip(trip, 99_999, e, imports, false, true, 999, 9999, 9999, 99_999));
				}
			}
		}
		List<List<TradeView.RumourRow>> news = new ArrayList<>();
		news.add(List.of());
		for (int n : new int[] {1, 2, 6, 999}) {
			List<TradeView.RumourRow> r = new ArrayList<>();
			for (int i = 0; i < n; i++) r.add(new TradeView.RumourRow("Town of the Very Long Name " + i, "minecraft:waxed_weathered_cut_copper_stairs", i % 2 == 0));
			news.add(r);
		}
		int states = 0;
		for (int phase = 0; phase <= 2; phase++) for (int d : days) for (long next : trips) for (int merchants : new int[] {0, 1, 37})
			for (boolean send : new boolean[] {true, false}) for (int guards : new int[] {0, 1}) for (int[] s : slots) for (int cost : costs) {
				TradeView tv = view(phase, d, next, merchants, send, guards, s[0], s[1], cost, news.get(states % news.size()),
						lasts.get(states % lasts.size()));
				states++;
				assertEquals(CaravanLines.LINES, CaravanLines.of(tv).size());
				for (CaravanLines.Line l : CaravanLines.of(tv)) {
					String last = l.forms().get(l.forms().size() - 1).english();
					assertTrue(BookFont.width(last) <= room, "\"" + last + "\" is " + BookFont.width(last) + " px in " + room);
					String shown = shown(l).english();
					assertTrue(BookFont.width(shown) <= room, shown);
					assertFalse(shown.contains("…") || shown.contains("..."), shown);
				}
			}
		for (var last : lasts) for (var r : news) {
			for (CaravanLines.Line l : CaravanLines.of(view(2, 1, 999, 1, true, 1, 27, 27, 9999, r, last))) {
				String shown = shown(l).english();
				assertTrue(BookFont.width(shown) <= room, "\"" + shown + "\" is " + BookFont.width(shown) + " px in " + room);
			}
		}
		assertTrue(states > 1000, states + " states");
	}

	@Test void emeraldSumsStayShort() {
		assertEquals("0e", CaravanLines.emeralds(0));
		assertEquals("3e", CaravanLines.emeralds(3));
		assertEquals("9999e", CaravanLines.emeralds(9999));
		assertEquals("99999e", CaravanLines.emeralds(99_999));
		assertEquals("100ke", CaravanLines.emeralds(100_000));
		assertEquals("99999ke", CaravanLines.emeralds(99_999_999));
		assertEquals("100Me", CaravanLines.emeralds(100_000_000));
		assertEquals("99999Me", CaravanLines.emeralds(Long.MAX_VALUE));
	}

	@Test void theWidthTableIsTheDefaultFonts() {
		assertEquals(6, BookFont.width('W'));
		assertEquals(2, BookFont.width('i'));
		assertEquals(3, BookFont.width('l'));
		assertEquals(4, BookFont.width('t'));
		assertEquals(4, BookFont.width(' '));
		assertEquals(5, BookFont.width('f'));
		assertEquals(2, BookFont.width(':'));
		assertEquals(33, BookFont.width("Market"));
		assertThrows(IllegalArgumentException.class, () -> BookFont.width('…'));
	}
}
