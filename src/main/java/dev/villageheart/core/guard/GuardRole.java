package dev.villageheart.core.guard;

import java.util.Locale;
import java.util.Optional;

/** #52: what a guard fights with. Saved by {@link #id()}; sent as an ordinal: append only. The default is SWORD. */
public enum GuardRole {
	SWORD, BOW;

	public String id() { return name().toLowerCase(Locale.ROOT); }

	public static Optional<GuardRole> byId(String id) {
		if (id == null) return Optional.empty();
		for (GuardRole r : values()) if (r.id().equals(id)) return Optional.of(r);
		return Optional.empty();
	}

	/** The choice the Role button sends next: Sword -> Bow -> Sword. */
	public GuardRole next() { return this == SWORD ? BOW : SWORD; }
}
