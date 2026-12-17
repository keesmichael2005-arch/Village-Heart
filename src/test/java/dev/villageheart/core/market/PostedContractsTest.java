package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/**
 * Caravans step 9: the contracts the village posts to the towns (#91, phase 2): the money held, the due caravan, the share filled by the
 * offered price, rare goods slower, the refund of the unfilled part, cancelling.
 */
class PostedContractsTest {
	static final String WHEAT = "minecraft:wheat", DIAMOND = "minecraft:diamond";

	/** Base values for the test: wheat 0.5, a diamond 4. */
	static OptionalDouble base(String item) {
		return switch (item) {
			case WHEAT -> OptionalDouble.of(0.5);
			case DIAMOND -> OptionalDouble.of(4);
			default -> OptionalDouble.empty();
		};
	}

	static ContractBook posted(String item, int count, int held, int ahead) {
		return ContractBook.EMPTY.post(item, count, held, ahead, 4, 1000).orElseThrow();
	}

	static Contracts.Settlement arrive(ContractBook b, long trip, Contracts.Arrival a) {
		return Contracts.settle(b, trip, a, List.of(), LivingPrices.initial(), PostedContractsTest::base);
	}

	@Test
	void postingHoldsTheMoneyForTheDueCaravan() {
		// trip 4 left last: the next caravan is 5
		ContractBook b = posted(WHEAT, 64, 32, 1);
		PostedContract p = b.posted().get(0);
		assertEquals(5, p.firstTrip());
		assertEquals(5, p.dueTrip());
		assertEquals(0.5, p.each(), 1e-12);
		assertEquals(32, b.held());
		assertEquals(7, posted(WHEAT, 64, 32, 3).posted().get(0).dueTrip(), "3 caravans ahead");
		assertNotEquals(b.posted().get(0).id(), b.post(WHEAT, 8, 4, 1, 4, 1000).orElseThrow().posted().get(1).id(), "ids are unique");
	}

	@Test
	void badPostsAreRefused() {
		assertTrue(ContractBook.EMPTY.post(WHEAT, 64, 32, 1, 4, 31).isEmpty(), "the treasury cannot hold the money");
		assertTrue(ContractBook.EMPTY.post(WHEAT, 64, 32, 0, 4, 100).isEmpty());
		assertTrue(ContractBook.EMPTY.post(WHEAT, 64, 32, Balance.CARAVAN_POSTED_AHEAD_MAX + 1, 4, 100).isEmpty());
		assertTrue(ContractBook.EMPTY.post(WHEAT, 0, 32, 1, 4, 100).isEmpty());
		assertTrue(ContractBook.EMPTY.post(WHEAT, 64, 0, 1, 4, 100).isEmpty());
		assertTrue(ContractBook.EMPTY.post("", 64, 3, 1, 4, 100).isEmpty());
		ContractBook b = ContractBook.EMPTY;
		for (int i = 0; i < Balance.CARAVAN_POSTED_MAX; i++) b = b.post(WHEAT, 8, 4, 1, 4, 100).orElseThrow();
		assertEquals(3, b.posted().size());
		assertTrue(b.post(WHEAT, 8, 4, 1, 4, 100).isEmpty(), "at most 3 at once");
	}

	@Test
	void fillShareByOfferedPrice() {
		assertEquals(1.0, Contracts.fillShare(1.0, 1.0, false), 1e-12, "at today's price: in full");
		assertEquals(1.0, Contracts.fillShare(1.3, 1.0, false), 1e-12, "above: in full");
		assertEquals(0.25, Contracts.fillShare(0.5, 1.0, false), 1e-12, "half price: about a quarter");
		assertEquals(0.0, Contracts.fillShare(0.0, 1.0, false), 1e-12);
		assertTrue(Contracts.fillShare(0.9, 1.0, false) > Contracts.fillShare(0.6, 1.0, false), "a better offer fills more");
	}

	@Test
	void rareGoodsFillSlowerUnlessWellAbovePrice() {
		assertTrue(Contracts.rare(DIAMOND));
		assertFalse(Contracts.rare(WHEAT));
		assertTrue(Contracts.fillShare(1.0, 1.0, true) < 1.0, "a rare good at today's price fills only part");
		assertTrue(Contracts.fillShare(1.2, 1.0, true) < 1.0);
		assertEquals(1.0, Contracts.fillShare(Balance.CARAVAN_POSTED_RARE_PREMIUM, 1.0, true), 1e-12, "well above: in full");
		assertTrue(Contracts.fillShare(0.5, 1.0, true) < Contracts.fillShare(0.5, 1.0, false));
		// in a settlement: 8 diamonds at today's price fill less than all
		ContractBook b = posted(DIAMOND, 8, 32, 1);
		Contracts.Settlement s = arrive(b, 5, Contracts.Arrival.ARRIVED);
		assertTrue(s.fills().get(0).count() < 8, "rare goods slower: " + s.fills());
	}

	@Test
	void atTodaysPriceFillsInFullOnTheNextCaravanAndPushesThePrice() {
		ContractBook b = posted(WHEAT, 64, 32, 2);
		Contracts.Settlement s = arrive(b, 5, Contracts.Arrival.ARRIVED);
		assertEquals(List.of(new Contracts.Fill(b.posted().get(0).id(), WHEAT, 64)), s.fills());
		assertTrue(s.book().posted().isEmpty(), "filled in full: closed before its due caravan");
		assertEquals(0, s.refunds(), "all the money was spent");
		assertTrue(s.prices().pressureOf(WHEAT) > 0, "buying pushes the price up");
		// a caravan that left before the posting fills nothing
		assertTrue(arrive(b, 4, Contracts.Arrival.ARRIVED).fills().isEmpty());
	}

	@Test
	void belowPriceFillsPartAndTheRestOfTheMoneyComesBackAfterTheDueCaravan() {
		// 64 wheat at 0.25 each: half today's price of 0.5 -> a quarter fills per caravan
		ContractBook b = posted(WHEAT, 64, 16, 2);
		Contracts.Settlement first = arrive(b, 5, Contracts.Arrival.ARRIVED);
		assertEquals(16, first.fills().get(0).count(), "a quarter of 64");
		assertEquals(0, first.refunds(), "still open until its due caravan");
		PostedContract open = first.book().posted().get(0);
		assertEquals(16, open.filled());
		assertEquals(4, open.spent());
		assertEquals(12, first.book().held());
		Contracts.Settlement due = Contracts.settle(first.book(), 6, Contracts.Arrival.ARRIVED, List.of(), first.prices(), PostedContractsTest::base);
		int more = due.fills().get(0).count();
		assertTrue(more > 0 && more <= 12, "about a quarter of the 48 still open: " + more);
		int filled = 16 + more;
		assertEquals(16 - (16 * filled / 64), due.refunds(), "the unfilled money comes back");
		assertTrue(due.book().posted().isEmpty(), "closed after its due caravan");
	}

	@Test
	void aRobbedCaravanLosesTheGoodsButTheUnfilledMoneyStillComesBack() {
		ContractBook b = posted(WHEAT, 64, 16, 1);
		Contracts.Settlement s = arrive(b, 5, Contracts.Arrival.ROBBED);
		assertEquals(16, s.fills().get(0).count(), "the goods were bought (and lost on the road)");
		assertEquals(12, s.refunds(), "the money for the unfilled 48 comes back");
		assertTrue(s.book().posted().isEmpty());
	}

	@Test
	void aCaravanThatNeverLeftFillsNothingAndRefundsAll() {
		ContractBook b = posted(WHEAT, 64, 32, 1);
		Contracts.Settlement s = arrive(b, 5, Contracts.Arrival.NONE);
		assertTrue(s.fills().isEmpty());
		assertEquals(32, s.refunds());
		assertTrue(s.book().posted().isEmpty());
	}

	@Test
	void cancelBeforeTheCaravanLeavesRefundsItAll() {
		ContractBook b = posted(WHEAT, 64, 32, 2);
		int id = b.posted().get(0).id();
		ContractBook.Cancelled c = b.cancel(id, 4).orElseThrow();
		assertEquals(32, c.refund());
		assertTrue(c.book().posted().isEmpty());
		assertTrue(b.cancel(id, 5).isEmpty(), "the caravan left: too late");
		assertTrue(b.cancel(id + 100, 4).isEmpty(), "unknown");
	}
}
