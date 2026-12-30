package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.heart.VillageRoom.MoodPlace;
import org.junit.jupiter.api.Test;

/**
 * #133: how the right side of the Village page shares its room between the alerts, the appeal, the mood and Today. The numbers are the Owner's
 * page: 162 high, less two rows of buttons (33), the Needs you heading (11) and Today with its five lines (56) leaves 62.
 */
class VillageRoomTest {
	private static final int LINE = 9, HEADING = 11, FREE = HeartBook.PAGE_H - 33 - HEADING - (HEADING + 5 * LINE), APPEAL = HEADING + 3 * LINE;

	private static VillageRoom at(int alerts) { return VillageRoom.of(FREE, alerts, APPEAL, LINE, LINE); }

	private static VillageRoom room(boolean section, MoodPlace mood, boolean complaint) { return new VillageRoom(section, mood, complaint); }

	@Test void withNoAlertOrOneShortOneBothShowWhole() {
		assertEquals(62, FREE);
		assertEquals(room(true, MoodPlace.BESIDE, true), at(LINE));
	}

	@Test void anAlertOfTwoLinesTakesOnlyTheComplaintsLine() {
		assertEquals(room(true, MoodPlace.BESIDE, false), at(LINE + 1));
		assertEquals(room(true, MoodPlace.BESIDE, false), at(2 * LINE));
	}

	@Test void twoAlertsMoveTheAppealBesideTodayAndTheMoodUnderIt() {
		assertEquals(room(false, MoodPlace.LINE, true), at(2 * LINE + 1));
		assertEquals(room(false, MoodPlace.LINE, true), at(FREE - 3 - 2 * LINE));
		assertEquals(room(false, MoodPlace.LINE, false), at(FREE - 3 - LINE));
	}

	@Test void aPageFullOfAlertsKeepsOnlyTheTwoScores() {
		assertEquals(room(false, MoodPlace.SHARED, false), at(FREE - 3 - LINE + 1));
		assertEquals(room(false, MoodPlace.SHARED, false), at(FREE + 100));
	}

	/** The rule the appeal had before mood came: its section shows exactly when every alert fits above it. */
	@Test void theAppealNeverLosesItsSectionToTheMood() {
		for (int alerts = LINE; alerts <= FREE + 20; alerts++) {
			assertEquals(alerts + 3 + APPEAL + 3 <= FREE, at(alerts).appealSection(), "alerts " + alerts);
			assertEquals(VillageRoom.of(FREE, alerts, APPEAL, 0, 0).appealSection(), at(alerts).appealSection(), "alerts " + alerts);
		}
	}

	/** Whatever is chosen fits: alerts that fitted beside a plain Today still do. */
	@Test void nothingEverTakesAnAlertsRoom() {
		for (int free = 20; free <= 120; free++) {
			for (int alerts = LINE; alerts <= free - 3; alerts++) {
				for (int complaint : new int[] {0, LINE, 2 * LINE}) {
					VillageRoom r = VillageRoom.of(free, alerts, APPEAL, LINE, complaint);
					int used = alerts + 3 + r.moodHeight(LINE, complaint) + (r.appealSection() ? APPEAL + 3 : 0);
					assertTrue(used <= free, free + ", " + alerts + ": " + r);
					if (complaint == 0) assertFalse(r.complaint());
				}
			}
		}
	}

	@Test void withNobodyThePageIsAsBefore() {
		assertEquals(room(true, MoodPlace.NONE, false), VillageRoom.of(FREE, LINE, APPEAL, 0, 0));
		assertEquals(room(false, MoodPlace.NONE, false), VillageRoom.of(FREE, FREE, APPEAL, 0, 0));
		assertEquals(0, VillageRoom.of(FREE, LINE, APPEAL, 0, 0).moodHeight(0, 0));
	}
}
