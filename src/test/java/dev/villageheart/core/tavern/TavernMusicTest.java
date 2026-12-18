package dev.villageheart.core.tavern;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The music at the tavern (#116): a performer one night in three, who plays from 11300; the jukebox plays Stal whenever nobody performs. */
class TavernMusicTest {
	private static final long TAVERN = 0x1234_5678L;

	@Test
	void aboutOneNightInThreeHasAPerformer() {
		assertEquals(3, Balance.TAVERN_PERFORMER_NIGHTS);
		int nights = 0;
		for (long day = 0; day < 3000; day++) {
			assertEquals(TavernMusic.performerNight(day, TAVERN), TavernMusic.performerNight(day, TAVERN), "pure");
			if (TavernMusic.performerNight(day, TAVERN)) nights++;
		}
		assertTrue(nights > 900 && nights < 1100, "performer nights in 3000: " + nights);
		boolean differs = false;
		for (long day = 0; day < 50 && !differs; day++) differs = TavernMusic.performerNight(day, TAVERN) != TavernMusic.performerNight(day, TAVERN + 1);
		assertTrue(differs, "two taverns do not always share their nights");
	}

	@Test
	void thePerformerIsOneOfTheGoersPickedByTheDay() {
		List<UUID> goers = List.of(new UUID(0, 3), new UUID(0, 1), new UUID(0, 2));
		boolean[] picked = new boolean[3];
		for (long day = 0; day < 60; day++) {
			UUID p = TavernMusic.performer(goers, day).orElseThrow();
			assertTrue(goers.contains(p));
			assertEquals(p, TavernMusic.performer(List.of(goers.get(2), goers.get(0), goers.get(1)), day).orElseThrow(), "the order of the list does not matter");
			picked[goers.indexOf(p)] = true;
		}
		assertTrue(picked[0] && picked[1] && picked[2], "every goer gets a turn");
		assertTrue(TavernMusic.performer(List.of(), 5).isEmpty());
	}

	@Test
	void thePerformerPlaysFrom11300Until13000() {
		assertFalse(TavernMusic.performs(11_299, true));
		assertTrue(TavernMusic.performs(Balance.TAVERN_PERFORM_START, true));
		assertTrue(TavernMusic.performs(12_999, true));
		assertFalse(TavernMusic.performs(Balance.TAVERN_LEAVE, true));
		assertFalse(TavernMusic.performs(12_000, false), "not on a jukebox night");
		assertTrue(TavernMusic.performs(4 * 24_000L + 12_000, true), "any day");
	}

	@Test
	void theJukeboxPlaysInTavernHoursWheneverNobodyPerforms() {
		assertFalse(TavernMusic.jukeboxPlays(9_999, false), "the meeting");
		assertTrue(TavernMusic.jukeboxPlays(Balance.TAVERN_MEET_END, false));
		assertTrue(TavernMusic.jukeboxPlays(11_500, false));
		assertFalse(TavernMusic.jukeboxPlays(11_500, true), "quiet while someone performs");
		assertTrue(TavernMusic.jukeboxPlays(12_999, false));
		assertFalse(TavernMusic.jukeboxPlays(Balance.TAVERN_LEAVE, false), "stops at 13000");
		assertFalse(TavernMusic.jukeboxPlays(3_000, false));
	}

	@Test
	void tunesAreShortFixedNoteLists() {
		assertTrue(Tunes.ALL.size() >= 3, "a few tunes");
		for (Tunes.Tune t : Tunes.ALL) {
			assertFalse(t.name().isBlank());
			assertTrue(t.notes().length >= 8 && t.notes().length <= 64, t.name() + " length " + t.notes().length);
			int sounding = 0;
			for (int n : t.notes()) {
				assertTrue(n == Tunes.REST || n >= 0 && n <= 24, t.name() + " note " + n);
				if (n != Tunes.REST) sounding++;
			}
			assertTrue(sounding > 0, t.name());
			// the tune loops: step i plays note i mod length
			assertEquals(t.notes()[0], t.note(t.notes().length));
			assertEquals(t.notes()[1], t.note(1));
		}
		for (long day = 0; day < 20; day++) assertSame(Tunes.of(day, TAVERN), Tunes.of(day, TAVERN), "the night's tune is fixed");
	}
}
