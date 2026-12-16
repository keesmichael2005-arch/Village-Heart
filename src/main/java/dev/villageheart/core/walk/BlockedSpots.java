package dev.villageheart.core.walk;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Cells a hop failed on: the planner goes round them until they expire ({@code WALK_BLOCKED_TICKS} after they were marked). The columns
 * they are in are kept too, so a test can ask about a column.
 */
public final class BlockedSpots {
	private final Map<Long, Long> cells = new HashMap<>();
	private final Map<Long, Long> columns = new HashMap<>();
	private long nextPrune = Long.MIN_VALUE;

	/** Marks the cell with its feet at (x, y, z) blocked for {@code ticks}. */
	public void block(int x, int y, int z, long now, long ticks) {
		cells.put(WalkMap.cell(x, y, z), now + ticks);
		columns.merge(column(x, z), now + ticks, Math::max);
	}

	/** True when the cell (packed with {@link WalkMap#cell}) is blocked. */
	public boolean blockedCell(long cell, long now) {
		Long t = cells.get(cell);
		return t != null && t > now;
	}

	public boolean blocked(int x, int y, int z, long now) { return blockedCell(WalkMap.cell(x, y, z), now); }

	/** True when any cell of the column (packed with {@link #column}) is blocked. */
	public boolean blocked(long column, long now) {
		Long t = columns.get(column);
		return t != null && t > now;
	}

	/** How many cells are marked (expired ones too, until pruned). */
	public int size() { return cells.size(); }

	public void clear() {
		cells.clear();
		columns.clear();
	}

	/** Drops the expired spots, at most once every 200 ticks. */
	public void prune(long now) {
		if (now < nextPrune) return;
		nextPrune = now + 200;
		for (Iterator<Long> it = cells.values().iterator(); it.hasNext();) if (it.next() <= now) it.remove();
		for (Iterator<Long> it = columns.values().iterator(); it.hasNext();) if (it.next() <= now) it.remove();
	}

	public static long column(int x, int z) { return ((long) x << 32) | (z & 0xFFFFFFFFL); }
}
