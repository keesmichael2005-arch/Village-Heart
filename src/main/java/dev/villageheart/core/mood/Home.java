package dev.villageheart.core.mood;

import java.util.Locale;
import java.util.Optional;

/** Where a villager sleeps, as mood sees it (#133). Saved by {@link #id()}. */
public enum Home {
	/** Never looked at yet: no points either way. */
	UNKNOWN,
	/** No bed that counts as a home. */
	NONE,
	/** A bed in its own workplace (a guard's Barracks): a home, but no House with an appeal. */
	WORKPLACE,
	/** A bed in a valid House. */
	HOUSE;

	public String id() { return name().toLowerCase(Locale.ROOT); }

	public static Optional<Home> byId(String id) {
		for (Home h : values()) if (h.id().equals(id)) return Optional.of(h);
		return Optional.empty();
	}
}
