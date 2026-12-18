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

	/** #132: friends take the same table, villagers who dislike each other never share one (a table is 4 spots). */
	@Test
	void friendsSitTogetherAndDislikesApart() {
		TavernSeats s = new TavernSeats();
		java.util.function.ToIntBiFunction<UUID, UUID> score = (a, b) -> {
			long x = Math.min(a.getLeastSignificantBits(), b.getLeastSignificantBits()), y = Math.max(a.getLeastSignificantBits(), b.getLeastSignificantBits());
			if (x == 1 && y == 5) return 50; // 1 and 5 are friends
			if (x == 2 && y == 3) return -40; // 2 and 3 dislike each other
			return 0;
		};
		assertEquals(0, s.claim(id(1), 4, score, 8));
		assertEquals(1, s.claim(id(2), 4, score, 8));
		assertEquals(4, s.claim(id(3), 4, score, 8), "3 dislikes 2: the next table");
		assertEquals(2, s.claim(id(5), 4, score, 8), "5 sits with its friend 1");
		assertEquals(java.util.Set.of(id(1), id(2)), new java.util.HashSet<>(s.tablemates(id(5))));
		assertEquals(java.util.List.of(), s.tablemates(id(3)));
		assertEquals(3, s.claim(id(6), 4, score, 8), "6 likes nobody in particular: the lowest free spot at a table with no dislike");
	}

	@Test
	void withEveryTableTakenByADislikeAGoerMillsAbout() {
		TavernSeats s = new TavernSeats();
		java.util.function.ToIntBiFunction<UUID, UUID> score = (a, b) -> a.getLeastSignificantBits() == 9 || b.getLeastSignificantBits() == 9 ? -50 : 0;
		assertEquals(0, s.claim(id(1), 4, score, 4));
		assertTrue(s.claim(id(9), 4, score, 4) >= 4, "no table without a dislike: no spot, it mills about");
	}
}
