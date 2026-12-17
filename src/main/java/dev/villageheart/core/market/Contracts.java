package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Tier;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;

/**
 * The contract rules (caravans #91, phase 2, step 9). Offers: {@link dev.villageheart.core.Balance#CARAVAN_CONTRACT_OFFERS} per cycle, rolled
 * from the world seed and the cycle like the listings, one difficulty per tier. Settlement at a caravan's return: deliveries count, finished
 * and due contracts pay or charge, posted contracts fill by their offered price against today's price, and closed posted contracts give
 * back the unfilled money. Pure.
 */
public final class Contracts {
	private Contracts() {}

	private static final long SALT = 0xC0_47_2AC7L;

	/** How the caravan of a trip came home: with its goods, robbed (nothing delivered, nothing brought home), or it never left. */
	public enum Arrival { ARRIVED, ROBBED, NONE }

	/** Contract goods a caravan carried. */
	public record Delivery(int contract, String item, long count) {}

	/** An accepted contract settled at this return, and what it paid (FULL, PART) or charged (MISSED). */
	public record Settled(int contract, Contract.Outcome outcome, int emeralds) {}

	/** Goods a posted contract filled at this return. */
	public record Fill(int posted, String item, int count) {}

	/**
	 * The return's contract result: the book and prices after it, the emeralds paid in rewards, charged for missed contracts, and given back
	 * from closed posted contracts; what was settled and what was filled.
	 */
	public record Settlement(ContractBook book, LivingPrices prices, int rewards, int charges, int refunds, List<Settled> settled, List<Fill> fills) {
		public Settlement {
			settled = List.copyOf(settled);
			fills = List.copyOf(fills);
		}
	}

	/**
	 * This cycle's offers. {@code cycle} is the trip the offers are rolled for (the next caravan to leave); an offer is due on the caravan
	 * 2 or 3 trips ahead of now. {@code price} is today's living price per item; {@code obscure} the extra blocks a Town's hard contracts may
	 * ask for (valued, stackable to 64, not trade goods), in a fixed order.
	 */
	public static List<Contract> offers(long worldSeed, long cycle, Tier tier, Function<String, OptionalDouble> price, List<String> obscure) {
		SplittableRandom rng = TownNames.rng(worldSeed, cycle, SALT);
		Contract.Difficulty d = Contract.Difficulty.of(tier);
		int level = d.ordinal();
		List<String> pool = new ArrayList<>();
		switch (d) {
			case EASY -> pool.addAll(TradePool.ids(TradePool.Rarity.COMMON));
			case MEDIUM -> {
				pool.addAll(TradePool.ids(TradePool.Rarity.COMMON));
				pool.addAll(TradePool.ids(TradePool.Rarity.UNCOMMON));
			}
			case HARD -> {
				pool.addAll(TradePool.ids(TradePool.Rarity.UNCOMMON));
				pool.addAll(TradePool.ids(TradePool.Rarity.RARE));
				pool.addAll(obscure);
			}
		}
		List<String> towns = TownNames.pick(rng, Balance.CARAVAN_CONTRACT_OFFERS);
		List<Contract> out = new ArrayList<>();
		for (int i = 0; i < Balance.CARAVAN_CONTRACT_OFFERS; i++) {
			int min = Balance.contractGoodsMin(level), max = Balance.contractGoodsMax(level);
			int n = min + rng.nextInt(max - min + 1);
			Set<String> used = new LinkedHashSet<>();
			List<Contract.Good> goods = new ArrayList<>();
			for (int tries = 0; goods.size() < n && tries < 200; tries++) {
				// a Town's first good is an obscure block
				List<String> from = d == Contract.Difficulty.HARD && goods.isEmpty() && !obscure.isEmpty() ? obscure : pool;
				if (from.isEmpty()) break;
				String item = from.get(rng.nextInt(from.size()));
				double target = Balance.contractGoodEmeraldsMin(level) + rng.nextDouble() * (Balance.contractGoodEmeraldsMax(level) - Balance.contractGoodEmeraldsMin(level));
				if (used.contains(item)) continue;
				OptionalDouble p = price.apply(item);
				if (p.isEmpty() || !(p.getAsDouble() > 0)) continue;
				int stack = TradePool.good(item).map(TradePool.Good::maxStack).orElse(64);
				int count = (int) Math.max(1, Math.min((long) stack * Balance.CARAVAN_CONTRACT_MAX_STACKS, Math.round(target / p.getAsDouble())));
				if (stack == 64 && count > 16) count = Math.min(stack * Balance.CARAVAN_CONTRACT_MAX_STACKS, (count + 4) / 8 * 8);
				used.add(item);
				goods.add(new Contract.Good(item, count, count * p.getAsDouble(), 0));
			}
			if (goods.isEmpty()) continue;
			double worth = 0;
			for (Contract.Good g : goods) worth += g.worth();
			int reward = (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.ceil(worth * Balance.contractReward(level) - 1e-9)));
			int ahead = Balance.CARAVAN_CONTRACT_AHEAD_MIN + rng.nextInt(Balance.CARAVAN_CONTRACT_AHEAD_MAX - Balance.CARAVAN_CONTRACT_AHEAD_MIN + 1);
			int id = (int) Math.floorMod(cycle * Balance.CARAVAN_CONTRACT_OFFERS + i, (long) Integer.MAX_VALUE);
			out.add(new Contract(id, towns.get(i % towns.size()), d, goods, reward, Math.max(1, cycle + ahead - 1)));
		}
		return out;
	}

	/** The share of what is open that one return fills, for an offer of {@code offerEach} per item at today's {@code priceNow}. */
	public static double fillShare(double offerEach, double priceNow, boolean rare) {
		if (!(offerEach > 0)) return 0;
		if (!(priceNow > 0)) return 1;
		double r = offerEach / (priceNow * (rare ? Balance.CARAVAN_POSTED_RARE_PREMIUM : 1.0));
		if (r >= 1 - 1e-12) return 1;
		return Math.pow(r, Balance.CARAVAN_POSTED_FILL_EXPONENT);
	}

	/** Rare goods (the Town-tier trade goods) fill slower. */
	public static boolean rare(String item) {
		return TradePool.good(item).map(g -> g.rarity() == TradePool.Rarity.RARE).orElse(false);
	}

	/** Settles the contracts at the return of caravan {@code trip}. {@code base} is each item's base value (for its living price). */
	public static Settlement settle(ContractBook book, long trip, Arrival arrival, List<Delivery> deliveries, LivingPrices prices,
			Function<String, OptionalDouble> base) {
		int rewards = 0, charges = 0, refunds = 0;
		List<Settled> settled = new ArrayList<>();
		List<Fill> fills = new ArrayList<>();
		// the offered contracts: what arrived counts, then the finished and the due ones close
		List<Contract> open = new ArrayList<>();
		for (Contract c0 : book.accepted()) {
			Contract c = c0;
			if (arrival == Arrival.ARRIVED) for (Delivery d : deliveries) if (d.contract() == c.id()) c = c.deliver(d.item(), d.count());
			if (c.complete()) {
				rewards += c.reward();
				settled.add(new Settled(c.id(), Contract.Outcome.FULL, c.reward()));
			} else if (c.dueTrip() <= trip) {
				if (c.share() > 0) {
					int pay = c.partPay();
					rewards += pay;
					settled.add(new Settled(c.id(), Contract.Outcome.PART, pay));
				} else {
					charges += c.charge();
					settled.add(new Settled(c.id(), Contract.Outcome.MISSED, c.charge()));
				}
			} else {
				open.add(c);
			}
		}
		// the posted contracts: each fills by its offer against today's price, then the filled and the due ones close
		List<PostedContract> still = new ArrayList<>();
		for (PostedContract p0 : book.posted()) {
			PostedContract p = p0;
			if (arrival != Arrival.NONE && p.fillsOn(trip)) {
				OptionalDouble b = base.apply(p.item());
				double now = b.isPresent() ? prices.price(p.item(), b.getAsDouble()) : 0;
				double share = fillShare(p.each(), now, rare(p.item()));
				int n = share >= 1 ? p.open() : (int) Math.floor(p.open() * share + 1e-9);
				if (n > 0) {
					p = p.fill(n);
					fills.add(new Fill(p.id(), p.item(), n));
					if (b.isPresent()) prices = prices.buy(p.item(), b.getAsDouble(), n).after();
				}
			}
			if (p.open() == 0 || p.dueTrip() <= trip) refunds += p.refund();
			else still.add(p);
		}
		ContractBook after = new ContractBook(book.offers(), open, still, book.nextPostId());
		return new Settlement(after, prices, rewards, charges, refunds, settled, fills);
	}
}
