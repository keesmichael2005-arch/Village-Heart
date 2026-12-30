package dev.villageheart.core.mood;

import java.util.Optional;
import java.util.OptionalInt;

/** The village's mood (#133): the average score (empty with nobody) and what most villagers complain about. */
public record VillageMood(OptionalInt average, Optional<Complaint> complaint) {
	/** A reason with a minus that {@code villagers} villagers have. */
	public record Complaint(MoodKind kind, int villagers) {}
}
