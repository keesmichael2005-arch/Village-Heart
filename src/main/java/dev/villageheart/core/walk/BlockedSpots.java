package dev.villageheart.core.walk;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Columns a hop failed on: the planner goes round them until they expire ({@code WALK_BLOCKED_TICKS} after they were marked). */
public final class BlockedSpots {
	private final Map<Long, Long> until = new HashMap<>();
	private long nextPrune = Long.MIN_VALUE;

	public void block(int x, int z, long now, long ticks) { until.put(column(x, z), now + ticks); }

	public boolean blocked(int x, int z, long now) {
		Long t = until.get(column(x, z));
		return t != null && t > now;
	}

	/** Same, for a column packed with {@link #column}. */
	public boolean blocked(long column, long now) {
		Long t = until.get(column);
		return t != null && t > now;
	}

	public int size() { return until.size(); }

	public void clear() { until.clear(); }

	/** Drops the expired spots, at most once every 200 ticks. */
	public void prune(long now) {
		if (now < nextPrune) return;
		nextPrune = now + 200;
		for (Iterator<Long> it = until.values().iterator(); it.hasNext();) if (it.next() <= now) it.remove();
	}

	public static long column(int x, int z) { return ((long) x << 32) | (z & 0xFFFFFFFFL); }
}
