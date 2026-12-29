package dev.villageheart.core.talk;

import java.util.Locale;
import java.util.Optional;

/** A player's setting "Villagers talk" (#162). Sent to the server as its ordinal: append only. */
public enum TalkLevel {
	OFF, QUIET, NORMAL, LOTS;

	public String id() { return name().toLowerCase(Locale.ROOT); }

	/** The next one, round to the first: the setting's button. */
	public TalkLevel next() { return values()[(ordinal() + 1) % values().length]; }

	public static Optional<TalkLevel> byId(String id) {
		for (TalkLevel l : values()) if (l.id().equals(id)) return Optional.of(l);
		return Optional.empty();
	}

	/** The setting a client sent; a number that is none of them means Off. */
	public static TalkLevel byOrdinal(int ordinal) { return ordinal < 0 || ordinal >= values().length ? OFF : values()[ordinal]; }
}
