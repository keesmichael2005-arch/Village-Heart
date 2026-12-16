package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import org.junit.jupiter.api.Test;

/** Caravans step 4: an unguarded caravan is robbed 1 trip in 4; one guard and it never is (#91). */
class RobberyTest {
	@Test
	void noGuardOneInFour() {
		int robbed = 0, n = 8000;
		for (long trip = 1; trip <= n; trip++) if (Robbery.robbed(12345L, trip, 0)) robbed++;
		double share = robbed / (double) n;
		assertEquals(Balance.CARAVAN_ROB_CHANCE, share, 0.02, "share " + share);
		assertEquals(0.25, Balance.CARAVAN_ROB_CHANCE, 1e-12);
	}

	@Test
	void oneGuardNever() {
		for (long trip = 1; trip <= 2000; trip++) assertFalse(Robbery.robbed(12345L, trip, 1));
	}

	@Test
	void theRollIsSeeded() {
		for (long trip = 1; trip <= 50; trip++) assertEquals(Robbery.robbed(7L, trip, 0), Robbery.robbed(7L, trip, 0));
	}
}
