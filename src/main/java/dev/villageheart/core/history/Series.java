package dev.villageheart.core.history;

import java.util.Optional;

/**
 * One number the village writes down every dawn (#139). Saved by {@link #id()}, never by ordinal, so a later series (reputation) is
 * one more constant: older rows simply have no value for it. Append only: the order is the order on the Charts page and on the wire. An id
 * never changes and is never used again for something else.
 */
public enum Series {
	POPULATION("population", true),
	WORKERS("workers", true),
	/** Tenths of a day, as the Village page counts them. */
	FOOD_DAYS("food_days", true),
	/** Emeralds after the dawn's wages. */
	TREASURY("treasury", true),
	BABIES("babies", false),
	/** The wages due at the dawn, paid or not. */
	WAGES("wages", false),
	BIRTHS("births", false),
	DEATHS("deaths", false),
	SETTLERS("settlers", false),
	/** Emeralds the caravan brought home: its sales and the rewards of contracts. */
	CARAVAN("caravan", false),
	APPEAL("appeal", false),
	/** The villagers' average mood after the dawn (#133). */
	MOOD("mood", false);

	private final String id;
	private final boolean shownFirst;

	Series(String id, boolean shownFirst) {
		this.id = id;
		this.shownFirst = shownFirst;
	}

	/** Its key in the save and at the end of its text key. */
	public String id() { return id; }

	/** Whether the Charts page shows it when it opens. */
	public boolean shownFirst() { return shownFirst; }

	public static Optional<Series> byId(String id) {
		for (Series s : values()) if (s.id.equals(id)) return Optional.of(s);
		return Optional.empty();
	}

	/** A value as the page writes it: food days with one decimal, a big number short enough for its column. */
	public String format(int value) {
		if (this == FOOD_DAYS) return value >= 10_000 ? "999+" : value / 10 + "." + value % 10;
		return value >= 100_000 ? value / 1000 + "k" : Integer.toString(value);
	}
}
