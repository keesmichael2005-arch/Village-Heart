package dev.villageheart.core.tavern;

import dev.villageheart.core.Balance;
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

	public int claim(UUID goer, long today) { return claim(goer, today, (a, b) -> 0, Integer.MAX_VALUE); }

	/**
	 * Villager lives (#132): with how each pair gets on ({@code score}, -100 to +100) and {@code spots} spots round the tables
	 * ({@link Balance#TAVERN_SPOTS_PER_TABLE} a table, so the table of an index is about {@code index / 4}). A goer sits at its best seated
	 * friend's table when a spot is free there, else at the lowest free spot of a table where nobody it dislikes sits. When every table with a
	 * free spot has someone it dislikes it gets no spot (an index past the spots: it mills about in the room).
	 */
	public int claim(UUID goer, long today, java.util.function.ToIntBiFunction<UUID, UUID> score, int spots) {
		if (today != day) {
			byGoer.clear();
			day = today;
		}
		Integer have = byGoer.get(goer);
		if (have != null) return have;
		Set<Integer> taken = new HashSet<>(byGoer.values());
		int per = Balance.TAVERN_SPOTS_PER_TABLE;
		int pick = -1;
		// the best friend already seated, when its table has a free spot and no dislike
		UUID best = null;
		int bestScore = Balance.RELATION_FRIEND - 1;
		for (UUID other : byGoer.keySet()) {
			int sc = score.applyAsInt(goer, other);
			if (sc > bestScore && byGoer.get(other) < spots) {
				best = other;
				bestScore = sc;
			}
		}
		if (best != null) {
			int t = byGoer.get(best) / per;
			if (tableFits(goer, t, score)) pick = freeAt(t, taken, spots);
		}
		for (int i = 0; pick < 0 && i < spots; i++) {
			if (!taken.contains(i) && tableFits(goer, i / per, score)) pick = i;
		}
		if (pick < 0) {
			// no spot: past the spots, unique
			int i = Math.max(spots, 0);
			while (taken.contains(i)) i++;
			pick = i;
		}
		byGoer.put(goer, pick);
		return pick;
	}

	private boolean tableFits(UUID goer, int table, java.util.function.ToIntBiFunction<UUID, UUID> score) {
		int per = Balance.TAVERN_SPOTS_PER_TABLE;
		for (Map.Entry<UUID, Integer> e : byGoer.entrySet()) {
			if (e.getValue() / per == table && score.applyAsInt(goer, e.getKey()) <= Balance.RELATION_DISLIKE) return false;
		}
		return true;
	}

	private static int freeAt(int table, Set<Integer> taken, int spots) {
		int per = Balance.TAVERN_SPOTS_PER_TABLE;
		for (int i = table * per; i < (table + 1) * per && i < spots; i++) if (!taken.contains(i)) return i;
		return -1;
	}

	/** The other goers seated at this goer's table tonight (none when it has no spot). */
	public java.util.List<UUID> tablemates(UUID goer) {
		Integer mine = byGoer.get(goer);
		java.util.List<UUID> out = new java.util.ArrayList<>();
		if (mine == null) return out;
		int per = Balance.TAVERN_SPOTS_PER_TABLE;
		for (Map.Entry<UUID, Integer> e : byGoer.entrySet()) {
			if (!e.getKey().equals(goer) && e.getValue() / per == mine / per) out.add(e.getKey());
		}
		return out;
	}

	public void release(UUID goer) { byGoer.remove(goer); }

	public int size() { return byGoer.size(); }
}
