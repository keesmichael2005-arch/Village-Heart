package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Tier;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Caravans step 9: the contracts the towns offer the village (#91, phase 2): offers by tier, accepting, the due caravan, the outcomes. */
class ContractsTest {
	static final List<String> OBSCURE = List.of("minecraft:chiseled_tuff_bricks", "minecraft:mossy_stone_bricks", "minecraft:polished_basalt",
			"minecraft:cut_red_sandstone", "minecraft:dripstone_block");

	/** Today's price: the raw table, with a stand-in for made goods (no recipes in a unit test). */
	static OptionalDouble price(String item) { return OptionalDouble.of(ItemValues.RAW_ONLY.value(item).orElse(0.2)); }

	static List<Contract> offers(long seed, long cycle, Tier tier) { return Contracts.offers(seed, cycle, tier, ContractsTest::price, OBSCURE); }

	static Contract contract(int id, long due, Contract.Good... goods) {
		return new Contract(id, "Ashford", Contract.Difficulty.MEDIUM, List.of(goods), 40, due);
	}

	static Contract.Good good(String item, int count, double worth) { return new Contract.Good(item, count, worth, 0); }

	static Contracts.Settlement settle(ContractBook book, long trip, Contracts.Arrival arrival, Contracts.Delivery... d) {
		return Contracts.settle(book, trip, arrival, List.of(d), LivingPrices.initial(), ContractsTest::price);
	}

	@Test
	void threeOffersSeededByWorldAndCycle() {
		List<Contract> a = offers(7, 3, Tier.VILLAGE);
		assertEquals(Balance.CARAVAN_CONTRACT_OFFERS, a.size());
		assertEquals(3, a.size());
		assertEquals(a, offers(7, 3, Tier.VILLAGE), "the same seed and cycle give the same offers");
		assertNotEquals(a, offers(7, 4, Tier.VILLAGE));
		assertNotEquals(a, offers(8, 3, Tier.VILLAGE));
		Set<Integer> ids = new HashSet<>();
		for (long c = 1; c <= 40; c++) for (Contract x : offers(7, c, Tier.VILLAGE)) assertTrue(ids.add(x.id()), "ids are unique across cycles: " + x.id());
	}

	@Test
	void hamletEasyVillageMediumTownHard() {
		for (long c = 1; c <= 40; c++) {
			for (Contract x : offers(11, c, Tier.HAMLET)) {
				assertEquals(Contract.Difficulty.EASY, x.difficulty());
				assertTrue(x.goods().size() >= 1 && x.goods().size() <= 2, "easy goods: " + x);
				for (var g : x.goods()) assertEquals(TradePool.Rarity.COMMON, TradePool.good(g.item()).orElseThrow().rarity(), "easy asks only common raws: " + x);
				assertReward(x, 1.5);
			}
			for (Contract x : offers(11, c, Tier.VILLAGE)) {
				assertEquals(Contract.Difficulty.MEDIUM, x.difficulty());
				assertTrue(x.goods().size() >= 2 && x.goods().size() <= 3, "medium goods: " + x);
				for (var g : x.goods()) assertTrue(TradePool.good(g.item()).orElseThrow().rarity() != TradePool.Rarity.RARE, "medium asks no rare goods: " + x);
				assertReward(x, 2.0);
			}
			for (Contract x : offers(11, c, Tier.TOWN)) {
				assertEquals(Contract.Difficulty.HARD, x.difficulty());
				assertTrue(x.goods().size() >= 2 && x.goods().size() <= 4, "hard goods: " + x);
				assertTrue(x.goods().stream().anyMatch(g -> OBSCURE.contains(g.item())), "hard asks an obscure block: " + x);
				for (var g : x.goods()) {
					assertTrue(OBSCURE.contains(g.item()) || TradePool.good(g.item()).orElseThrow().rarity() != TradePool.Rarity.COMMON, "hard asks no common raws: " + x);
				}
				assertReward(x, 2.5);
			}
		}
		// harder contracts are worth more
		double easy = 0, hard = 0;
		for (long c = 1; c <= 40; c++) {
			for (Contract x : offers(5, c, Tier.HAMLET)) easy += x.reward();
			for (Contract x : offers(5, c, Tier.TOWN)) hard += x.reward();
		}
		assertTrue(hard > 2 * easy, "a Town's contracts pay more: " + hard + " vs " + easy);
	}

	private static void assertReward(Contract x, double mult) {
		double worth = 0;
		for (var g : x.goods()) {
			assertTrue(g.count() >= 1 && g.count() <= Balance.CARAVAN_CONTRACT_MAX_STACKS * TradePool.good(g.item()).map(TradePool.Good::maxStack).orElse(64), "count: " + g);
			assertEquals(g.count() * price(g.item()).getAsDouble(), g.worth(), 1e-9, "a good is worth its count at today's price");
			assertEquals(0, g.delivered());
			worth += g.worth();
		}
		assertEquals((int) Math.ceil(worth * mult - 1e-9), x.reward(), "reward = goods' value x " + mult + ": " + x);
	}

	@Test
	void dueTwoOrThreeTripsAhead() {
		Set<Long> ahead = new HashSet<>();
		for (long c = 1; c <= 40; c++) {
			for (Contract x : offers(3, c, Tier.VILLAGE)) {
				long a = x.dueTrip() - c + 1; // the next caravan (trip c) is 1 ahead
				assertTrue(a == 2 || a == 3, "due " + x.dueTrip() + " for cycle " + c);
				ahead.add(a);
			}
		}
		assertEquals(Set.of(2L, 3L), ahead);
	}

	@Test
	void atMostTwoAccepted() {
		ContractBook b = ContractBook.EMPTY.withOffers(offers(7, 3, Tier.VILLAGE));
		int a = b.offers().get(0).id(), c = b.offers().get(1).id(), d = b.offers().get(2).id();
		ContractBook one = b.accept(a).orElseThrow();
		assertEquals(1, one.accepted().size());
		assertEquals(2, one.offers().size(), "an accepted contract leaves the offers");
		assertTrue(one.accept(a).isEmpty(), "not on offer any more");
		ContractBook two = one.accept(c).orElseThrow();
		assertEquals(Balance.CARAVAN_CONTRACTS_ACCEPTED_MAX, two.accepted().size());
		assertTrue(two.accept(d).isEmpty(), "a third is refused");
		assertTrue(b.accept(9999).isEmpty(), "unknown");
		// new offers do not touch the accepted ones
		ContractBook refreshed = two.withOffers(offers(7, 4, Tier.VILLAGE));
		assertEquals(two.accepted(), refreshed.accepted());
	}

	@Test
	void theCaravanCarriesTheSoonestDueFirst() {
		Contract late = contract(1, 7, good("minecraft:wheat", 64, 4)), soon = contract(2, 6, good("minecraft:cobblestone", 32, 1), good("minecraft:sand", 16, 1));
		ContractBook b = ContractBook.EMPTY.withAccepted(List.of(late, soon.deliver("minecraft:sand", 6)));
		assertEquals(List.of(new ContractBook.Need(2, "minecraft:cobblestone", 32), new ContractBook.Need(2, "minecraft:sand", 10), new ContractBook.Need(1, "minecraft:wheat", 64)),
				b.needs(5));
		assertEquals(List.of(new ContractBook.Need(1, "minecraft:wheat", 64)), b.needs(7), "a contract past its caravan gets nothing more");
	}

	@Test
	void deliveredInFullPaysTheReward() {
		Contract c = contract(1, 6, good("minecraft:wheat", 64, 4), good("minecraft:cobblestone", 32, 1));
		ContractBook b = ContractBook.EMPTY.withAccepted(List.of(c));
		// early, on the first of its caravans
		Contracts.Settlement s = settle(b, 5, Contracts.Arrival.ARRIVED, new Contracts.Delivery(1, "minecraft:wheat", 64), new Contracts.Delivery(1, "minecraft:cobblestone", 32));
		assertEquals(40, s.rewards());
		assertEquals(0, s.charges());
		assertEquals(List.of(new Contracts.Settled(1, Contract.Outcome.FULL, 40)), s.settled());
		assertTrue(s.book().accepted().isEmpty(), "settled");
		// in two parts: half now, half on the due caravan
		Contracts.Settlement first = settle(b, 5, Contracts.Arrival.ARRIVED, new Contracts.Delivery(1, "minecraft:wheat", 64));
		assertEquals(0, first.rewards());
		assertTrue(first.settled().isEmpty(), "not due yet, not complete");
		assertEquals(64, first.book().accepted().get(0).goods().get(0).delivered());
		Contracts.Settlement second = settle(first.book(), 6, Contracts.Arrival.ARRIVED, new Contracts.Delivery(1, "minecraft:cobblestone", 32));
		assertEquals(40, second.rewards());
	}

	@Test
	void partDeliveredPaysHalfTheRateForTheShare() {
		Contract c = contract(1, 6, good("minecraft:wheat", 64, 3), good("minecraft:cobblestone", 32, 1));
		ContractBook b = ContractBook.EMPTY.withAccepted(List.of(c));
		Contracts.Settlement s = settle(b, 6, Contracts.Arrival.ARRIVED, new Contracts.Delivery(1, "minecraft:wheat", 32), new Contracts.Delivery(1, "minecraft:cobblestone", 32));
		// share by worth: (3 x 1/2 + 1) / 4 = 0.625; pay = 40 x 0.5 x 0.625 = 12.5 -> 12
		assertEquals(12, s.rewards());
		assertEquals(List.of(new Contracts.Settled(1, Contract.Outcome.PART, 12)), s.settled());
		assertEquals(0, s.charges());
		assertTrue(s.book().accepted().isEmpty());
	}

	@Test
	void missedChargesAQuarterOfTheReward() {
		Contract c = contract(1, 6, good("minecraft:wheat", 64, 4));
		ContractBook b = ContractBook.EMPTY.withAccepted(List.of(c));
		Contracts.Settlement early = settle(b, 5, Contracts.Arrival.ARRIVED);
		assertEquals(b.accepted(), early.book().accepted(), "not due yet");
		Contracts.Settlement s = settle(b, 6, Contracts.Arrival.ARRIVED);
		assertEquals(10, s.charges(), "25% of 40");
		assertEquals(0, s.rewards());
		assertEquals(List.of(new Contracts.Settled(1, Contract.Outcome.MISSED, 10)), s.settled());
		assertTrue(s.book().accepted().isEmpty());
		// a caravan that never left still closes its contracts
		assertEquals(10, settle(b, 6, Contracts.Arrival.NONE).charges());
	}

	@Test
	void aRobbedCaravanDeliversNothing() {
		Contract c = contract(1, 6, good("minecraft:wheat", 64, 4));
		ContractBook b = ContractBook.EMPTY.withAccepted(List.of(c));
		Contracts.Settlement robbed = settle(b, 6, Contracts.Arrival.ROBBED, new Contracts.Delivery(1, "minecraft:wheat", 64));
		assertEquals(0, robbed.rewards());
		assertEquals(10, robbed.charges(), "robbed on its due caravan: missed");
		Contracts.Settlement robbedEarly = settle(b, 5, Contracts.Arrival.ROBBED, new Contracts.Delivery(1, "minecraft:wheat", 64));
		assertEquals(0, robbedEarly.book().accepted().get(0).goods().get(0).delivered(), "robbed early: the goods are lost, the contract still open");
		assertEquals(40, settle(robbedEarly.book(), 6, Contracts.Arrival.ARRIVED, new Contracts.Delivery(1, "minecraft:wheat", 64)).rewards());
	}

	@Test
	void shareAndChargeRoundings() {
		Contract c = new Contract(1, "Ashford", Contract.Difficulty.EASY, List.of(good("minecraft:wheat", 10, 2)), 3, 4);
		assertEquals(1, c.charge(), "a quarter of 3 rounds up");
		assertEquals(0, c.partPay());
		assertEquals(0.5, c.deliver("minecraft:wheat", 5).share(), 1e-12);
		assertEquals(1.0, c.deliver("minecraft:wheat", 50).share(), 1e-12, "past the count is not counted");
		assertTrue(c.deliver("minecraft:wheat", 10).complete());
	}
}
