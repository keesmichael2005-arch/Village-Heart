package dev.villageheart.core.mood;

import java.util.Locale;
import java.util.Optional;

/** Why a villager is happy or not (#133). The args each one carries are in {@link MoodReason}. Saved and shown by {@link #id()}, so an id never changes. */
public enum MoodKind {
	COOKED_DINNER,
	VARIED_FOOD,
	/** The House's appeal is above 40. */
	NICE_HOUSE,
	TAVERN,
	FRIENDS,
	RAID_WON,
	NEW_BABY,
	MISSED_DINNER,
	NO_HOME,
	/** The House's appeal is below 40. */
	POOR_HOUSE,
	UNPAID,
	DISLIKED_COWORKERS,
	FRIEND_DIED,
	FAMILY_DIED;

	public String id() { return name().toLowerCase(Locale.ROOT); }

	/** True for the four that happen once and then fade: these are {@link MoodEvent}s. */
	public boolean event() {
		return switch (this) {
			case RAID_WON, NEW_BABY, FRIEND_DIED, FAMILY_DIED -> true;
			default -> false;
		};
	}

	public static Optional<MoodKind> byId(String id) {
		for (MoodKind k : values()) if (k.id().equals(id)) return Optional.of(k);
		return Optional.empty();
	}
}
