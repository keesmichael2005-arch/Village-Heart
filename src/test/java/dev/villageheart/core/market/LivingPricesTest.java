package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Caravans step 2: one living price per item, moved by the village's own trade and by the rival towns (#91). */
class LivingPricesTest {
	static final String LOG = "minecraft:oak_log";
	static final double BASE = 0.125;
	static final List<String> POOL = List.of("minecraft:oak_log", "minecraft:wheat", "minecraft:cobblestone", "minecraft:iron_ingot", "minecraft:coal",
			"minecraft:glass", "minecraft:leather", "minecraft:sand");

	@Test
	void sellingLowersThePriceAndBuyingRaisesIt() {
		LivingPrices p = LivingPrices.initial();
		assertEquals(BASE, p.price(LOG, BASE), 1e-12);
		LivingPrices sold = p.sell(LOG, BASE, 64).after();
		assertTrue(sold.price(LOG, BASE) < BASE);
		assertEquals(LivingPrices.Tag.FLOODED, sold.tag(LOG));
		LivingPrices bought = p.buy(LOG, BASE, 64).after();
		assertTrue(bought.price(LOG, BASE) > BASE);
		assertEquals(LivingPrices.Tag.IN_DEMAND, bought.tag(LOG));
		assertEquals(LivingPrices.Tag.NONE, p.tag(LOG));
		assertEquals(BASE, p.price("minecraft:wheat", BASE), 1e-12, "other items are not moved");
	}

	@Test
	void theSameGoodsBoughtAndSoldBackLoseOnlyTheFee() {
		LivingPrices p = LivingPrices.initial();
		LivingPrices.Trade buy = p.buy(LOG, BASE, 64);
		LivingPrices.Trade sell = buy.after().sell(LOG, BASE, 64);
		assertEquals(buy.emeralds(), sell.emeralds(), 1e-9, "one price both ways");
		assertEquals(p.price(LOG, BASE), sell.after().price(LOG, BASE), 1e-12, "and the price is back where it was");
		double fee = LivingPrices.fee(1);
		assertEquals(Balance.caravanFee(1), fee, 1e-12);
		assertEquals(sell.emeralds() * (1 - fee), LivingPrices.net(sell.emeralds(), 1), 1e-12);
		assertTrue(LivingPrices.fee(2) < LivingPrices.fee(1) && LivingPrices.fee(3) < LivingPrices.fee(2), "higher level, lower fee");
		// the other order too: sell first, buy back
		LivingPrices.Trade s2 = p.sell(LOG, BASE, 40);
		assertEquals(s2.emeralds(), s2.after().buy(LOG, BASE, 40).emeralds(), 1e-9);
	}

	@Test
	void laterLotsInOneTripSellLower() {
		LivingPrices.Trade first = LivingPrices.initial().sell(LOG, BASE, 64);
		LivingPrices.Trade second = first.after().sell(LOG, BASE, 64);
		assertTrue(second.emeralds() < first.emeralds());
		assertTrue(first.emeralds() < 64 * BASE, "even the first stack moves the price as it sells");
		LivingPrices.Trade both = LivingPrices.initial().sell(LOG, BASE, 128);
		assertEquals(first.emeralds() + second.emeralds(), both.emeralds(), 1e-9, "selling in two lots or one is the same");
	}

	@Test
	void pressureFades() {
		LivingPrices sold = LivingPrices.initial().sell(LOG, BASE, 256).after();
		double gap = BASE - sold.price(LOG, BASE);
		LivingPrices later = sold.fade(1);
		assertTrue(BASE - later.price(LOG, BASE) < gap);
		assertTrue(later.price(LOG, BASE) < BASE);
		LivingPrices longAfter = sold.fade(30);
		assertEquals(BASE, longAfter.price(LOG, BASE), BASE * 0.01, "back to the base after a month");
		assertTrue(longAfter.pressure().isEmpty() || Math.abs(longAfter.pressure().getOrDefault(LOG, 0.0)) < 0.01);
		assertEquals(sold, sold.fade(0));
	}

	@Test
	void theSameSeedGivesTheSameEvents() {
		LivingPrices a = LivingPrices.initial().nextCycle(42L, POOL);
		LivingPrices b = LivingPrices.initial().nextCycle(42L, POOL);
		assertEquals(a.events(), b.events());
		assertFalse(a.events().isEmpty());
		assertTrue(a.events().size() >= Balance.CARAVAN_EVENTS_MIN && a.events().size() <= Balance.CARAVAN_EVENTS_MAX);
		boolean differs = false;
		for (long seed = 1; seed < 20 && !differs; seed++) differs = !LivingPrices.initial().nextCycle(seed, POOL).events().equals(a.events());
		assertTrue(differs, "another seed gives other events");
		LivingPrices a2 = a.nextCycle(42L, POOL);
		assertEquals(2, a2.cycle());
		assertEquals(a.events(), a2.eventsThen(), "last cycle's events are kept for the arrows");
	}

	@Test
	void townEventsSetTheTagsAndArrows() {
		LivingPrices p = LivingPrices.initial();
		for (long seed = 0; seed < 200; seed++) {
			LivingPrices q = p.nextCycle(seed, POOL);
			for (TownEvent e : q.events()) {
				double price = q.price(e.item(), 1.0);
				if (e.kind() == TownEvent.Kind.GLUT) {
					assertTrue(price < 1.0);
					assertEquals(LivingPrices.Tag.SALE, q.tag(e.item()));
					assertEquals(LivingPrices.Arrow.DOWN, q.arrow(e.item(), 1.0));
				} else {
					assertTrue(price > 1.0);
					assertEquals(LivingPrices.Tag.IN_DEMAND, q.tag(e.item()));
					assertEquals(LivingPrices.Arrow.UP, q.arrow(e.item(), 1.0));
				}
				assertFalse(e.town().isBlank());
			}
		}
		assertEquals(LivingPrices.Arrow.FLAT, p.arrow(LOG, BASE));
	}

	@Test
	void pricesStayInsideTheirBounds() {
		LivingPrices flooded = LivingPrices.initial().sell(LOG, BASE, 1_000_000).after();
		assertTrue(flooded.price(LOG, BASE) >= BASE * Math.exp(-Balance.CARAVAN_PRESSURE_MAX) - 1e-12);
		assertTrue(flooded.price(LOG, BASE) > 0);
		// buying back after the floor costs more than the floor sale paid: no free emeralds at the edge
		LivingPrices.Trade s = LivingPrices.initial().sell(LOG, BASE, 100_000);
		assertTrue(s.after().buy(LOG, BASE, 100_000).emeralds() >= s.emeralds() - 1e-9);
	}
}
