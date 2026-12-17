package dev.villageheart.core.heart;

import java.util.List;
import java.util.Objects;

/**
 * What the Heart's Trade tab shows (caravans #91): the caravan's state, the guard switch, the village's goods with their living price,
 * arrow, tag and export rule, this cycle's town listings (with the shopping list), the rumours and the last trip. Records, lists, strings
 * and primitives only, so {@code equals} is the refresh dedupe. Empty for a viewer who may not see details. Phase 2 adds the contracts: the
 * towns' offers and the accepted ones, and the village's posted contracts.
 *
 * @param phase 0 no caravan (no merchant), 1 prep day (leaves at the next start of work), 2 away
 */
public record TradeView(int phase, int daysLeft, long nextTrip, int merchants, boolean sendGuard, int guards, int feePerMille,
		List<PriceRow> prices, int morePrices, List<OfferRow> offers, int slotsUsed, int slotsMax, int shoppingCost, List<RumourRow> rumours,
		LastTrip last, List<ContractRow> contracts, List<PostedRow> posted) {
	public static final TradeView EMPTY = new TradeView(0, 0, 0, 0, true, 0, 0, List.of(), 0, List.of(), 0, 0, 0, List.of(), LastTrip.NONE, List.of(),
			List.of());

	public TradeView {
		prices = List.copyOf(prices);
		offers = List.copyOf(offers);
		rumours = List.copyOf(rumours);
		Objects.requireNonNull(last, "last");
		contracts = List.copyOf(contracts);
		posted = List.copyOf(posted);
	}

	/**
	 * One item. {@code price} in emeralds per item; {@code arrow} 0 flat, 1 up, 2 down; {@code tag} 0 none, 1 Sale, 2 Flooded, 3 In demand;
	 * {@code rule} 0 default keep, 1 the player's Keep N, 2 Never, 3 food days (default), 4 gear (default Never); {@code keep} N or days.
	 */
	public record PriceRow(String item, long stock, double price, int arrow, int tag, int rule, int keep) {}

	/**
	 * One town listing; {@code onList} when it is on the shopping list; {@code tag} the item's price tag this cycle, as in {@link PriceRow}
	 * (display only: a listing on Sale was listed cheap).
	 */
	public record OfferRow(int id, String town, String item, int count, int price, boolean onList, int tag) {}

	/** A rival town's event this cycle: a glut (Sale) or a shortage (In demand). */
	public record RumourRow(String town, String item, boolean glut) {}

	/** The last trip; {@code trip} 0 = none yet. Contracts: rewards paid, charges taken, goods the posted contracts brought home. */
	public record LastTrip(long trip, long itemsSold, int emeralds, int imports, boolean robbed, boolean guarded, int dropped, int contractRewards,
			int contractCharges, long postedItems) {
		public static final LastTrip NONE = new LastTrip(0, 0, 0, 0, false, false, 0, 0, 0, 0);
	}

	/** One good of a contract: how many are asked and how many have arrived. */
	public record GoodRow(String item, int count, int delivered) {}

	/**
	 * A town's contract: on offer, or accepted by the village. {@code difficulty} 0 easy, 1 medium, 2 hard; due on caravan {@code dueTrip}.
	 */
	public record ContractRow(int id, boolean accepted, String town, int difficulty, List<GoodRow> goods, int reward, long dueTrip) {
		public ContractRow {
			goods = List.copyOf(goods);
		}
	}

	/**
	 * A contract the village posted: {@code count} of {@code item}, {@code held} emeralds held for it, filled so far, due on caravan
	 * {@code dueTrip}; today's price per item; whether it can still be cancelled (no caravan has left since it was posted).
	 */
	public record PostedRow(int id, String item, int count, int held, long dueTrip, int filled, double priceNow, boolean cancellable) {}
}
