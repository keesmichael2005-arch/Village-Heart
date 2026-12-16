package dev.villageheart.core.market;

import dev.villageheart.core.heart.HeartLimits;
import dev.villageheart.core.heart.TradeView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.Function;

/**
 * Builds the Trade tab's view from the saved caravan (caravans #91). The price list is the village's own goods (stock on hand first, most
 * first), then the items with a rule of their own, then (phase 2, so a contract can be posted for goods the village has none of) the other
 * towns' trade goods at stock 0; only items with a value. The contracts: the towns' offers and the accepted ones, and the posted ones. Pure.
 */
public final class TradeViewBuilder {
	private TradeViewBuilder() {}

	/** One kind of goods on hand: id, count, whether it is food or gear (for the default rule). */
	public record OnHand(String id, long count, boolean food, boolean gear) {}

	public static TradeView build(CaravanState s, Function<String, OptionalDouble> value, List<OnHand> stock, Reserves defaults, int merchants,
			int guards, int merchantLevel, int slotsPerMerchant, Function<Listing, Integer> slotsOf) {
		return build(s, value, stock, defaults, merchants, guards, merchantLevel, slotsPerMerchant, slotsOf,
				(item, count) -> (int) ((count + 63) / 64));
	}

	/** {@code itemSlots}: chest slots that many of an item take (for the posted contracts' goods). */
	public static TradeView build(CaravanState s, Function<String, OptionalDouble> value, List<OnHand> stock, Reserves defaults, int merchants,
			int guards, int merchantLevel, int slotsPerMerchant, Function<Listing, Integer> slotsOf, java.util.function.ToIntBiFunction<String, Long> itemSlots) {
		int phase = merchants == 0 && s.clock().phase() != CaravanClock.Phase.AWAY ? 0 : switch (s.clock().phase()) {
			case IDLE -> 0;
			case PREP -> 1;
			case AWAY -> 2;
		};
		Map<String, OnHand> byId = new LinkedHashMap<>();
		for (OnHand o : stock) byId.merge(o.id(), o, (a, b) -> new OnHand(a.id(), a.count() + b.count(), a.food() || b.food(), a.gear() || b.gear()));
		List<OnHand> rows = new ArrayList<>(byId.values());
		rows.sort(Comparator.comparingLong((OnHand o) -> -o.count()).thenComparing(OnHand::id));
		java.util.Set<String> listed = new java.util.HashSet<>(byId.keySet());
		for (String id : s.rules().byItem().keySet()) if (listed.add(id)) rows.add(new OnHand(id, 0, false, false));
		for (TradePool.Good g : TradePool.all()) if (listed.add(g.item())) rows.add(new OnHand(g.item(), 0, false, g.maxStack() == 1));
		List<TradeView.PriceRow> prices = new ArrayList<>();
		int more = 0;
		for (OnHand o : rows) {
			OptionalDouble v = value.apply(o.id());
			if (v.isEmpty()) continue;
			if (prices.size() >= HeartLimits.MAX_TRADE_PRICES) {
				more++;
				continue;
			}
			double base = v.getAsDouble();
			LivingPrices p = s.prices();
			int arrow = switch (p.arrow(o.id(), base)) {
				case FLAT -> 0;
				case UP -> 1;
				case DOWN -> 2;
			};
			int tag = tagCode(p.tag(o.id()));
			ExportRule own = s.rules().byItem().get(o.id());
			int rule;
			int keep;
			if (own != null) {
				rule = own.kind() == ExportRule.Kind.NEVER ? 2 : 1;
				keep = own.keep();
			} else if (o.gear()) {
				rule = 4;
				keep = 0;
			} else if (o.food()) {
				rule = 3;
				keep = defaults.foodDays();
			} else {
				rule = 0;
				keep = defaults.itemReserve();
			}
			prices.add(new TradeView.PriceRow(HeartLimits.cut(o.id(), HeartLimits.MAX_ID), o.count(), p.price(o.id(), base), arrow, tag, rule, keep));
		}
		List<TradeView.OfferRow> offers = new ArrayList<>();
		for (Listing l : s.listings().listings()) {
			if (offers.size() >= HeartLimits.MAX_TRADE_OFFERS) break;
			offers.add(new TradeView.OfferRow(l.id(), HeartLimits.cut(l.town(), HeartLimits.MAX_NAME), HeartLimits.cut(l.item(), HeartLimits.MAX_ID), l.count(),
					l.price(), s.shopping().contains(l.id()), tagCode(s.prices().tag(l.item()))));
		}
		int used = 0, cost = 0;
		for (int id : s.shopping()) {
			var l = s.listings().byId(id);
			if (l.isEmpty()) continue;
			used += slotsOf.apply(l.get());
			cost += l.get().price();
		}
		long nextLeaving = s.clock().trip() + 1;
		for (PostedContract p : s.contracts().fillingOn(s.clock().phase() == CaravanClock.Phase.AWAY ? s.clock().trip() : nextLeaving)) {
			used += itemSlots.applyAsInt(p.item(), (long) p.open());
		}
		List<TradeView.RumourRow> rumours = new ArrayList<>();
		for (TownEvent e : s.prices().events()) {
			if (rumours.size() >= HeartLimits.MAX_TRADE_RUMOURS) break;
			rumours.add(new TradeView.RumourRow(HeartLimits.cut(e.town(), HeartLimits.MAX_NAME), HeartLimits.cut(e.item(), HeartLimits.MAX_ID), e.kind() == TownEvent.Kind.GLUT));
		}
		TradeView.LastTrip last = s.lastResult().map(r -> new TradeView.LastTrip(r.trip(), r.itemsSold(), r.emeralds(), r.imports().size(), r.robbed(), r.guarded(),
				r.dropped().size(), r.contractRewards(), r.contractCharges(), r.postedItems())).orElse(TradeView.LastTrip.NONE);
		List<TradeView.ContractRow> contracts = new ArrayList<>();
		for (Contract c : s.contracts().accepted()) if (contracts.size() < HeartLimits.MAX_TRADE_CONTRACTS) contracts.add(row(c, true));
		for (Contract c : s.contracts().offers()) if (contracts.size() < HeartLimits.MAX_TRADE_CONTRACTS) contracts.add(row(c, false));
		List<TradeView.PostedRow> posted = new ArrayList<>();
		for (PostedContract p : s.contracts().posted()) {
			if (posted.size() >= HeartLimits.MAX_TRADE_POSTED) break;
			OptionalDouble v = value.apply(p.item());
			double now = v.isPresent() ? s.prices().price(p.item(), v.getAsDouble()) : 0;
			posted.add(new TradeView.PostedRow(p.id(), HeartLimits.cut(p.item(), HeartLimits.MAX_ID), p.count(), p.held(), p.dueTrip(), p.filled(), now,
					p.cancellable(s.clock().trip())));
		}
		return new TradeView(phase, s.clock().daysLeft(), s.clock().nextTrip(), merchants, s.sendGuard(), guards,
				(int) Math.round(LivingPrices.fee(merchantLevel) * 1000), prices, more, offers, used, merchants * slotsPerMerchant, cost, rumours, last,
				contracts, posted);
	}

	/** The tag as the view carries it: 0 none, 1 Sale, 2 Flooded, 3 In demand. */
	private static int tagCode(LivingPrices.Tag t) {
		return switch (t) {
			case NONE -> 0;
			case SALE -> 1;
			case FLOODED -> 2;
			case IN_DEMAND -> 3;
		};
	}

	private static TradeView.ContractRow row(Contract c, boolean accepted) {
		List<TradeView.GoodRow> goods = new ArrayList<>();
		for (Contract.Good g : c.goods()) {
			if (goods.size() >= HeartLimits.MAX_CONTRACT_GOODS) break;
			goods.add(new TradeView.GoodRow(HeartLimits.cut(g.item(), HeartLimits.MAX_ID), g.count(), g.delivered()));
		}
		return new TradeView.ContractRow(c.id(), accepted, HeartLimits.cut(c.town(), HeartLimits.MAX_NAME), c.difficulty().ordinal(), goods, c.reward(), c.dueTrip());
	}
}
