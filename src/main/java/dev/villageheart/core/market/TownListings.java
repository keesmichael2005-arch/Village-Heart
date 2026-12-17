package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Tier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * The import catalogue of one cycle (caravans #91, step 3): what 4-6 made-up rival towns put in their caravan chests, 6-12 goods each (more
 * with a higher-level merchant). Seeded from the world seed and the cycle. Half the common raws (alternating halves by cycle) are always
 * listed, so any common raw can be bought within two cycles; the rest is drawn by weight. Rare goods only for a Town or a level 3 merchant.
 * A listing's price is what buying its goods would cost at the living price when it was listed. Immutable.
 */
public record TownListings(long cycle, List<Listing> listings) {
	private static final long SALT = 0x1157_1265L;

	/** Total emeralds to buy {@code count} of {@code item} now; empty when the item has no value. */
	@FunctionalInterface
	public interface Cost {
		OptionalDouble of(String item, int count);
	}

	public TownListings {
		listings = List.copyOf(listings);
	}

	public static final TownListings EMPTY = new TownListings(0, List.of());

	public static TownListings roll(long worldSeed, long cycle, Tier tier, int merchantLevel, Cost cost) {
		SplittableRandom rng = TownNames.rng(worldSeed, cycle, SALT);
		boolean rare = tier == Tier.TOWN || merchantLevel >= 3;
		int towns = Balance.CARAVAN_TOWNS_MIN + rng.nextInt(Balance.CARAVAN_TOWNS_MAX - Balance.CARAVAN_TOWNS_MIN + 1);
		List<String> names = TownNames.pick(rng, towns);
		int extra = Math.max(0, Math.min(merchantLevel, 3) - 1) * Balance.CARAVAN_GOODS_PER_LEVEL;
		int[] size = new int[towns];
		for (int t = 0; t < towns; t++) size[t] = Balance.CARAVAN_GOODS_MIN + rng.nextInt(Balance.CARAVAN_GOODS_MAX - Balance.CARAVAN_GOODS_MIN + 1) + extra;

		List<List<String>> goods = new ArrayList<>();
		for (int t = 0; t < towns; t++) goods.add(new ArrayList<>());
		// the guaranteed half of the commons, spread over the towns
		List<String> commons = TradePool.ids(TradePool.Rarity.COMMON);
		List<String> sure = new ArrayList<>();
		for (int i = 0; i < commons.size(); i++) if (Math.floorMod(i + cycle, 2) == 0) sure.add(commons.get(i));
		shuffle(sure, rng);
		int t = 0;
		for (String item : sure) {
			for (int tries = 0; tries < towns && goods.get(t).size() >= size[t]; tries++) t = (t + 1) % towns;
			if (goods.get(t).size() >= size[t]) break;
			goods.get(t).add(item);
			t = (t + 1) % towns;
		}
		// the rest by weight
		List<TradePool.Good> pool = new ArrayList<>();
		for (TradePool.Good g : TradePool.all()) if (g.rarity() != TradePool.Rarity.RARE || rare) pool.add(g);
		for (int i = 0; i < towns; i++) {
			List<String> mine = goods.get(i);
			int guard = 0;
			while (mine.size() < size[i] && guard++ < 500) {
				String item = weighted(pool, rng).item();
				if (!mine.contains(item)) mine.add(item);
			}
		}
		List<Listing> out = new ArrayList<>();
		int id = 0;
		for (int i = 0; i < towns; i++) {
			for (String item : goods.get(i)) {
				TradePool.Good g = TradePool.good(item).orElseThrow();
				OptionalDouble one = cost.of(item, 1);
				if (one.isEmpty() || !(one.getAsDouble() > 0)) continue;
				double target = Balance.CARAVAN_LISTING_EMERALDS_MIN + rng.nextDouble() * (Balance.CARAVAN_LISTING_EMERALDS_MAX - Balance.CARAVAN_LISTING_EMERALDS_MIN);
				int count = (int) Math.round(target / one.getAsDouble());
				count = Math.max(1, Math.min(g.maxStack(), count));
				if (g.maxStack() == 64 && count > 16) count = Math.min(64, (count + 4) / 8 * 8);
				OptionalDouble total = cost.of(item, count);
				if (total.isEmpty()) continue;
				int price = (int) Math.max(1, Math.ceil(total.getAsDouble() - 1e-9));
				out.add(new Listing(id++, names.get(i), item, count, price));
			}
		}
		return new TownListings(cycle, out);
	}

	private static TradePool.Good weighted(List<TradePool.Good> pool, SplittableRandom rng) {
		int total = 0;
		for (TradePool.Good g : pool) total += weight(g);
		int r = rng.nextInt(total);
		for (TradePool.Good g : pool) {
			r -= weight(g);
			if (r < 0) return g;
		}
		return pool.get(pool.size() - 1);
	}

	private static int weight(TradePool.Good g) {
		return switch (g.rarity()) {
			case COMMON -> 3;
			case UNCOMMON -> 2;
			case RARE -> 1;
		};
	}

	private static <T> void shuffle(List<T> list, SplittableRandom rng) {
		for (int i = list.size() - 1; i > 0; i--) java.util.Collections.swap(list, i, rng.nextInt(i + 1));
	}

	public Optional<Listing> byId(int id) {
		for (Listing l : listings) if (l.id() == id) return Optional.of(l);
		return Optional.empty();
	}

	/** The catalogue after these listings were bought. */
	public TownListings without(Collection<Integer> ids) {
		Set<Integer> gone = new HashSet<>(ids);
		List<Listing> left = new ArrayList<>();
		for (Listing l : listings) if (!gone.contains(l.id())) left.add(l);
		return new TownListings(cycle, left);
	}
}
