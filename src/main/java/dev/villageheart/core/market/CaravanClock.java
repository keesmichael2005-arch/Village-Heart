package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The caravan's 4-day cycle (caravans #91, step 4). At the start of work ({@link Balance#WORK_START}) on a new day index: a village with a
 * merchant and no caravan has a PREP day; the next such morning the caravan DEPARTs; it is away {@link Balance#CARAVAN_TRIP_DAYS} days and
 * RETURNs on the morning of the 4th day, which is also the next PREP day. A day change counts the days that passed going forward and one
 * day going back ({@code /time set} back), like the M22 ledger's {@code !=}. With no merchant a prep day ends without a trip. Immutable.
 * {@code trip} is the number of the last trip that left (0 = none yet).
 */
public record CaravanClock(Phase phase, long lastDay, int daysAway, long trip) {
	public enum Phase { IDLE, PREP, AWAY }

	public enum Event { PREP, DEPART, RETURN }

	/** The clock after a tick, what happened, and how many days passed (0 when the day did not change). */
	public record Step(CaravanClock next, List<Event> events, long elapsedDays) {
		public Step {
			events = List.copyOf(events);
		}
	}

	public CaravanClock {
		Objects.requireNonNull(phase, "phase");
		if (daysAway < 0 || trip < 0) throw new IllegalArgumentException("bad clock: " + daysAway + ", " + trip);
	}

	public static CaravanClock initial() { return new CaravanClock(Phase.IDLE, Long.MIN_VALUE, 0, 0); }

	/** The trip that leaves next (while at home), or the trip that is away. */
	public long nextTrip() { return phase == Phase.AWAY ? trip : trip + 1; }

	/** Days until the caravan is back (while away), else 0. */
	public int daysLeft() { return phase == Phase.AWAY ? Math.max(0, Balance.CARAVAN_TRIP_DAYS - daysAway) : 0; }

	public Step step(long dayTime, boolean hasMerchants) {
		long day = Math.floorDiv(dayTime, (long) Balance.DAY_TICKS);
		long phaseOfDay = Math.floorMod(dayTime, (long) Balance.DAY_TICKS);
		if (phaseOfDay < Balance.WORK_START || day == lastDay) return new Step(this, List.of(), 0);
		long elapsed = lastDay == Long.MIN_VALUE || day < lastDay ? 1 : day - lastDay;
		List<Event> events = new ArrayList<>();
		CaravanClock next = switch (phase) {
			case IDLE -> {
				if (hasMerchants) events.add(Event.PREP);
				yield new CaravanClock(hasMerchants ? Phase.PREP : Phase.IDLE, day, 0, trip);
			}
			case PREP -> {
				if (!hasMerchants) yield new CaravanClock(Phase.IDLE, day, 0, trip);
				events.add(Event.DEPART);
				yield new CaravanClock(Phase.AWAY, day, 0, trip + 1);
			}
			case AWAY -> {
				long away = Math.min(Balance.CARAVAN_TRIP_DAYS, daysAway + elapsed);
				if (away < Balance.CARAVAN_TRIP_DAYS) yield new CaravanClock(Phase.AWAY, day, (int) away, trip);
				events.add(Event.RETURN);
				if (hasMerchants) events.add(Event.PREP);
				yield new CaravanClock(hasMerchants ? Phase.PREP : Phase.IDLE, day, 0, trip);
			}
		};
		return new Step(next, events, elapsed);
	}

	/** Back home at once (the Heart was broken mid-trip): idle, nothing away. */
	public CaravanClock home() { return new CaravanClock(Phase.IDLE, lastDay, 0, trip); }
}
