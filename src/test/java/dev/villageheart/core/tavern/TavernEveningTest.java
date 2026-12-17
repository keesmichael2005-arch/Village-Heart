package dev.villageheart.core.tavern;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.tavern.TavernEvening.Plan;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.DaySchedule;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The evening with a tavern (#116): the daily 75 / 25 roll, the phase for a time of day, and the spots round the tables. */
class TavernEveningTest {
	private static final UUID A = new UUID(0x1234_5678_9ABCL, 0x0FED_CBA9_8765L);

	@Test
	void theRollIsAPureFunctionOfTheWorkerAndTheDay() {
		for (long day = 0; day < 50; day++) {
			assertEquals(TavernEvening.goes(A, day), TavernEvening.goes(new UUID(A.getMostSignificantBits(), A.getLeastSignificantBits()), day),
					"the same worker on the same day rolls the same (a reload does not re-roll)");
			double r = TavernEvening.roll(A, day);
			assertTrue(r >= 0 && r < 1, "roll in [0, 1): " + r);
			assertEquals(r < Balance.TAVERN_GO_CHANCE, TavernEvening.goes(A, day));
		}
		boolean[] seen = new boolean[2];
		for (long day = 0; day < 50; day++) seen[TavernEvening.goes(A, day) ? 1 : 0] = true;
		assertTrue(seen[0] && seen[1], "one worker goes some nights and stays home on others");
	}

	@Test
	void aboutThreeInFourGo() {
		assertEquals(0.75, Balance.TAVERN_GO_CHANCE);
		int go = 0, n = 0;
		for (int i = 0; i < 200; i++) {
			UUID id = new UUID(0x9E37_79B9_7F4A_7C15L * (i + 1), i * 31L + 7);
			for (long day = 0; day < 50; day++) {
				n++;
				if (TavernEvening.goes(id, day)) go++;
			}
		}
		double share = go / (double) n;
		assertTrue(share > 0.73 && share < 0.77, "share going: " + share);
	}

	@Test
	void withoutATavernTheEveningIsAsBefore() {
		for (long t = 0; t < Balance.DAY_TICKS; t += 50) assertEquals(DaySchedule.phaseAt(t), TavernEvening.phaseAt(t, Plan.NO_TAVERN), "t=" + t);
		assertEquals(DayPhase.MEET, TavernEvening.phaseAt(10_999, Plan.NO_TAVERN));
		assertEquals(DayPhase.GO_HOME, TavernEvening.phaseAt(11_000, Plan.NO_TAVERN));
		assertEquals(DayPhase.SLEEP, TavernEvening.phaseAt(12_000, Plan.NO_TAVERN));
	}

	@Test
	void tavernGoersMeetUntil10000ThenStayAtTheTavernUntil13000() {
		assertEquals(DayPhase.WAKE, TavernEvening.phaseAt(500, Plan.TAVERN));
		assertEquals(DayPhase.WORK, TavernEvening.phaseAt(8_999, Plan.TAVERN));
		assertEquals(DayPhase.MEET, TavernEvening.phaseAt(9_000, Plan.TAVERN));
		assertEquals(DayPhase.MEET, TavernEvening.phaseAt(9_999, Plan.TAVERN));
		assertEquals(DayPhase.TAVERN, TavernEvening.phaseAt(10_000, Plan.TAVERN));
		assertEquals(DayPhase.TAVERN, TavernEvening.phaseAt(11_000, Plan.TAVERN), "dinner is at the tavern");
		assertEquals(DayPhase.TAVERN, TavernEvening.phaseAt(12_999, Plan.TAVERN));
		assertEquals(DayPhase.SLEEP, TavernEvening.phaseAt(13_000, Plan.TAVERN), "home to bed at 13000");
		assertEquals(DayPhase.SLEEP, TavernEvening.phaseAt(23_999, Plan.TAVERN));
		assertEquals(DayPhase.TAVERN, TavernEvening.phaseAt(5 * 24_000L + 12_000, Plan.TAVERN), "any day");
	}

	@Test
	void homeGoersLeaveTheBellAt10000() {
		assertEquals(DayPhase.MEET, TavernEvening.phaseAt(9_999, Plan.HOME));
		assertEquals(DayPhase.GO_HOME, TavernEvening.phaseAt(10_000, Plan.HOME));
		assertEquals(DayPhase.GO_HOME, TavernEvening.phaseAt(11_999, Plan.HOME));
		assertEquals(DayPhase.SLEEP, TavernEvening.phaseAt(12_000, Plan.HOME));
		assertEquals(DayPhase.WORK, TavernEvening.phaseAt(1_000, Plan.HOME));
	}

	@Test
	void thePlanComesFromTheTavernAndTheRoll() {
		assertEquals(Plan.NO_TAVERN, TavernEvening.plan(false, A, 3));
		for (long day = 0; day < 20; day++) {
			assertEquals(TavernEvening.goes(A, day) ? Plan.TAVERN : Plan.HOME, TavernEvening.plan(true, A, day), "day " + day);
		}
		assertEquals(7, TavernEvening.day(7 * 24_000L + 13_000));
	}

	@Test
	void fourSpotsRoundEachTable() {
		assertEquals(4, Balance.TAVERN_SPOTS_PER_TABLE);
		Pos t = new Pos(10, 64, 10);
		assertEquals(List.of(new Pos(10, 64, 9), new Pos(11, 64, 10), new Pos(10, 64, 11), new Pos(9, 64, 10)), TavernEvening.spots(List.of(t)));
		// two tables side by side: the cell between them is a spot of both (once), and no spot is on a table
		Pos u = new Pos(12, 64, 10);
		List<Pos> both = TavernEvening.spots(List.of(t, u));
		assertEquals(List.of(new Pos(10, 64, 9), new Pos(11, 64, 10), new Pos(10, 64, 11), new Pos(9, 64, 10),
				new Pos(12, 64, 9), new Pos(13, 64, 10), new Pos(12, 64, 11)), both);
		Pos touching = new Pos(11, 64, 10);
		assertFalse(TavernEvening.spots(List.of(t, touching)).contains(touching), "a spot on another table is no spot");
	}

	@Test
	void goersTakeTheSpotsInOrderAndTheRestMillAbout() {
		List<Pos> spots = TavernEvening.spots(List.of(new Pos(0, 0, 0), new Pos(5, 0, 0)));
		assertEquals(8, spots.size());
		for (int i = 0; i < 8; i++) assertEquals(Optional.of(spots.get(i)), TavernEvening.spotFor(i, spots));
		assertEquals(Optional.empty(), TavernEvening.spotFor(8, spots), "the ninth goer mills about in the room");
		assertEquals(Optional.empty(), TavernEvening.spotFor(-1, spots));
	}

	@Test
	void eachGoerGoesToTheNearestTavern() {
		List<Pos> taverns = List.of(new Pos(100, 64, 0), new Pos(0, 64, 20), new Pos(-50, 64, -50));
		assertEquals(Optional.of(1), TavernEvening.nearest(taverns, new Pos(0, 64, 0)));
		assertEquals(Optional.of(0), TavernEvening.nearest(taverns, new Pos(80, 70, 0)));
		assertEquals(Optional.empty(), TavernEvening.nearest(List.of(), new Pos(0, 0, 0)));
	}
}
