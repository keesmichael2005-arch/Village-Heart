package dev.villageheart.core.mood;

import dev.villageheart.core.Balance;
import java.util.Locale;

/** The word for a mood (#133): Miserable 0-19, Unhappy 20-39, Content 40-59, Happy 60-79, Joyful 80-100. Live only: never saved. */
public enum MoodBand {
	MISERABLE("Miserable"),
	UNHAPPY("Unhappy"),
	CONTENT("Content"),
	HAPPY("Happy"),
	JOYFUL("Joyful");

	private final String displayName;

	MoodBand(String displayName) { this.displayName = displayName; }

	public String displayName() { return displayName; }

	/** The lower-case id for text keys. */
	public String id() { return name().toLowerCase(Locale.ROOT); }

	/** The band of a score of 0 to 100. */
	public static MoodBand of(int score) {
		int band = 0;
		for (int i = 0; i < Balance.MOOD_BAND_FROM.length; i++) if (score >= Balance.MOOD_BAND_FROM[i]) band = i + 1;
		return values()[band];
	}

	/** The work speed factor of a worker in this band. */
	public double workSpeed() { return Balance.MOOD_SPEED[ordinal()]; }
}
