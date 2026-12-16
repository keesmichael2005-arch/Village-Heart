package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecs.HEART_LOCATION;
import static dev.villageheart.world.VillageCodecs.UUID_STRING;
import static dev.villageheart.world.VillageCodecs.lenientList;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.market.AwayVillager;
import dev.villageheart.core.market.CaravanClock;
import dev.villageheart.core.market.CaravanState;
import dev.villageheart.core.market.Cargo;
import dev.villageheart.core.market.ExportRule;
import dev.villageheart.core.market.ExportRules;
import dev.villageheart.core.market.Listing;
import dev.villageheart.core.market.LivingPrices;
import dev.villageheart.core.market.TownEvent;
import dev.villageheart.core.market.TownListings;
import dev.villageheart.core.market.Trip;
import dev.villageheart.core.market.TripResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The claim's {@code caravan} key (caravans #91, step 5). Every field is optional with the fresh caravan's value as default; every list drops
 * an unreadable entry (one WARN) and keeps the rest; a broken trip, clock or result reads as absent. Enums are saved by name.
 */
public final class CaravanCodecs {
	private CaravanCodecs() {}

	private static <T> DataResult<T> safe(Supplier<T> make) {
		try {
			return DataResult.success(make.get());
		} catch (RuntimeException e) {
			return DataResult.error(() -> "Invalid caravan entry: " + e.getMessage());
		}
	}

	private static <E extends Enum<E>> Codec<E> byName(Class<E> type) {
		return Codec.STRING.comapFlatMap(s -> {
			try {
				return DataResult.success(Enum.valueOf(type, s.toUpperCase(Locale.ROOT)));
			} catch (IllegalArgumentException e) {
				return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": " + s);
			}
		}, Enum::name);
	}

	public static final Codec<CaravanClock> CLOCK = RecordCodecBuilder.<CaravanClock>create(i -> i.group(
			byName(CaravanClock.Phase.class).optionalFieldOf("phase", CaravanClock.Phase.IDLE).forGetter(CaravanClock::phase),
			Codec.LONG.optionalFieldOf("last_day").forGetter(c -> c.lastDay() == Long.MIN_VALUE ? Optional.empty() : Optional.of(c.lastDay())),
			Codec.INT.optionalFieldOf("days_away", 0).forGetter(CaravanClock::daysAway),
			Codec.LONG.optionalFieldOf("trip", 0L).forGetter(CaravanClock::trip)
	).apply(i, (phase, last, away, trip) -> new CaravanClock(phase, last.orElse(Long.MIN_VALUE), Math.max(0, Math.min(away, dev.villageheart.core.Balance.CARAVAN_TRIP_DAYS)),
			Math.max(0, trip))));

	private record RawRule(String item, ExportRule.Kind kind, int keep) {}

	private static final Codec<RawRule> RULE = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("item").forGetter(RawRule::item),
			byName(ExportRule.Kind.class).fieldOf("kind").forGetter(RawRule::kind),
			Codec.INT.optionalFieldOf("keep", 0).forGetter(RawRule::keep)
	).apply(i, RawRule::new));

	/** Export rules in the order the player set them; out-of-range numbers are clamped; a repeated item keeps its first rule. */
	public static final Codec<ExportRules> RULES = RecordCodecBuilder.<List<RawRule>>create(i -> i.group(
			lenientList(RULE).optionalFieldOf("items", List.of()).forGetter(l -> l)
	).apply(i, l -> l)).xmap(list -> {
		Map<String, ExportRule> m = new LinkedHashMap<>();
		for (RawRule r : list) m.putIfAbsent(r.item(), ExportRule.clamped(r.kind(), r.keep()));
		return new ExportRules(m);
	}, rules -> {
		List<RawRule> out = new ArrayList<>();
		rules.byItem().forEach((item, rule) -> out.add(new RawRule(item, rule.kind(), rule.keep())));
		return out;
	});

	private record Pressure(String item, double p) {}

	private static final Codec<Pressure> PRESSURE = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("item").forGetter(Pressure::item),
			Codec.DOUBLE.fieldOf("p").forGetter(Pressure::p)
	).apply(i, Pressure::new));

	private static final Codec<Map<String, Double>> PRESSURES = lenientList(PRESSURE).xmap(list -> {
		Map<String, Double> m = new LinkedHashMap<>();
		double max = dev.villageheart.core.Balance.CARAVAN_PRESSURE_MAX;
		for (Pressure p : list) if (Double.isFinite(p.p())) m.putIfAbsent(p.item(), Math.max(-max, Math.min(max, p.p())));
		return m;
	}, m -> {
		List<Pressure> out = new ArrayList<>();
		m.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> out.add(new Pressure(e.getKey(), e.getValue())));
		return out;
	});

	private record RawEvent(String town, String item, TownEvent.Kind kind, double factor) {}

	public static final Codec<TownEvent> EVENT = RecordCodecBuilder.<RawEvent>create(i -> i.group(
			Codec.STRING.fieldOf("town").forGetter(RawEvent::town),
			Codec.STRING.fieldOf("item").forGetter(RawEvent::item),
			byName(TownEvent.Kind.class).fieldOf("kind").forGetter(RawEvent::kind),
			Codec.DOUBLE.fieldOf("factor").forGetter(RawEvent::factor)
	).apply(i, RawEvent::new)).comapFlatMap(r -> safe(() -> new TownEvent(r.town(), r.item(), r.kind(), r.factor())),
			e -> new RawEvent(e.town(), e.item(), e.kind(), e.factor()));

	public static final Codec<LivingPrices> PRICES = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.optionalFieldOf("cycle", 0L).forGetter(LivingPrices::cycle),
			PRESSURES.optionalFieldOf("pressure", Map.of()).forGetter(LivingPrices::pressure),
			PRESSURES.optionalFieldOf("pressure_then", Map.of()).forGetter(LivingPrices::pressureThen),
			lenientList(EVENT).optionalFieldOf("events", List.of()).forGetter(LivingPrices::events),
			lenientList(EVENT).optionalFieldOf("events_then", List.of()).forGetter(LivingPrices::eventsThen)
	).apply(i, LivingPrices::new));

	private record RawListing(int id, String town, String item, int count, int price) {}

	public static final Codec<Listing> LISTING = RecordCodecBuilder.<RawListing>create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(RawListing::id),
			Codec.STRING.fieldOf("town").forGetter(RawListing::town),
			Codec.STRING.fieldOf("item").forGetter(RawListing::item),
			Codec.INT.fieldOf("count").forGetter(RawListing::count),
			Codec.INT.fieldOf("price").forGetter(RawListing::price)
	).apply(i, RawListing::new)).comapFlatMap(r -> safe(() -> new Listing(r.id(), r.town(), r.item(), r.count(), r.price())),
			l -> new RawListing(l.id(), l.town(), l.item(), l.count(), l.price()));

	public static final Codec<TownListings> LISTINGS = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.optionalFieldOf("cycle", 0L).forGetter(TownListings::cycle),
			lenientList(LISTING).optionalFieldOf("listings", List.of()).forGetter(TownListings::listings)
	).apply(i, TownListings::new));

	private record RawCargo(dev.villageheart.core.HeartLocation chest, String item, long count) {}

	public static final Codec<Cargo> CARGO = RecordCodecBuilder.<RawCargo>create(i -> i.group(
			HEART_LOCATION.fieldOf("chest").forGetter(RawCargo::chest),
			Codec.STRING.fieldOf("item").forGetter(RawCargo::item),
			Codec.LONG.fieldOf("count").forGetter(RawCargo::count)
	).apply(i, RawCargo::new)).comapFlatMap(r -> safe(() -> new Cargo(r.chest(), r.item(), r.count())), c -> new RawCargo(c.chest(), c.item(), c.count()));

	public static final Codec<Trip> TRIP = RecordCodecBuilder.<Trip>create(i -> i.group(
			Codec.LONG.fieldOf("number").forGetter(Trip::number),
			HEART_LOCATION.fieldOf("spot").forGetter(Trip::spot),
			lenientList(CARGO).optionalFieldOf("cargo", List.of()).forGetter(Trip::cargo),
			Codec.LONG.optionalFieldOf("items_sold", 0L).forGetter(Trip::itemsSold),
			Codec.INT.optionalFieldOf("emeralds", 0).forGetter(Trip::emeralds),
			lenientList(LISTING).optionalFieldOf("imports", List.of()).forGetter(Trip::imports),
			Codec.INT.optionalFieldOf("paid", 0).forGetter(Trip::paid),
			Codec.BOOL.optionalFieldOf("robbed", false).forGetter(Trip::robbed),
			Codec.INT.optionalFieldOf("guards", 0).forGetter(Trip::guards)
	).apply(i, (n, spot, cargo, sold, em, imports, paid, robbed, guards) -> new Trip(n, spot, cargo, Math.max(0, sold), Math.max(0, em), imports,
			Math.max(0, paid), robbed, Math.max(0, guards))));

	private record RawAway(java.util.UUID villager, AwayVillager.Role role, Optional<String> data) {}

	public static final Codec<AwayVillager> AWAY = RecordCodecBuilder.<RawAway>create(i -> i.group(
			UUID_STRING.fieldOf("villager").forGetter(RawAway::villager),
			byName(AwayVillager.Role.class).fieldOf("role").forGetter(RawAway::role),
			Codec.STRING.optionalFieldOf("data").forGetter(RawAway::data)
	).apply(i, RawAway::new)).xmap(r -> new AwayVillager(r.villager(), r.role(), r.data()), a -> new RawAway(a.villager(), a.role(), a.data()));

	public static final Codec<TripResult> RESULT = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("trip").forGetter(TripResult::trip),
			Codec.LONG.optionalFieldOf("items_sold", 0L).forGetter(TripResult::itemsSold),
			Codec.INT.optionalFieldOf("emeralds", 0).forGetter(TripResult::emeralds),
			lenientList(LISTING).optionalFieldOf("imports", List.of()).forGetter(TripResult::imports),
			Codec.INT.optionalFieldOf("paid", 0).forGetter(TripResult::paid),
			Codec.BOOL.optionalFieldOf("robbed", false).forGetter(TripResult::robbed),
			Codec.BOOL.optionalFieldOf("guarded", false).forGetter(TripResult::guarded),
			lenientList(LISTING).optionalFieldOf("dropped", List.of()).forGetter(TripResult::dropped)
	).apply(i, TripResult::new));

	/** The whole caravan. A repeated away villager keeps its first entry. */
	public static final Codec<CaravanState> CARAVAN = RecordCodecBuilder.create(i -> i.group(
			CLOCK.lenientOptionalFieldOf("clock", CaravanClock.initial()).forGetter(CaravanState::clock),
			RULES.lenientOptionalFieldOf("rules", ExportRules.EMPTY).forGetter(CaravanState::rules),
			lenientList(Codec.INT).optionalFieldOf("shopping", List.of()).forGetter(CaravanState::shopping),
			Codec.BOOL.optionalFieldOf("send_guard", true).forGetter(CaravanState::sendGuard),
			PRICES.lenientOptionalFieldOf("prices", LivingPrices.initial()).forGetter(CaravanState::prices),
			LISTINGS.lenientOptionalFieldOf("listings", TownListings.EMPTY).forGetter(CaravanState::listings),
			TRIP.lenientOptionalFieldOf("trip").forGetter(CaravanState::trip),
			lenientList(AWAY).optionalFieldOf("away", List.of()).forGetter(CaravanState::away),
			RESULT.lenientOptionalFieldOf("last_result").forGetter(CaravanState::lastResult),
			Codec.DOUBLE.optionalFieldOf("change", 0.0).forGetter(CaravanState::change)
	).apply(i, (clock, rules, shopping, guard, prices, listings, trip, away, last, change) -> {
		Map<java.util.UUID, AwayVillager> unique = new LinkedHashMap<>();
		for (AwayVillager a : away) unique.putIfAbsent(a.villager(), a);
		return new CaravanState(clock, rules, shopping, guard, prices, listings, trip, new ArrayList<>(unique.values()), last, change);
	}));
}
