package dev.villageheart.core.talk;

import java.util.Locale;
import java.util.Optional;

/** What a villager talks about to a player (#162), the most pressing first. Its id is the {@code situation} of the recorded lines. */
public enum Situation {
	/** A raid or a siege is on. */
	RAID,
	/** The celebration after a won raid or a siege. */
	WON,
	/** The player walked into it. */
	SHOVED,
	/** It misses a tool, or Storage is full. */
	PROBLEM,
	HUNGRY,
	RAIN,
	/** On its way home, or out in the evening. */
	NIGHT,
	/** None of the others. */
	PASS;

	public String id() { return name().toLowerCase(Locale.ROOT); }

	public static Optional<Situation> byId(String id) {
		for (Situation s : values()) if (s.id().equals(id)) return Optional.of(s);
		return Optional.empty();
	}

	/** The highest situation that holds. */
	public static Situation of(boolean raid, boolean won, boolean shoved, boolean problem, boolean hungry, boolean rain, boolean night) {
		if (raid) return RAID;
		if (won) return WON;
		if (shoved) return SHOVED;
		if (problem) return PROBLEM;
		if (hungry) return HUNGRY;
		if (rain) return RAIN;
		return night ? NIGHT : PASS;
	}
}
