package dev.villageheart.core.history;

import java.util.List;
import java.util.OptionalInt;

/** The arithmetic of the Charts page (#139): which rows show, where a day and a value sit in a strip, and which day the mouse is on. */
public final class ChartMath {
	private ChartMath() {}

	/** The newest {@code range} rows; all of them for 0. */
	public static List<HistoryRow> window(List<HistoryRow> rows, int range) {
		return range <= 0 || rows.size() <= range ? rows : rows.subList(rows.size() - range, rows.size());
	}

	/** Where row {@code i} of {@code n} sits in a strip {@code w} wide, 0 to w - 1: the first at the left, the last at the right; a lone one in the middle. */
	public static int x(int i, int n, int w) { return n <= 1 ? (w - 1) / 2 : (int) Math.round(i * (w - 1) / (double) (n - 1)); }

	/** The row nearest to {@code px} in a strip {@code w} wide; empty outside it or with no rows. */
	public static OptionalInt rowAt(int px, int n, int w) {
		if (n <= 0 || px < 0 || px >= w) return OptionalInt.empty();
		return OptionalInt.of(n == 1 ? 0 : (int) Math.round(px * (n - 1) / (double) (w - 1)));
	}

	/** The highest value of a series in these rows, the top of its strip; empty when none of them recorded it. */
	public static OptionalInt max(List<HistoryRow> rows, Series s) {
		OptionalInt max = OptionalInt.empty();
		for (HistoryRow r : rows) {
			OptionalInt v = r.value(s);
			if (v.isPresent() && (max.isEmpty() || v.getAsInt() > max.getAsInt())) max = v;
		}
		return max;
	}

	/** How far down a strip {@code h} high a value sits: {@code max} at 0, nothing at h - 1. Every strip starts at 0, so heights compare fairly. */
	public static int y(int value, int max, int h) {
		if (max <= 0) return h - 1;
		return h - 1 - (int) Math.round(Math.min(value, max) * (double) (h - 1) / max);
	}

	/** Whether the line runs from row {@code i - 1} to row {@code i}: both recorded the series, on days that follow each other. */
	public static boolean joined(List<HistoryRow> rows, int i, Series s) {
		return i > 0 && i < rows.size() && rows.get(i).day() == rows.get(i - 1).day() + 1 && rows.get(i).value(s).isPresent()
				&& rows.get(i - 1).value(s).isPresent();
	}
}
