package dev.villageheart.core.talk;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.List;

/** A recorded conversation of two villagers (#162): they take turns, the starter says the odd parts, the other one the even parts. */
public record Conversation(int number, List<VoiceLine> parts) {
	/** One part: {@code at} ticks after the conversation began, said by the starter or by the other one. */
	public record Cue(int at, boolean starter, VoiceLine line) {}

	/** A conversation for a pair: its starter is the first of the pair, or the second. */
	public record Casting(Conversation chat, boolean firstStarts) {}

	/** True when a villager with voice {@code starter} can have it with one with voice {@code other}. */
	public boolean fits(Voice starter, Voice other) {
		for (int i = 0; i < parts.size(); i++) if (parts.get(i).voice() != (i % 2 == 0 ? starter : other)) return false;
		return true;
	}

	/** The parts with their starts: one after the other, {@link Balance#TALK_CHAT_PAUSE} ticks apart. */
	public List<Cue> cues() {
		List<Cue> out = new ArrayList<>();
		int at = 0;
		for (int i = 0; i < parts.size(); i++) {
			out.add(new Cue(at, i % 2 == 0, parts.get(i)));
			at += parts.get(i).ticks() + Balance.TALK_CHAT_PAUSE;
		}
		return out;
	}

	/** From the start to the end of the last part. */
	public int ticks() {
		int n = -Balance.TALK_CHAT_PAUSE;
		for (VoiceLine l : parts) n += l.ticks() + Balance.TALK_CHAT_PAUSE;
		return Math.max(0, n);
	}

	/** How long the two stand still for it: to its end, at most {@link Balance#TALK_CHAT_MAX} ticks. */
	public int stopTicks() { return Math.min(ticks(), Balance.TALK_CHAT_MAX); }
}
