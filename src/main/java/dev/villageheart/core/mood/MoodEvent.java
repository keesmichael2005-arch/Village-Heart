package dev.villageheart.core.mood;

import java.util.Objects;

/** Something that happened to a villager and fades (#133). {@code day} is the day index it happened on; {@code name} the baby or the dead, "" for a raid. */
public record MoodEvent(MoodKind kind, long day, String name) {
	public MoodEvent {
		Objects.requireNonNull(kind, "kind");
		if (!kind.event()) throw new IllegalArgumentException("not an event: " + kind);
		name = name == null ? "" : name;
	}
}
