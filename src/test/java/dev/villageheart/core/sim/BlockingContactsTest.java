package dev.villageheart.core.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.sim.BlockingContacts.Walker;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Blocking contacts (#79 phase 3): two walkers within {@link BlockingContacts#NEAR} of each other, both walking, one of them not moving
 * that tick, counted once per meeting.
 */
class BlockingContactsTest {
	private static Walker w(String id, double x, double z, boolean walking) { return new Walker(id, x, 64, z, walking); }

	@Test
	void twoWalkersHeadOnOneStuckIsOneContact() {
		BlockingContacts c = new BlockingContacts();
		// a walks east, b walks west, and they meet at x 5
		assertEquals(0, c.tick(0, List.of(w("a", 3.0, 0, true), w("b", 7.0, 0, true))).size());
		assertEquals(0, c.tick(1, List.of(w("a", 4.0, 0, true), w("b", 6.0, 0, true))).size());
		assertEquals(0, c.tick(2, List.of(w("a", 4.7, 0, true), w("b", 5.3, 0, true))).size(), "near, but both still moved this tick");
		List<BlockingContacts.Contact> first = c.tick(3, List.of(w("a", 4.7, 0, true), w("b", 5.3, 0, true)));
		assertEquals(1, first.size(), "near, both walking, neither moved: one contact");
		assertEquals(5.0, first.get(0).x(), 1e-9, "at the middle of the two");
		// they stay pressed together for a while: the same meeting, not counted again
		for (long t = 4; t < 60; t++) assertEquals(0, c.tick(t, List.of(w("a", 4.7, 0, true), w("b", 5.3, 0, true))).size(), "tick " + t);
		assertEquals(1, c.total());
	}

	@Test
	void passingSideBySideIsNoContact() {
		BlockingContacts c = new BlockingContacts();
		// two lanes a block apart: they pass without coming within 0.8
		for (int t = 0; t < 10; t++) assertEquals(0, c.tick(t, List.of(w("a", t, 0.5, true), w("b", 10 - t, 1.5, true))).size());
		// one brushes past the other within 0.8, but both keep moving
		for (int t = 10; t < 20; t++) assertEquals(0, c.tick(t, List.of(w("a", t - 10, 0.5, true), w("b", 20 - t - 10, 1.1, true))).size());
		assertEquals(0, c.total());
	}

	@Test
	void aWalkerNextToOneThatIsNotWalkingIsNoContact() {
		BlockingContacts c = new BlockingContacts();
		for (int t = 0; t < 5; t++) assertEquals(0, c.tick(t, List.of(w("a", 0, 0, true), w("b", 0.5, 0, false))).size());
		assertEquals(0, c.total());
	}

	@Test
	void aNewMeetingAfterTheyWereApartCountsAgain() {
		BlockingContacts c = new BlockingContacts();
		c.tick(0, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true)));
		c.tick(1, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true)));
		assertEquals(1, c.total());
		// apart for less than APART_TICKS, then together again: the same meeting
		c.tick(2, List.of(w("a", 0, 0, true), w("b", 3, 0, true)));
		c.tick(3, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true)));
		c.tick(4, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true)));
		assertEquals(1, c.total(), "a brief step apart is the same meeting");
		// apart for longer: a new meeting
		long t = 5;
		for (; t < 5 + BlockingContacts.APART_TICKS + 2; t++) c.tick(t, List.of(w("a", 0, 0, true), w("b", 3 + t * 0.1, 0, true)));
		c.tick(t, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true)));
		c.tick(t + 1, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true)));
		assertEquals(2, c.total());
	}

	@Test
	void aWalkerSeenForTheFirstTimeCountsAsMoving() {
		BlockingContacts c = new BlockingContacts();
		assertTrue(c.tick(0, List.of(w("a", 0, 0, true), w("b", 0.5, 0, true))).isEmpty(), "no earlier position: not known to stand still");
	}

	@Test
	void differentFloorsAreNoContact() {
		BlockingContacts c = new BlockingContacts();
		List<Walker> stacked = List.of(new Walker("a", 0, 64, 0, true), new Walker("b", 0.2, 67, 0, true));
		c.tick(0, stacked);
		assertTrue(c.tick(1, stacked).isEmpty(), "one on a deck above the other");
	}

	@Test
	void theSummaryCountsTheContactLines() {
		String a = "aaaaaaaa-0000-0000-0000-000000000001", b = "bbbbbbbb-0000-0000-0000-000000000002";
		WalkSummary s = WalkSummary.of(List.of(WalkLog.contact(100, a, b, new WalkLog.Pos(5, 64, 0)), WalkLog.contact(300, a, b, new WalkLog.Pos(5, 64, 0)),
				WalkLog.contact(400, b, a, new WalkLog.Pos(-20, 70, 3)), WalkLog.pass(500, 1, a, new WalkLog.Pos(1, 64, 0), "aside", 7),
				WalkLog.pass(520, 2, b, new WalkLog.Pos(9, 64, 0), "wait", 3), WalkLog.pass(530, 2, b, new WalkLog.Pos(9, 64, 0), "aside", 3),
				WalkLog.pass(540, 2, b, new WalkLog.Pos(9, 64, 0), "follow", 3)));
		assertEquals(3, s.blockingContacts());
		assertEquals(2, s.stepsAside());
		assertEquals(1, s.waitsBeforeNarrow());
		assertEquals(1, s.follows());
		String md = s.markdown();
		assertTrue(md.contains("Blocking contacts: 3"), md);
		assertTrue(md.contains("| 5 64 0 | 2 |"), md);
		assertTrue(md.contains("Passing: 2 steps aside, 1 waits before a narrow stretch, 1 holds behind a walker just ahead."), md);
	}
}
