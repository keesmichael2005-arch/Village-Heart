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
 * first), then the items with a rule of their own; only items with a value. Pure.
 */
public final class TradeViewBuilder {
	private TradeViewBuilder() {}

	/** One kind of goods on hand: id, count, whether it is food or gear (for the default rule). */
	public record OnHand(String id, long count, boolean food, boolean gear) {}

	public static TradeView build(CaravanState s, Function<String, OptionalDouble> value, List<OnHand> stock, Reserves defaults, int merchants,
			int guards, int merchantLevel, int slotsPerMerchant, Function<Listing, Integer> slotsOf) {
		int phase = merchants == 0 && s.clock().phase() != CaravanClock.Phase.AWAY ? 0 : switch (s.clock().phase()) {
			case IDLE -> 0;
			case PREP -> 1;
			case AWAY -> 2;
		};
		Map<String, OnHand> byId = new LinkedHashMap<>();
		for (OnHand o : stock) byId.merge(o.id(), o, (a, b) -> new OnHand(a.id(), a.count() + b.count(), a.food() || b.food(), a.gear() || b.gear()));
		List<OnHand> rows = new ArrayList<>(byId.values());
		rows.sort(Comparator.comparingLong((OnHand o) -> -o.count()).thenComparing(OnHand::id));
		for (String id : s.rules().byItem().keySet()) if (!byId.containsKey(id)) rows.add(new OnHand(id, 0, false, false));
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
			int tag = switch (p.tag(o.id())) {
				case NONE -> 0;
				case SALE -> 1;
				case FLOODED -> 2;
				case IN_DEMAND -> 3;
			};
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
					l.price(), s.shopping().contains(l.id())));
		}
		int used = 0, cost = 0;
		for (int id : s.shopping()) {
			var l = s.listings().byId(id);
			if (l.isEmpty()) continue;
			used += slotsOf.apply(l.get());
			cost += l.get().price();
		}
		List<TradeView.RumourRow> rumours = new ArrayList<>();
		for (TownEvent e : s.prices().events()) {
			if (rumours.size() >= HeartLimits.MAX_TRADE_RUMOURS) break;
			rumours.add(new TradeView.RumourRow(HeartLimits.cut(e.town(), HeartLimits.MAX_NAME), HeartLimits.cut(e.item(), HeartLimits.MAX_ID), e.kind() == TownEvent.Kind.GLUT));
		}
		TradeView.LastTrip last = s.lastResult().map(r -> new TradeView.LastTrip(r.trip(), r.itemsSold(), r.emeralds(), r.imports().size(), r.robbed(), r.guarded(),
				r.dropped().size())).orElse(TradeView.LastTrip.NONE);
		return new TradeView(phase, s.clock().daysLeft(), s.clock().nextTrip(), merchants, s.sendGuard(), guards,
				(int) Math.round(LivingPrices.fee(merchantLevel) * 1000), prices, more, offers, used, merchants * slotsPerMerchant, cost, rumours, last);
	}
}
