package dev.villageheart.core.heart;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Plural;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * The caravan's state at the top of the Market's right page (#155, Kees 2026-12-21: "the market one has words cut off"): five short lines,
 * each led by a small ink icon, each designed to fit the page whole in every state the trade view can produce, the longest numbers
 * included. The whole sentence of each line is in its tooltip. Names (towns, items) never go on a line, only counts: they are in the
 * tooltip. A line may have a longer and a shorter form; the screen writes the first that fits ({@link #choose}), and the last always fits
 * (CaravanLinesTest, with the default font's widths).
 */
public final class CaravanLines {
	private CaravanLines() {}

	/** The icon is 8 pixels wide; the writing starts 2 pixels after it. */
	public static final int ICON_W = 8, TEXT_X = ICON_W + 2;
	/** How many lines there are, in every state. */
	public static final int LINES = 5;

	/** The room for a line's writing: the right page's width less the icon. */
	public static int room() { return HeartBook.PAGE_W - TEXT_X; }

	/** The icon leading a line: textures/gui/sprites/heart/{@code sprite}.png. */
	public enum Icon {
		CART, SHIELD, CHEST, SCROLL, QUILL;

		public String sprite() { return "caravan_" + name().toLowerCase(java.util.Locale.ROOT); }
	}

	/** The colour of a line's ink: the screen maps each to its own. */
	public enum Tone { INK, INK2, FAINT, GOLD, GREEN, RED, YELLOW }

	/** A Heart text: its key suffix (under gui.villageheart.heart.) and its format args. */
	public record Text(String suffix, List<String> args) {
		public Text {
			HeartTexts.key(suffix);
			args = List.copyOf(args);
		}

		public Text(String suffix, String... args) { this(suffix, List.of(args)); }

		/** The English, args filled in. */
		public String english() {
			String f = HeartTexts.english(suffix);
			StringBuilder out = new StringBuilder();
			int next = 0;
			for (int i = 0; i < f.length(); i++) {
				char c = f.charAt(i);
				if (c == '%' && i + 1 < f.length() && f.charAt(i + 1) == 's') {
					out.append(next < args.size() ? args.get(next++) : "");
					i++;
				} else if (c == '%' && i + 1 < f.length() && f.charAt(i + 1) == '%') {
					out.append('%');
					i++;
				} else {
					out.append(c);
				}
			}
			return out.toString();
		}
	}

	/**
	 * One line: its icon and tone, its forms from the longest to the shortest, and its tooltip (texts joined with a space). The rumour line's
	 * tooltip lists the rumours themselves, which name towns and items: the screen writes those ({@code rumourTip}).
	 */
	public record Line(Icon icon, Tone tone, List<Text> forms, List<Text> tip, boolean rumourTip) {
		public Line {
			if (forms.isEmpty()) throw new IllegalArgumentException("a line needs a form");
			forms = List.copyOf(forms);
			tip = List.copyOf(tip);
		}
	}

	/** The first of {@code forms} whose writing is at most {@code room} wide by {@code width}; the last (the shortest) when none is. */
	public static Text choose(List<Text> forms, ToIntFunction<Text> width, int room) {
		for (Text t : forms) if (width.applyAsInt(t) <= room) return t;
		return forms.get(forms.size() - 1);
	}

	/** The caravan's lines, top to bottom: where it is, its guard, the orders, the last trip, the news. */
	public static List<Line> of(TradeView tv) {
		List<Line> out = new ArrayList<>();
		out.add(status(tv));
		out.add(guard(tv));
		out.add(orders(tv));
		out.add(lastTrip(tv.last()));
		out.add(news(tv.rumours()));
		return out;
	}

	private static Line status(TradeView tv) {
		return switch (tv.phase()) {
			case 1 -> line(Icon.CART, Tone.GOLD, new Text("trade.line.prep"), new Text("trade.prep", Long.toString(tv.nextTrip())));
			case 2 -> {
				Text tip = new Text(HeartTexts.countSuffix("trade.away", tv.daysLeft()), Integer.toString(tv.daysLeft()));
				Text text = tv.daysLeft() <= 0 ? new Text("trade.line.away_today")
						: new Text(HeartTexts.countSuffix("trade.line.away", tv.daysLeft()), Integer.toString(tv.daysLeft()));
				yield line(Icon.CART, Tone.INK, text, tip);
			}
			default -> tv.merchants() == 0 ? line(Icon.CART, Tone.INK, new Text("trade.line.none"), new Text("trade.none"))
					: line(Icon.CART, Tone.INK, new Text("trade.line.idle"), new Text("trade.idle"));
		};
	}

	/** "1 in 4": the share of unguarded trips that are robbed. */
	static String robOdds() { return Long.toString(Math.round(1 / Balance.CARAVAN_ROB_CHANCE)); }

	private static Line guard(TradeView tv) {
		if (tv.guards() == 0) return line(Icon.SHIELD, Tone.RED, new Text("trade.line.no_guard", robOdds()), new Text("trade.no_guard"));
		if (!tv.sendGuard()) return line(Icon.SHIELD, Tone.RED, new Text("trade.line.guard_off", robOdds()), new Text("trade.guard_off"));
		return line(Icon.SHIELD, Tone.GREEN, new Text("trade.line.guard_on"), new Text("trade.guard_on"));
	}

	private static Line orders(TradeView tv) {
		String used = Integer.toString(tv.slotsUsed()), max = Integer.toString(tv.slotsMax()), cost = emeralds(tv.shoppingCost());
		String fee = (tv.feePerMille() / 10) + "." + (tv.feePerMille() % 10) + "%";
		return new Line(Icon.CHEST, Tone.INK2, List.of(new Text("trade.line.orders", used, max, cost), new Text("trade.line.orders_short", used, max, cost),
				new Text("trade.line.orders_shortest", used, max, cost)), List.of(new Text("trade.orders", used, max, Plural.emeralds(tv.shoppingCost()), fee)), false);
	}

	private static Line lastTrip(TradeView.LastTrip last) {
		if (last.trip() == 0) return line(Icon.SCROLL, Tone.INK2, new Text("trade.line.last_none"), new Text("trade.last_none"));
		String trip = Long.toString(last.trip());
		if (last.robbed()) return line(Icon.SCROLL, Tone.RED, new Text("trade.line.last_robbed"), new Text("trade.last_robbed", trip));
		String sold = Plural.count(last.itemsSold(), "item", "items");
		String orders = Plural.count(last.imports(), "order", "orders");
		List<Text> tip = new ArrayList<>();
		tip.add(new Text("trade.last_tip", trip, sold, Plural.emeralds(last.emeralds()), orders));
		if (last.dropped() > 0) tip.add(new Text("trade.last_dropped_tip", Plural.count(last.dropped(), "order", "orders")));
		if (last.contractRewards() > 0 || last.contractCharges() > 0 || last.postedItems() > 0) {
			tip.add(new Text("trade.last_contracts_tip", Plural.emeralds(last.contractRewards()), Plural.emeralds(last.contractCharges()),
					Long.toString(last.postedItems())));
		}
		String gain = "+" + emeralds(last.emeralds());
		return new Line(Icon.SCROLL, Tone.INK2, List.of(new Text("trade.line.last", gain, orders), new Text("trade.line.last_short", gain)), tip, false);
	}

	private static Line news(List<TradeView.RumourRow> rumours) {
		if (rumours.isEmpty()) return line(Icon.QUILL, Tone.FAINT, new Text("trade.line.no_news"), new Text("trade.rumour_none"));
		Set<String> towns = new HashSet<>();
		for (TradeView.RumourRow r : rumours) towns.add(r.town());
		int n = towns.size();
		return new Line(Icon.QUILL, Tone.YELLOW, List.of(new Text(HeartTexts.countSuffix("trade.line.news", n), Integer.toString(n))), List.of(), true);
	}

	private static Line line(Icon icon, Tone tone, Text text, Text tip) { return new Line(icon, tone, List.of(text), List.of(tip), false); }

	/**
	 * A sum of emeralds, short: "3e", "9999e", "99999e"; from 100,000 in thousands ("123ke") and from 100,000,000 in millions ("123Me"),
	 * so it never grows past five digits.
	 */
	public static String emeralds(long n) {
		long a = Math.abs(n);
		String sign = n < 0 ? "-" : "";
		if (a < 100_000) return sign + a + "e";
		if (a < 100_000_000) return sign + Math.min(99_999, a / 1000) + "ke";
		return sign + Math.min(99_999, a / 1_000_000) + "Me";
	}
}
