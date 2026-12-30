package dev.villageheart.core.mood;

import java.util.List;
import java.util.Optional;

/**
 * A villager's mood as others read it (#133): the score, and why. {@code reasons} are strongest first; they are what moves the score at the
 * next dawn, so a death shows at once and the score follows.
 */
public record Mood(int score, List<MoodReason> reasons) {
	public Mood { reasons = List.copyOf(reasons); }

	public MoodBand band() { return MoodBand.of(score); }

	/** The reason with the most points either way. */
	public Optional<MoodReason> strongest() { return reasons.stream().findFirst(); }
}
