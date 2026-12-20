package dev.villageheart.core.appeal;

import dev.villageheart.core.Balance;

/** The word for an appeal score (#134): Bleak 0-19, Plain 20-39, Cosy 40-59, Lovely 60-79, Splendid 80-100. Live only: never saved. */
public enum AppealBand {
	BLEAK("Bleak"),
	PLAIN("Plain"),
	COSY("Cosy"),
	LOVELY("Lovely"),
	SPLENDID("Splendid");

	private final String displayName;

	AppealBand(String displayName) { this.displayName = displayName; }

	public String displayName() { return displayName; }

	/** The band of a score of 0 to 100 ({@link Balance#APPEAL_BAND_FROM} holds where each band after Bleak starts). */
	public static AppealBand of(int score) {
		AppealBand[] all = values();
		int band = 0;
		for (int i = 0; i < Balance.APPEAL_BAND_FROM.length; i++) if (score >= Balance.APPEAL_BAND_FROM[i]) band = i + 1;
		return all[band];
	}
}
