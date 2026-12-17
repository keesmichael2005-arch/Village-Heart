package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Tier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Caravans step 3: what the rival towns put in their own caravan chests, per cycle (#91). */
class TownListingsTest {
	static final LivingPrices P = LivingPrices.initial();
	static final ItemValues V = ItemValues.RAW_ONLY;

	static TownListings roll(long seed, long cycle, Tier tier, int level) {
		return TownListings.roll(seed, cycle, tier, level, (item, n) -> java.util.OptionalDouble.of(P.buy(item, base(item), n).emeralds()));
	}

	/** The raw table, and a stand-in for made goods (no recipes in a unit test). */
	static double base(String item) { return V.value(item).orElse(0.2); }

	@Test
	void theSameSeedAndCycleGiveTheSameListings() {
		assertEquals(roll(7, 3, Tier.VILLAGE, 1), roll(7, 3, Tier.VILLAGE, 1));
		assertNotEquals(roll(7, 3, Tier.VILLAGE, 1), roll(7, 4, Tier.VILLAGE, 1));
		assertNotEquals(roll(7, 3, Tier.VILLAGE, 1), roll(8, 3, Tier.VILLAGE, 1));
	}

	@Test
	void fourToSixTownsEachWithSixToTwelveGoods() {
		for (long c = 1; c <= 30; c++) {
			TownListings l = roll(11, c, Tier.VILLAGE, 1);
			Map<String, Integer> perTown = new HashMap<>();
			Set<Integer> ids = new HashSet<>();
			for (Listing x : l.listings()) {
				perTown.merge(x.town(), 1, Integer::sum);
				assertTrue(ids.add(x.id()), "ids are unique");
				assertTrue(x.count() >= 1 && x.count() <= TradePool.good(x.item()).orElseThrow().maxStack(), "one stack at most: " + x);
				assertTrue(x.price() >= 1, "a listing costs at least one emerald: " + x);
			}
			assertTrue(perTown.size() >= 4 && perTown.size() <= 6, "towns: " + perTown);
			for (int n : perTown.values()) assertTrue(n >= 6 && n <= 12, "goods per town: " + perTown);
			assertEquals(c, l.cycle());
		}
		// a level 3 merchant sees more goods
		int lvl1 = 0, lvl3 = 0;
		for (long c = 1; c <= 30; c++) {
			lvl1 += roll(11, c, Tier.TOWN, 1).listings().size();
			lvl3 += roll(11, c, Tier.TOWN, 3).listings().size();
		}
		assertTrue(lvl3 > lvl1, lvl3 + " > " + lvl1);
	}

	@Test
	void theTierGatesRareGoods() {
		boolean rareInVillage = false, rareInTown = false, rareAtLevel3 = false;
		for (long c = 1; c <= 60; c++) {
			for (Listing x : roll(5, c, Tier.VILLAGE, 1).listings()) rareInVillage |= TradePool.good(x.item()).orElseThrow().rarity() == TradePool.Rarity.RARE;
			for (Listing x : roll(5, c, Tier.TOWN, 1).listings()) rareInTown |= TradePool.good(x.item()).orElseThrow().rarity() == TradePool.Rarity.RARE;
			for (Listing x : roll(5, c, Tier.VILLAGE, 3).listings()) rareAtLevel3 |= TradePool.good(x.item()).orElseThrow().rarity() == TradePool.Rarity.RARE;
		}
		assertFalse(rareInVillage, "no diamonds for a Village with a level 1 merchant");
		assertTrue(rareInTown);
		assertTrue(rareAtLevel3);
	}

	@Test
	void commonRawsAppearInMostCycles() {
		List<String> commons = TradePool.ids(TradePool.Rarity.COMMON);
		assertTrue(commons.size() >= 30);
		Map<String, Integer> seen = new HashMap<>();
		Set<String> previous = Set.of();
		for (long c = 1; c <= 40; c++) {
			Set<String> now = new HashSet<>();
			for (Listing x : roll(99, c, Tier.VILLAGE, 1).listings()) now.add(x.item());
			for (String item : commons) {
				if (now.contains(item)) seen.merge(item, 1, Integer::sum);
				if (c > 1) assertTrue(now.contains(item) || previous.contains(item), item + " was missing two cycles in a row at " + c);
			}
			previous = now;
		}
		for (String item : commons) assertTrue(seen.getOrDefault(item, 0) >= 20, item + " in " + seen.get(item) + " of 40 cycles");
	}

	@Test
	void aBoughtListingIsGone() {
		TownListings l = roll(3, 1, Tier.VILLAGE, 1);
		Listing first = l.listings().get(0);
		TownListings after = l.without(Set.of(first.id()));
		assertTrue(after.byId(first.id()).isEmpty());
		assertEquals(l.listings().size() - 1, after.listings().size());
		assertEquals(l.byId(l.listings().get(1).id()), after.byId(l.listings().get(1).id()));
	}

	@Test
	void aSaleMakesTheListingCheaper() {
		// the price of a listing is the living price of its goods when the towns listed them
		Listing x = roll(3, 1, Tier.VILLAGE, 1).listings().get(0);
		double base = base(x.item());
		double fair = P.buy(x.item(), base, x.count()).emeralds();
		assertEquals((int) Math.max(1, Math.ceil(fair - 1e-9)), x.price());
	}
}
