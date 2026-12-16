package dev.villageheart.core.market;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything the caravan saves with the claim (caravans #91, key {@code caravan}): the cycle, the player's export rules, shopping list and
 * guard switch, the living prices, this cycle's town listings, the trip on the road, the villagers away with it, the last trip's result and
 * the fraction of an emerald carried to the next sale. Belongs to the village: a new claim starts with {@link #initial()}. Immutable.
 */
public record CaravanState(CaravanClock clock, ExportRules rules, List<Integer> shopping, boolean sendGuard, LivingPrices prices,
		TownListings listings, Optional<Trip> trip, List<AwayVillager> away, Optional<TripResult> lastResult, double change) {
	public CaravanState {
		Objects.requireNonNull(clock, "clock");
		Objects.requireNonNull(rules, "rules");
		Objects.requireNonNull(prices, "prices");
		Objects.requireNonNull(listings, "listings");
		Objects.requireNonNull(trip, "trip");
		Objects.requireNonNull(lastResult, "lastResult");
		shopping = List.copyOf(new java.util.LinkedHashSet<>(shopping));
		away = List.copyOf(away);
		if (!(change >= 0 && change < 1)) change = 0;
	}

	public static CaravanState initial() {
		return new CaravanState(CaravanClock.initial(), ExportRules.EMPTY, List.of(), true, LivingPrices.initial(), TownListings.EMPTY, Optional.empty(),
				List.of(), Optional.empty(), 0);
	}

	public CaravanState withClock(CaravanClock c) { return new CaravanState(c, rules, shopping, sendGuard, prices, listings, trip, away, lastResult, change); }

	public CaravanState withRules(ExportRules r) { return new CaravanState(clock, r, shopping, sendGuard, prices, listings, trip, away, lastResult, change); }

	public CaravanState withShopping(List<Integer> s) { return new CaravanState(clock, rules, s, sendGuard, prices, listings, trip, away, lastResult, change); }

	public CaravanState withSendGuard(boolean g) { return new CaravanState(clock, rules, shopping, g, prices, listings, trip, away, lastResult, change); }

	public CaravanState withPrices(LivingPrices p) { return new CaravanState(clock, rules, shopping, sendGuard, p, listings, trip, away, lastResult, change); }

	public CaravanState withListings(TownListings l) { return new CaravanState(clock, rules, shopping, sendGuard, prices, l, trip, away, lastResult, change); }

	public CaravanState withTrip(Optional<Trip> t) { return new CaravanState(clock, rules, shopping, sendGuard, prices, listings, t, away, lastResult, change); }

	public CaravanState withAway(List<AwayVillager> a) { return new CaravanState(clock, rules, shopping, sendGuard, prices, listings, trip, a, lastResult, change); }

	public CaravanState withLastResult(Optional<TripResult> r) { return new CaravanState(clock, rules, shopping, sendGuard, prices, listings, trip, away, r, change); }

	public CaravanState withChange(double c) { return new CaravanState(clock, rules, shopping, sendGuard, prices, listings, trip, away, lastResult, c); }

	public boolean isAway(UUID villager) {
		for (AwayVillager a : away) if (a.villager().equals(villager)) return true;
		return false;
	}

	public Optional<AwayVillager> awayEntry(UUID villager) {
		for (AwayVillager a : away) if (a.villager().equals(villager)) return Optional.of(a);
		return Optional.empty();
	}

	/** The away list with this villager's entry replaced. */
	public CaravanState replaceAway(AwayVillager entry) {
		List<AwayVillager> next = new ArrayList<>();
		for (AwayVillager a : away) next.add(a.villager().equals(entry.villager()) ? entry : a);
		return withAway(next);
	}

	/** Toggles a listing on the shopping list (appended at the bottom). */
	public CaravanState toggleShopping(int listingId) {
		List<Integer> next = new ArrayList<>(shopping);
		if (!next.remove(Integer.valueOf(listingId))) next.add(listingId);
		return withShopping(next);
	}
}
