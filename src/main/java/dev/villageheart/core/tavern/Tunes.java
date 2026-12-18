package dev.villageheart.core.tavern;

import java.util.List;

/**
 * The tunes a tavern performer plays on the note block (#116): short fixed note lists that loop. A note is a note block pitch, 0 (F#3)
 * to 24 (F#5); {@link #REST} is a beat of silence. One note every {@link dev.villageheart.core.Balance#TAVERN_NOTE_TICKS}.
 */
public final class Tunes {
	private Tunes() {}

	public static final int REST = -1;
	private static final int R = REST;

	public record Tune(String name, int[] notes) {
		/** The note of step {@code step} (the tune loops). */
		public int note(int step) { return notes[Math.floorMod(step, notes.length)]; }
	}

	public static final List<Tune> ALL = List.of(
			// a jig in G
			new Tune("Harvest Jig", new int[] {13, 13, 17, 13, 20, 17, 13, R, 15, 15, 18, 15, 22, 18, 15, R,
					13, 13, 17, 13, 20, 17, 22, 20, 18, 17, 15, 13, 13, R, 13, R}),
			// a slow waltz
			new Tune("Lantern Waltz", new int[] {8, R, 12, 15, R, 12, 10, R, 13, 17, R, 13, 12, R, 15, 19, R, 15, 13, 12, 10, 8, R, R}),
			// a drinking song
			new Tune("Full Barrel", new int[] {6, 10, 13, 10, 6, 10, 13, 18, 17, 13, 10, 13, 17, 15, 13, R,
					6, 10, 13, 10, 6, 10, 13, 18, 20, 18, 17, 15, 13, R, 13, R}),
			// a lullaby for the walk home
			new Tune("Hearth Song", new int[] {18, 17, 15, 13, R, 15, 17, R, 13, 10, 8, 10, R, 13, R, R}));

	/** The tune of the night at a tavern (its marker, packed). */
	public static Tune of(long day, long tavern) {
		return ALL.get((int) Math.floorMod(TavernEvening.mix(day ^ (tavern * 0x9E37_79B9L)), (long) ALL.size()));
	}
}
