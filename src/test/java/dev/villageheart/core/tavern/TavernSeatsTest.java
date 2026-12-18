package dev.villageheart.core.tavern;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The order goers take a tavern's spots in (#116): first come, lowest free index; a new day starts afresh. */
class TavernSeatsTest {
	private static UUID id(int i) { return new UUID(0, i); }

	@Test
	void goersTakeTheLowestFreeIndexAndKeepIt() {
		TavernSeats s = new TavernSeats();
		assertEquals(0, s.claim(id(1), 4));
		assertEquals(1, s.claim(id(2), 4));
		assertEquals(0, s.claim(id(1), 4), "the same goer keeps its index");
		assertEquals(2, s.claim(id(3), 4));
		s.release(id(2));
		assertEquals(1, s.claim(id(4), 4), "a freed index is taken again");
		assertEquals(3, s.size());
	}

	@Test
	void aNewDayStartsAfresh() {
		TavernSeats s = new TavernSeats();
		assertEquals(0, s.claim(id(1), 4));
		assertEquals(1, s.claim(id(2), 4));
		assertEquals(0, s.claim(id(2), 5), "day 5: the old seats are gone");
		assertEquals(1, s.claim(id(1), 5));
	}
}
