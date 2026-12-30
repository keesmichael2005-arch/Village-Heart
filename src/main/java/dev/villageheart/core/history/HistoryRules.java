package dev.villageheart.core.history;

import dev.villageheart.core.market.TripResult;
import dev.villageheart.core.people.Origin;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.Person;
import dev.villageheart.core.people.Remembered;
import dev.villageheart.core.siege.ThreatState;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/** How a dawn's facts become a row of the village's history (#139). */
public final class HistoryRules {
	private HistoryRules() {}

	/**
	 * The village at a dawn. {@code day} is the dawn's day index, which is the number of the day that just ended (day 1 is index 0). The
	 * raid and siege days count game time, not the day clock, so they are only ever compared with themselves.
	 *
	 * @param foodDaysTenths -1 when there is nobody to feed
	 */
	public record Dawn(long day, int population, int workers, int babies, int foodDaysTenths, int treasury, int wageBill, People people,
			long deathsLogged, Optional<TripResult> lastTrip, int lastRaidEndDay, int lastSiegeDay, OptionalInt appeal, OptionalInt mood) {}

	/**
	 * The history with this dawn's row. The first row (a new village, or an old save) only notes where the counters stand: what they counted
	 * before is not that day's, so its deaths and caravan emeralds are not recorded.
	 */
	public static VillageHistory record(VillageHistory h, Dawn d) {
		Optional<VillageHistory.Marks> before = h.marks();
		long trip = d.lastTrip().map(TripResult::trip).orElse(0L);
		Map<Series, Integer> v = new EnumMap<>(Series.class);
		v.put(Series.POPULATION, d.population());
		v.put(Series.WORKERS, d.workers());
		v.put(Series.FOOD_DAYS, d.foodDaysTenths());
		v.put(Series.TREASURY, d.treasury());
		v.put(Series.BABIES, d.babies());
		v.put(Series.WAGES, d.wageBill());
		v.put(Series.BIRTHS, came(h, d, Origin.BORN, Series.BIRTHS));
		v.put(Series.SETTLERS, came(h, d, Origin.ARRIVED, Series.SETTLERS));
		d.appeal().ifPresent(a -> v.put(Series.APPEAL, a));
		d.mood().ifPresent(m -> v.put(Series.MOOD, m));
		before.ifPresent(m -> {
			v.put(Series.DEATHS, (int) Math.max(0, Math.min(Integer.MAX_VALUE, d.deathsLogged() - m.deaths())));
			v.put(Series.CARAVAN, trip == m.trip() ? 0 : d.lastTrip().map(t -> t.emeralds() + t.contractRewards()).orElse(0));
		});
		boolean raid = before.isPresent() && d.lastRaidEndDay() != ThreatState.NO_DAY && d.lastRaidEndDay() != before.get().raidDay();
		boolean siege = before.isPresent() && d.lastSiegeDay() != ThreatState.NO_DAY && d.lastSiegeDay() != before.get().siegeDay();
		return h.add(new HistoryRow(d.day(), raid, siege, v),
				new VillageHistory.Marks(d.deathsLogged(), trip, d.lastRaidEndDay(), d.lastSiegeDay()));
	}

	/**
	 * How many villagers came this way ({@code origin}) since the row before, living or remembered, by the first day in the book of people.
	 * When the clock was set back and a day comes round again, those already counted for it are taken off.
	 */
	private static int came(VillageHistory h, Dawn d, Origin origin, Series series) {
		long last = h.rows().isEmpty() ? d.day() - 1 : h.rows().get(h.rows().size() - 1).day();
		long from = last < d.day() ? last : d.day() - 1; // the days after `from`, up to the one that ended
		int n = 0;
		for (Person p : d.people().living().values()) if (cameIn(p, origin, from, d.day())) n++;
		for (Remembered r : d.people().remembered()) if (cameIn(r.person(), origin, from, d.day())) n++;
		for (HistoryRow r : h.rows()) if (r.day() > from && r.day() <= d.day()) n -= r.value(series).orElse(0);
		return Math.max(0, n);
	}

	private static boolean cameIn(Person p, Origin origin, long from, long to) {
		return p.origin() == origin && p.firstDay() > from && p.firstDay() <= to;
	}
}
