package dev.villageheart.core.history;

import java.util.EnumMap;
import java.util.Map;
import java.util.OptionalInt;

/**
 * What the village wrote down at one dawn (#139). {@code day} is the day that had just ended, as the life stories and the death log count
 * days (day 1 is the first). A series with no value here was not recorded, which is not the same as 0. A negative value counts as none.
 *
 * @param raid  a raid ended since the row before
 * @param siege a zombie siege ended since the row before
 */
public record HistoryRow(long day, boolean raid, boolean siege, Map<Series, Integer> values) {
	public HistoryRow {
		Map<Series, Integer> kept = new EnumMap<>(Series.class);
		values.forEach((s, v) -> {
			if (v != null && v >= 0) kept.put(s, v);
		});
		values = java.util.Collections.unmodifiableMap(kept);
	}

	public OptionalInt value(Series s) {
		Integer v = values.get(s);
		return v == null ? OptionalInt.empty() : OptionalInt.of(v);
	}

	public int deaths() { return value(Series.DEATHS).orElse(0); }

	/** Whether the page marks the day on its axis: a raid, a siege or a death. */
	public boolean marked() { return raid || siege || deaths() > 0; }
}
