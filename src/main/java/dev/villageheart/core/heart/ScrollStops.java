package dev.villageheart.core.heart;

import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/**
 * Where a scroll area of the Heart book may stop (#148). A scroll area draws whole rows only, so an offset in the middle of a row would hide
 * that row and leave blank paper at the area's top. The offset therefore stops only at the top of a row: the first row drawn always starts at
 * the top of the area. The last stop is the first row top from which the rest of the content fits, so the last row shows whole (with blank
 * paper under it when the rows do not fill the area exactly). The mouse wheel moves one stop a notch; showing a row moves the least that
 * shows it whole.
 */
public final class ScrollStops {
	private final int[] tops;
	private final int viewH;
	private final int last;

	private ScrollStops(TreeSet<Integer> tops, int contentH, int viewH) {
		tops.add(0);
		this.tops = tops.stream().mapToInt(Integer::intValue).toArray();
		this.viewH = Math.max(0, viewH);
		int need = contentH - this.viewH;
		int i = 0;
		if (need > 0) {
			i = this.tops.length - 1; // a last row taller than the area: its top is the end
			for (int j = 0; j < this.tops.length; j++) {
				if (this.tops[j] >= need) {
					i = j;
					break;
				}
			}
		}
		this.last = i;
	}

	/** Rows of these heights, top to bottom, in an area {@code viewH} high. */
	public static ScrollStops rows(int viewH, int... heights) {
		TreeSet<Integer> tops = new TreeSet<>();
		int y = 0;
		for (int h : heights) {
			tops.add(y);
			y += Math.max(0, h);
		}
		return new ScrollStops(tops, y, viewH);
	}

	/** {@code n} rows {@code h} high each, in an area {@code viewH} high. */
	public static ScrollStops uniform(int viewH, int n, int h) {
		int[] heights = new int[Math.max(0, n)];
		Arrays.fill(heights, h);
		return rows(viewH, heights);
	}

	/**
	 * Content {@code contentH} high made of spans, each {top, bottom} from the content's top (its lines, icons and headings, drawn or not): a
	 * stop is the top of a span that no other span runs across, so no line is ever cut by the top of the area.
	 */
	public static ScrollStops spans(int contentH, int viewH, List<int[]> spans) {
		TreeSet<Integer> tops = new TreeSet<>();
		for (int[] s : spans) {
			int top = s[0];
			if (top <= 0 || top >= contentH) continue;
			boolean inside = false;
			for (int[] o : spans) {
				if (o[0] < top && top < o[1]) {
					inside = true;
					break;
				}
			}
			if (!inside) tops.add(top);
		}
		return new ScrollStops(tops, contentH, viewH);
	}

	/** The stops, top first (the first is 0). */
	public int[] tops() { return tops.clone(); }

	/** The furthest the area scrolls: the first stop from which the rest of the content fits. 0 when it all fits. */
	public int max() { return tops[last]; }

	/** {@code offset} kept in range and moved up to the stop at or above it. */
	public int snap(int offset) { return tops[index(offset)]; }

	/** The offset {@code rows} stops on from {@code offset} (down for a positive count), kept in range. */
	public int step(int offset, int rows) { return tops[Math.max(0, Math.min(last, index(offset) + rows))]; }

	/**
	 * The offset nearest {@code offset} that shows the content from {@code top}, {@code h} high, whole: up to its top when it is above the
	 * area, down the least when it is below. A row taller than the area shows from its top.
	 */
	public int show(int offset, int top, int h) {
		int o = snap(offset);
		if (top < o) o = tops[floor(top)];
		else if (top + h > o + viewH) o = Math.min(tops[ceil(top + h - viewH)], tops[floor(top)]);
		return snap(o);
	}

	/** The index of the stop at or above {@code offset}, in range. */
	private int index(int offset) { return Math.min(last, floor(Math.max(0, offset))); }

	private int floor(int y) {
		int i = 0;
		while (i + 1 < tops.length && tops[i + 1] <= y) i++;
		return i;
	}

	private int ceil(int y) {
		for (int i = 0; i < tops.length; i++) if (tops[i] >= y) return i;
		return tops.length - 1;
	}
}
