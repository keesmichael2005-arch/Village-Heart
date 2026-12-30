package dev.villageheart.core.talk;

import org.jetbrains.annotations.Nullable;

/**
 * One recorded line (#162).
 *
 * @param situation when it is said to a player; null for a part of a conversation
 * @param chat      the conversation it belongs to, or 0
 * @param part      its place in the conversation, from 1
 * @param loud      the loudness of the voice, one digit 0 to 9 a game tick
 */
public record VoiceLine(String id, Voice voice, @Nullable Situation situation, int chat, int part, String text, double seconds, String loud) {
	/** How long it lasts, in game ticks. */
	public int ticks() { return loud.length(); }

	/** How loud the voice is {@code ticks} after the line began, 0 to 1, smooth between two ticks; 0 before and after the line. */
	public float loudness(float ticks) {
		int i = (int) Math.floor(ticks);
		float f = ticks - i;
		return digit(i) * (1 - f) + digit(i + 1) * f;
	}

	private float digit(int i) { return i < 0 || i >= loud.length() ? 0 : (loud.charAt(i) - '0') / 9.0F; }

	/** Its event in {@code sounds.json}, without the namespace. */
	public String soundEvent() { return "voice." + id; }
}
