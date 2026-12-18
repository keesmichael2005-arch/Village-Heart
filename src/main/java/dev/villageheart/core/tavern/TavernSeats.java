package dev.villageheart.core.tavern;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Which goer has which index at one tavern on one day (#116): the first to come takes the lowest free index and keeps it all evening
 * ({@link TavernEvening#spotFor} turns the index into a table spot, or none). A new day starts afresh. Runtime only: after a reload the goers
 * claim again.
 */
public final class TavernSeats {
	private final Map<UUID, Integer> byGoer = new HashMap<>();
	private long day = Long.MIN_VALUE;

	public int claim(UUID goer, long today) {
		if (today != day) {
			byGoer.clear();
			day = today;
		}
		Integer have = byGoer.get(goer);
		if (have != null) return have;
		Set<Integer> taken = new HashSet<>(byGoer.values());
		int i = 0;
		while (taken.contains(i)) i++;
		byGoer.put(goer, i);
		return i;
	}

	public void release(UUID goer) { byGoer.remove(goer); }

	public int size() { return byGoer.size(); }
}
