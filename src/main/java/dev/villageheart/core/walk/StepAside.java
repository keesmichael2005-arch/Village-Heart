package dev.villageheart.core.walk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;

/**
 * Where somebody who stands still in a walker's way (a villager, an iron golem or a wandering trader idling in a doorway) is asked to step
 * to (#26). Only cells it can get to on foot count: reached from its own cell over the walk map's moves, at most {@link #MAX_MOVES} of
 * them, never into a door, a gate or a ladder (an idler is not counted on to open one: a golem cannot, and a villager in a fenced yard would
 * stay inside), water or a cave, nor a blocked cell. A spot must be off the walker's way: at least {@link #OFF_WAY_MIN} blocks (flat) from
 * every cell of it and from the walker. Best first: at least {@link #OFF_WAY} off the way, then the fewest moves (a short step), then the
 * farthest off the way, then the farthest from the walker. Pure rules: the glue ({@code WalkTo}) checks the best few with the idler's own
 * pathfinder (its size, whether it opens doors) and asks it to walk to the first it can reach; with none, it is not asked.
 */
public final class StepAside {
	/** A spot is at most this many moves from the idler's cell. */
	public static final int MAX_MOVES = 5;
	/** A spot this far (flat, between cell centres) from every cell of the way leaves the walker room even beside a golem. */
	public static final double OFF_WAY = 2.0;
	/** Never nearer the way than this. */
	public static final double OFF_WAY_MIN = 1.5;

	private StepAside() {}

	/**
	 * @param map     the walk map
	 * @param from    the idler's cell (packed with {@link WalkMap#cell})
	 * @param wx      the walker's position (flat), wz likewise
	 * @param way     the walker's way ahead: the cells it stands in and is about to walk (packed)
	 * @param blocked cells to keep off
	 * @return the spots, best first; empty when there is none
	 */
	public static List<Long> spots(WalkMap map, long from, double wx, double wz, List<Long> way, LongPredicate blocked) {
		Map<Long, Integer> moves = new HashMap<>();
		ArrayDeque<Long> open = new ArrayDeque<>();
		moves.put(from, 0);
		open.add(from);
		while (!open.isEmpty()) {
			long c = open.poll();
			int d = moves.get(c);
			if (d >= MAX_MOVES) continue;
			map.moves(Trail.unpackX(c), Trail.unpackY(c), Trail.unpackZ(c), n -> {
				if (moves.containsKey(n) || blocked.test(n)) return;
				Ground k = map.kind(Trail.unpackX(n), Trail.unpackY(n), Trail.unpackZ(n));
				if (k == Ground.DOOR || k == Ground.GATE || k == Ground.LADDER || k == Ground.WATER || k == Ground.CAVE) return;
				moves.put(n, d + 1);
				open.add(n);
			});
		}
		List<Candidate> out = new ArrayList<>();
		for (Map.Entry<Long, Integer> e : moves.entrySet()) {
			long c = e.getKey();
			if (c == from) continue;
			double cx = Trail.unpackX(c) + 0.5, cz = Trail.unpackZ(c) + 0.5;
			double off = Math.hypot(cx - wx, cz - wz);
			for (long w : way) off = Math.min(off, Math.hypot(cx - (Trail.unpackX(w) + 0.5), cz - (Trail.unpackZ(w) + 0.5)));
			if (off < OFF_WAY_MIN) continue;
			out.add(new Candidate(c, e.getValue(), off, Math.hypot(cx - wx, cz - wz)));
		}
		out.sort(Comparator.comparing((Candidate k) -> k.off() < OFF_WAY)
				.thenComparingInt(Candidate::moves)
				.thenComparing(Candidate::off, Comparator.reverseOrder())
				.thenComparing(Candidate::fromWalker, Comparator.reverseOrder())
				.thenComparingLong(Candidate::cell));
		List<Long> cells = new ArrayList<>(out.size());
		for (Candidate k : out) cells.add(k.cell());
		return cells;
	}

	private record Candidate(long cell, int moves, double off, double fromWalker) {}
}
