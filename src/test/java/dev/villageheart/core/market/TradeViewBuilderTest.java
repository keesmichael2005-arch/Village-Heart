package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.heart.TradeView;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/** Caravans step 7: what the Trade tab shows (#91). */
class TradeViewBuilderTest {
	static OptionalDouble value(String id) { return id.equals("minecraft:bedrock") ? OptionalDouble.empty() : OptionalDouble.of(0.1); }

	@Test
	void stockFirstThenRulesWithTagsAndOrders() {
		Listing a = new Listing(0, "Ashford", "minecraft:andesite", 64, 3), b = new Listing(1, "Ironvale", "minecraft:saddle", 1, 9);
		CaravanState s = CaravanState.initial().withClock(new CaravanClock(CaravanClock.Phase.PREP, 10, 0, 2))
				.withRules(ExportRules.EMPTY.with("minecraft:diamond", ExportRule.NEVER).with("minecraft:oak_log", ExportRule.keep(10)))
				.withListings(new TownListings(3, List.of(a, b))).toggleShopping(1)
				.withPrices(LivingPrices.initial().sell("minecraft:oak_log", 0.1, 500).after())
				.withLastResult(Optional.of(new TripResult(2, 100, 7, List.of(a), 3, false, true, List.of(b))));
		List<TradeViewBuilder.OnHand> stock = List.of(new TradeViewBuilder.OnHand("minecraft:oak_log", 40, false, false),
				new TradeViewBuilder.OnHand("minecraft:cobblestone", 300, false, false), new TradeViewBuilder.OnHand("minecraft:bread", 20, true, false),
				new TradeViewBuilder.OnHand("minecraft:iron_sword", 1, false, true), new TradeViewBuilder.OnHand("minecraft:bedrock", 5, false, false));
		TradeView v = TradeViewBuilder.build(s, TradeViewBuilderTest::value, stock, Reserves.DEFAULT, 1, 0, 1, 27, l -> 1);
		assertEquals(1, v.phase());
		assertEquals(3, v.nextTrip());
		assertEquals(List.of("minecraft:cobblestone", "minecraft:oak_log", "minecraft:bread", "minecraft:iron_sword", "minecraft:diamond"),
				v.prices().subList(0, 5).stream().map(TradeView.PriceRow::item).toList(), "most stock first, then the ruled items; no valueless item");
		// then (phase 2) the other towns' trade goods at stock 0, so a contract can be posted for them; each item once
		assertEquals(v.prices().size(), v.prices().stream().map(TradeView.PriceRow::item).distinct().count(), "no item twice");
		for (var r : v.prices().subList(5, v.prices().size())) {
			assertEquals(0, r.stock(), r.item());
			assertTrue(TradePool.good(r.item()).isPresent(), r.item());
		}
		var log = v.prices().get(1);
		assertEquals(1, log.rule());
		assertEquals(10, log.keep());
		assertEquals(2, log.tag(), "flooded by the village's own selling");
		assertTrue(log.price() < 0.1);
		assertEquals(0, v.prices().get(0).rule());
		assertEquals(64, v.prices().get(0).keep());
		assertEquals(3, v.prices().get(2).rule(), "food keeps days");
		assertEquals(4, v.prices().get(3).rule(), "gear never sells by default");
		assertEquals(2, v.prices().get(4).rule());
		assertEquals(2, v.offers().size());
		assertTrue(v.offers().get(1).onList());
		assertFalse(v.offers().get(0).onList());
		assertEquals(1, v.slotsUsed());
		assertEquals(27, v.slotsMax());
		assertEquals(9, v.shoppingCost());
		assertEquals(20, v.feePerMille());
		assertEquals(new TradeView.LastTrip(2, 100, 7, 1, false, true, 1, 0, 0, 0), v.last());
		assertEquals(0, TradeViewBuilder.build(CaravanState.initial(), TradeViewBuilderTest::value, List.of(), Reserves.DEFAULT, 0, 0, 1, 27, l -> 1).phase());
	}

	@Test
	void aListingCarriesItsItemsTagThisCycle() {
		Listing a = new Listing(0, "Ashford", "minecraft:andesite", 64, 2), b = new Listing(1, "Ironvale", "minecraft:saddle", 1, 9),
				c = new Listing(2, "Ironvale", "minecraft:glass", 32, 2);
		LivingPrices prices = new LivingPrices(3, java.util.Map.of(), java.util.Map.of(), List.of(new TownEvent("Saltmere", "minecraft:andesite",
				TownEvent.Kind.GLUT, 0.7), new TownEvent("Ashford", "minecraft:saddle", TownEvent.Kind.SHORTAGE, 1.4)), List.of());
		CaravanState s = CaravanState.initial().withClock(new CaravanClock(CaravanClock.Phase.PREP, 10, 0, 2))
				.withListings(new TownListings(3, List.of(a, b, c))).withPrices(prices);
		TradeView v = TradeViewBuilder.build(s, TradeViewBuilderTest::value, List.of(), Reserves.DEFAULT, 1, 0, 1, 27, l -> 1);
		assertEquals(List.of(1, 3, 0), v.offers().stream().map(TradeView.OfferRow::tag).toList(), "Sale, In demand, none");
		assertEquals("Ashford", v.offers().get(0).town(), "the town stays on the row for the tooltip");
	}
}
