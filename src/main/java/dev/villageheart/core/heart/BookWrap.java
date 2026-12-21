package dev.villageheart.core.heart;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * How the Heart book wraps a name inside a list row (Kees, 2026-12-21: nothing in the book is cut off, a long name goes on to more lines
 * and the row grows). A row with a count (or an icon) at its right end has it on the name's first line only: the first line is narrowed by
 * that column, every later line has the whole row, right of the item's icon. Words break at spaces; a word wider than its line is split
 * between letters. Pure: the screen passes the real font's widths, the tests {@link BookFont}'s.
 */
public final class BookWrap {
	private BookWrap() {}

	/** {@code text} in lines: the first at most {@code firstW} wide, the others at most {@code restW}. Never empty. */
	public static List<String> lines(String text, int firstW, int restW, ToIntFunction<String> width) {
		List<String> out = new ArrayList<>();
		String line = "";
		int limit = firstW;
		for (String word : text.split(" ", -1)) {
			String candidate = line.isEmpty() ? word : line + " " + word;
			if (width.applyAsInt(candidate) <= limit) {
				line = candidate;
				continue;
			}
			if (!line.isEmpty()) {
				out.add(line);
				line = "";
				limit = restW;
			}
			while (word.length() > 1 && width.applyAsInt(word) > limit) {
				int cut = word.length() - 1;
				while (cut > 1 && width.applyAsInt(word.substring(0, cut)) > limit) cut--;
				out.add(word.substring(0, cut));
				word = word.substring(cut);
				limit = restW;
			}
			line = word;
		}
		out.add(line);
		return out;
	}

	/**
	 * A row's name with a column at its right end (a count, a status icon) {@code columnW} wide beside the first line: that line has
	 * {@code nameW - columnW}, every later line the whole {@code nameW}.
	 */
	public static List<String> beside(String name, int nameW, int columnW, ToIntFunction<String> width) {
		return lines(name, nameW - columnW, nameW, width);
	}
}
