package dev.villageheart.core.history;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The village's numbers over time (#139): one row per recorded dawn, oldest first, the last {@link Balance#HISTORY_DAYS} kept. The rows stay
 * in the order they were recorded, whatever their day numbers say: {@code /time set day} turns the day back and must not lose them. Saved on
 * the claim under the flat optional key {@code history}. Immutable.
 *
 * @param marks how far the counters were at the last row, so nothing is counted twice; empty before the first row
 */
public record VillageHistory(List<HistoryRow> rows, Optional<Marks> marks) {
	public static final VillageHistory EMPTY = new VillageHistory(List.of(), Optional.empty());

	/**
	 * The village's running counters as the last row saw them.
	 *
	 * @param deaths  {@code DeathLog.inClaimLogged}
	 * @param trip    the number of the last caravan trip whose result was counted, 0 for none
	 * @param raidDay {@code ThreatState.lastRaidEndDay}
	 * @param siegeDay {@code ThreatState.lastSiegeDay}
	 */
	public record Marks(long deaths, long trip, int raidDay, int siegeDay) {}

	public VillageHistory {
		Objects.requireNonNull(marks, "marks");
		rows = List.copyOf(rows.size() <= Balance.HISTORY_DAYS ? rows : rows.subList(rows.size() - Balance.HISTORY_DAYS, rows.size()));
	}

	public boolean isEmpty() { return rows.isEmpty() && marks.isEmpty(); }

	public VillageHistory add(HistoryRow row, Marks now) {
		List<HistoryRow> next = new ArrayList<>(rows);
		next.add(row);
		return new VillageHistory(next, Optional.of(now));
	}
}
