package dev.villageheart.client.heart;

import dev.villageheart.client.art.ModTextures;
import dev.villageheart.core.Balance;
import dev.villageheart.core.heart.HeartBook.Box;
import dev.villageheart.core.heart.HeartTexts;
import dev.villageheart.core.heart.ScrollStops;
import dev.villageheart.core.history.ChartMath;
import dev.villageheart.core.history.HistoryRow;
import dev.villageheart.core.history.Series;
import dev.villageheart.heart.net.HistoryRequestPayload;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The Charts spread of the Heart book (#139). Left: every number the village writes down at dawn, each with a tick that shows or hides its
 * chart. Right: one strip per ticked number, all on the same days, each from 0 to its own highest value (a treasury of 500 and 3 days of food
 * on one scale would flatten the food). The mouse on a strip picks a day: a line through every strip, and the left page shows that day's
 * numbers. Days with a raid, a siege or a death have a mark under the strips. The rows are asked for when the bookmark opens; they are not
 * in the Heart's snapshot. The arithmetic is core {@link ChartMath}.
 */
@Environment(EnvType.CLIENT)
final class ChartsPage {
	/** A name on the left page: two pixels and a line. All twelve show without scrolling. */
	static final int ROW_H = 11;
	/** A strip: its name and highest value on one line, the plot, a gap. Four fit on the page. */
	private static final int PLOT_H = 19, STRIP_H = HeartScreen.LINE_H + PLOT_H + 3;
	private static final int HEAD_H = HeartScreen.HEADING_H, AXIS_H = 6;
	/** Ask again when no answer came (the server drops a request over the rate limit). */
	private static final int ASK_AGAIN_TICKS = 40;

	private final HeartScreen screen;
	private final Set<Series> shown = EnumSet.noneOf(Series.class);
	/** Null until the server answered. */
	private List<HistoryRow> rows;
	private int range = Balance.HISTORY_RANGE_MIDDLE;
	private int stripScroll;
	private int askedIn;
	/** The day under the mouse this frame, as an index into {@link #window()}; -1 for none. */
	private int hovered = -1;

	ChartsPage(HeartScreen screen) {
		this.screen = screen;
		for (Series s : Series.values()) if (s.shownFirst()) shown.add(s);
	}

	// ---- the data -------------------------------------------------------------------------------

	/** The bookmark was turned to: ask for the history (what an earlier look brought stays until the answer). */
	void open() {
		askedIn = ASK_AGAIN_TICKS;
		ClientPlayNetworking.send(new HistoryRequestPayload(screen.getMenu().containerId));
	}

	void tick() {
		if (rows == null && --askedIn <= 0) open();
	}

	void accept(List<HistoryRow> history) { rows = history; }

	private List<HistoryRow> window() { return rows == null ? List.of() : ChartMath.window(rows, range); }

	private List<Series> strips() {
		List<Series> out = new ArrayList<>();
		for (Series s : Series.values()) if (shown.contains(s)) out.add(s);
		return out;
	}

	// ---- buttons and clicks -----------------------------------------------------------------------

	/** The three ranges; the one shown cannot be pressed. */
	List<PageButton> buttons() {
		List<PageButton> out = new ArrayList<>();
		int[] ranges = {Balance.HISTORY_RANGE_SHORT, Balance.HISTORY_RANGE_MIDDLE, 0};
		for (int r : ranges) {
			PageButton b = screen.button(r == 0 ? HeartScreen.t("charts.range_all") : HeartScreen.t("charts.range_short", r), x -> {
				range = r;
				screen.actionsChanged();
			});
			b.active = r != range;
			out.add(b);
		}
		return out;
	}

	/** A click on row {@code i} of the left page shows or hides that number's chart. */
	boolean toggle(int i) {
		if (i < 0 || i >= Series.values().length) return false;
		Series s = Series.values()[i];
		if (!shown.remove(s)) shown.add(s);
		return true;
	}

	void scroll(int notches) { stripScroll = stops().step(stripScroll, notches); }

	private ScrollStops stops() { return ScrollStops.uniform(stripsRect()[3], strips().size(), STRIP_H); }

	// ---- where things are ---------------------------------------------------------------------------

	/** The strips' area {x, y, w, h}: under the line with the days, above the axis and the range buttons. */
	private int[] stripsRect() {
		Box p = screen.rightPage();
		int top = p.y() + HEAD_H;
		return new int[] {p.x(), top, p.w(), p.bottom() - PageButton.H - 3 - AXIS_H - top};
	}

	private static int plotW(int[] r) { return HeartScreen.rowWidth(r); }

	// ---- drawing ------------------------------------------------------------------------------------

	void draw(GuiGraphics g, int mx, int my) {
		List<HistoryRow> days = window();
		int[] r = stripsRect();
		hovered = my >= r[1] && my < r[1] + r[3] + AXIS_H && !shown.isEmpty() ? ChartMath.rowAt(mx - r[0], days.size(), plotW(r)).orElse(-1) : -1;
		drawNames(g, days, mx, my);
		Box p = screen.rightPage();
		int group = screen.nextGroup();
		if (days.isEmpty()) {
			screen.wrap(g, HeartScreen.t(rows == null ? "charts.loading" : "charts.empty"), p.x(), p.y(), p.w(), HeartScreen.INK2, group);
			return;
		}
		if (shown.isEmpty()) {
			screen.wrap(g, HeartScreen.t("charts.pick"), p.x(), p.y(), p.w(), HeartScreen.INK2, group);
			return;
		}
		HistoryRow first = days.get(0), last = days.get(days.size() - 1);
		Component head = hovered >= 0 || days.size() == 1 ? HeartScreen.t("charts.day", (hovered >= 0 ? days.get(hovered) : last).day())
				: HeartScreen.t("charts.range", first.day(), last.day());
		screen.text(g, head, p.x(), p.y(), p.w(), hovered >= 0 ? HeartScreen.INK : HeartScreen.INK2, group);
		drawStrips(g, days, r);
		drawAxis(g, days, r);
		if (hovered >= 0 && days.get(hovered).marked()) screen.tip(g, happened(days.get(hovered)));
	}

	/** The left page: a tick, the name, and its number on the day under the mouse, else on the newest day. */
	private void drawNames(GuiGraphics g, List<HistoryRow> days, int mx, int my) {
		HistoryRow day = days.isEmpty() ? null : days.get(hovered >= 0 ? hovered : days.size() - 1);
		int[] r = screen.listRect();
		int w = HeartScreen.rowWidth(r), offset = screen.scrollAmount();
		screen.beginScroll(g, "Charts list", r, offset, false);
		int y = r[1] - offset;
		for (Series s : Series.values()) {
			if (y >= r[1] && y + ROW_H <= r[1] + r[3]) {
				screen.row(y, ROW_H);
				int group = screen.nextGroup();
				boolean on = shown.contains(s), hot = HeartScreen.inside(mx, my, r[0], y, w, ROW_H);
				if (hot) g.fill(r[0], y, r[0] + w, y + ROW_H, HeartScreen.HOVER);
				screen.icon(g, on ? ModTextures.GOAL_MET : ModTextures.GOAL_OPEN, r[0] + 1, y + 2, 8, group);
				screen.text(g, name(s), r[0] + 12, y + 2, 70, on ? HeartScreen.INK : HeartScreen.INK2, group);
				if (day != null) {
					OptionalInt v = day.value(s);
					Component number = v.isPresent() ? Component.literal(s.format(v.getAsInt())) : HeartScreen.t("charts.none");
					screen.textRight(g, number, r[0] + w - 1, y + 2, w - 84, on ? HeartScreen.INK : HeartScreen.INK2, group);
				}
				if (hot && HeartTexts.EN.containsKey(HeartTexts.PREFIX + "charts.tip." + s.id())) screen.tip(g, HeartScreen.t("charts.tip." + s.id()));
			}
			y += ROW_H;
		}
		screen.endScroll(g);
		screen.scrollbar(g, r, Series.values().length * ROW_H, offset);
	}

	private void drawStrips(GuiGraphics g, List<HistoryRow> days, int[] r) {
		List<Series> strips = strips();
		stripScroll = stops().snap(stripScroll);
		screen.beginScroll(g, "Charts strips", r, stripScroll, false);
		int y = r[1] - stripScroll;
		for (Series s : strips) {
			if (y >= r[1] && y + STRIP_H <= r[1] + r[3]) {
				screen.row(y, STRIP_H);
				drawStrip(g, days, s, r[0], y, plotW(r));
			}
			y += STRIP_H;
		}
		screen.endScroll(g);
		screen.scrollbar(g, r, strips.size() * STRIP_H, stripScroll);
	}

	private void drawStrip(GuiGraphics g, List<HistoryRow> days, Series s, int x, int y, int w) {
		int group = screen.nextGroup();
		OptionalInt max = ChartMath.max(days, s);
		int nameW = screen.text(g, name(s), x, y, w, HeartScreen.INK, group);
		Component top = max.isPresent() ? HeartScreen.t("charts.max", s.format(max.getAsInt())) : HeartScreen.t("charts.not_recorded");
		screen.textRight(g, top, x + w, y, w - nameW - 4, HeartScreen.INK2, group);
		int py = y + HeartScreen.LINE_H;
		g.fill(x, py + PLOT_H - 1, x + w, py + PLOT_H, HeartScreen.RULE);
		if (hovered >= 0) {
			int hx = x + ChartMath.x(hovered, days.size(), w);
			g.fill(hx, py, hx + 1, py + PLOT_H, HeartScreen.FAINT);
		}
		if (max.isEmpty()) return;
		int px = 0, prev = 0;
		for (int i = 0; i < days.size(); i++) {
			OptionalInt v = days.get(i).value(s);
			if (v.isEmpty()) continue;
			int cx = ChartMath.x(i, days.size(), w), cy = ChartMath.y(v.getAsInt(), max.getAsInt(), PLOT_H);
			if (ChartMath.joined(days, i, s)) line(g, x, py, px, prev, cx, cy);
			// a day on its own, few enough days to tell apart, or the day under the mouse: a dot
			boolean alone = !ChartMath.joined(days, i, s) && !ChartMath.joined(days, i + 1, s);
			if (alone || i == hovered || days.size() <= Balance.HISTORY_RANGE_SHORT) dot(g, x, py, cx, cy, w, i == hovered ? HeartScreen.RED : HeartScreen.LINK_BLUE);
			px = cx;
			prev = cy;
		}
	}

	/** An ink line from (x0, y0) to (x1, y1) in the plot at ({@code ox}, {@code oy}): one column a pixel, each reaching from the last one's height. */
	private static void line(GuiGraphics g, int ox, int oy, int x0, int y0, int x1, int y1) {
		int last = y0;
		for (int cx = x0; cx <= x1; cx++) {
			int cy = x1 == x0 ? y1 : y0 + Math.round((y1 - y0) * (cx - x0) / (float) (x1 - x0));
			int from = cy > last ? last + 1 : cy, to = cy < last ? last - 1 : cy;
			g.fill(ox + cx, oy + from, ox + cx + 1, oy + to + 1, HeartScreen.LINK_BLUE);
			last = cy;
		}
	}

	private static void dot(GuiGraphics g, int ox, int oy, int cx, int cy, int w, int colour) {
		g.fill(ox + Math.max(0, cx - 1), oy + Math.max(0, cy - 1), ox + Math.min(w, cx + 2), oy + Math.min(PLOT_H, cy + 2), colour);
	}

	/** Under the strips: red for a raid or a siege, dark for a death. */
	private void drawAxis(GuiGraphics g, List<HistoryRow> days, int[] r) {
		int y = r[1] + r[3], w = plotW(r);
		for (int i = 0; i < days.size(); i++) {
			HistoryRow d = days.get(i);
			if (!d.marked()) continue;
			int x = r[0] + Math.min(w - 2, ChartMath.x(i, days.size(), w));
			g.fill(x, y, x + 2, y + AXIS_H - 1, d.raid() || d.siege() ? HeartScreen.RED : HeartScreen.INK);
		}
	}

	/** "A raid", "A zombie siege", "2 villagers died", one under another. */
	private static Component happened(HistoryRow d) {
		List<Component> lines = new ArrayList<>();
		if (d.raid()) lines.add(HeartScreen.t("charts.raid"));
		if (d.siege()) lines.add(HeartScreen.t("charts.siege"));
		if (d.deaths() > 0) lines.add(HeartScreen.t(HeartTexts.countSuffix("charts.died", d.deaths()), d.deaths()));
		var out = Component.empty();
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) out.append("\n");
			out.append(lines.get(i));
		}
		return out;
	}

	private static Component name(Series s) { return HeartScreen.t("charts." + s.id()); }

	// ---- for tests ------------------------------------------------------------------------------------

	int recorded() { return rows == null ? -1 : rows.size(); }

	int daysShown() { return window().size(); }

	List<Series> shownSeries() { return strips(); }

	/** The day number under the mouse, or -1. */
	long hoveredDay() { return hovered < 0 || hovered >= window().size() ? -1 : window().get(hovered).day(); }

	/** Layout position of row {@code s} on the left page. */
	int[] nameCentre(Series s) {
		int[] r = screen.listRect();
		return new int[] {r[0] + 40, r[1] - screen.scrollAmount() + s.ordinal() * ROW_H + ROW_H / 2};
	}

	/** Layout position of day {@code i} of those shown, in the first strip. */
	int[] dayPoint(int i) {
		int[] r = stripsRect();
		return new int[] {r[0] + ChartMath.x(i, daysShown(), plotW(r)), r[1] + HeartScreen.LINE_H + PLOT_H / 2};
	}
}
