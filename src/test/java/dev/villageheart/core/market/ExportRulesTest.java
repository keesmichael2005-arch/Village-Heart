package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Caravans step 4: which goods the merchant moves from Storage into its caravan chest on prep day (#91). */
class ExportRulesTest {
	static final ItemValues V = ItemValues.RAW_ONLY;

	static StockGood<String> good(String id, long count) { return new StockGood<>(id, "minecraft:" + id, true, count, 0, 0, false, 64); }

	static StockGood<String> food(String id, long count, int nutrition) { return new StockGood<>(id, "minecraft:" + id, true, count, 0, nutrition, false, 64); }

	static long moved(List<ChestLoad<String>> l, String id) { return l.stream().filter(x -> x.key().equals(id)).mapToLong(ChestLoad::count).sum(); }

	static List<ChestLoad<String>> plan(List<StockGood<String>> stock, ExportRules rules, long demand, int slots) {
		return ExportRules.surplus(stock, rules, Reserves.DEFAULT, demand, V::value, slots);
	}

	@Test
	void keepNSellAllAndNever() {
		List<StockGood<String>> stock = List.of(good("cobblestone", 200), good("oak_log", 100), good("sand", 100), good("dirt", 30));
		ExportRules rules = ExportRules.EMPTY.with("minecraft:oak_log", ExportRule.keep(10)).with("minecraft:sand", ExportRule.NEVER)
				.with("minecraft:dirt", ExportRule.SELL_ALL);
		var l = plan(stock, rules, 0, 27);
		assertEquals(136, moved(l, "cobblestone"), "the default keeps 64");
		assertEquals(90, moved(l, "oak_log"));
		assertEquals(0, moved(l, "sand"));
		assertEquals(30, moved(l, "dirt"));
		assertEquals(ExportRule.Kind.KEEP, ExportRule.SELL_ALL.kind());
		assertEquals(0, ExportRule.SELL_ALL.keep());
	}

	@Test
	void foodKeepsThreeDaysOfNutrition() {
		// 4 adults eat 40 a day: 3 days are 120. 100 carrots (3 each) + 30 beef (8 each) = 540 nutrition: 420 to spare
		List<StockGood<String>> stock = List.of(food("carrot", 100, 3), food("beef", 30, 8));
		var l = plan(stock, ExportRules.EMPTY, 40, 27);
		long spare = moved(l, "carrot") * 3 + moved(l, "beef") * 8;
		assertTrue(spare <= 420, "never below the food reserve: " + spare);
		assertTrue(spare > 420 - 8, "but sells what is above it: " + spare);
		assertTrue(plan(stock, ExportRules.EMPTY, 0, 27).stream().mapToLong(ChestLoad::count).sum() == 130, "nobody to feed: all food is surplus");
		// an explicit rule on a food wins over the days
		var kept = plan(stock, ExportRules.EMPTY.with("minecraft:beef", ExportRule.NEVER), 0, 27);
		assertEquals(0, moved(kept, "beef"));
	}

	@Test
	void gearDefaultsToNever() {
		StockGood<String> sword = new StockGood<>("sword", "minecraft:iron_sword", true, 5, 0, 0, true, 1);
		assertEquals(0, moved(ExportRules.surplus(List.of(sword), ExportRules.EMPTY, new Reserves(3, 0), 0, id -> java.util.OptionalDouble.of(2.0), 27), "sword"));
		assertEquals(ExportRule.NEVER, ExportRules.EMPTY.ruleFor("minecraft:iron_sword", true, false, Reserves.DEFAULT));
		var sold = ExportRules.surplus(List.of(sword), ExportRules.EMPTY.with("minecraft:iron_sword", ExportRule.SELL_ALL), Reserves.DEFAULT, 0,
				id -> java.util.OptionalDouble.of(2.0), 27);
		assertEquals(5, moved(sold, "sword"), "the player may still choose to sell gear");
	}

	@Test
	void mostValuablePerSlotFirstWhenTheChestIsFull() {
		List<StockGood<String>> stock = List.of(good("cobblestone", 64 * 3 + 64), good("diamond", 64 + 10), good("oak_log", 64 * 2 + 64));
		var l = plan(stock, ExportRules.EMPTY.with("minecraft:diamond", ExportRule.keep(64)), 0, 2);
		assertEquals(10, moved(l, "diamond"), "diamonds first");
		assertEquals(64, moved(l, "oak_log"), "then logs (8 to an emerald) before cobblestone");
		assertEquals(0, moved(l, "cobblestone"));
		assertEquals(2, ExportRules.slotsUsed(l));
	}

	@Test
	void claimedVariantAndValuelessGoodsStay() {
		StockGood<String> claimed = new StockGood<>("cobblestone", "minecraft:cobblestone", true, 100, 80, 0, false, 64);
		StockGood<String> renamed = new StockGood<>("renamed", "minecraft:oak_log", false, 500, 0, 0, false, 64);
		StockGood<String> none = good("bedrock", 500);
		var l = plan(List.of(claimed, renamed, none), ExportRules.EMPTY.with("minecraft:cobblestone", ExportRule.SELL_ALL), 0, 27);
		assertEquals(20, moved(l, "cobblestone"), "claims of builds and cooks are never moved");
		assertEquals(0, moved(l, "renamed"));
		assertEquals(0, moved(l, "bedrock"));
	}

	@Test
	void rulesKeepTheirOrderAndClampOnRead() {
		ExportRules r = ExportRules.EMPTY.with("minecraft:a", ExportRule.keep(5)).with("minecraft:b", ExportRule.NEVER);
		assertEquals(Map.of("minecraft:a", ExportRule.keep(5), "minecraft:b", ExportRule.NEVER), r.byItem());
		assertEquals(ExportRule.keep(dev.villageheart.core.Balance.MAX_ITEM_RESERVE), ExportRule.clamped(ExportRule.Kind.KEEP, 1_000_000));
		assertEquals(r.with("minecraft:a", null).byItem().keySet(), java.util.Set.of("minecraft:b"), "null resets to the default");
	}
}
