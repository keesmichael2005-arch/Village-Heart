package dev.villageheart.core.worker;

import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Which open neighbour of a block a villager stands on. The caller has already dropped the blocked sides. Ties keep the
 * earlier entry, so the caller lists them in a stable order.
 */
public final class StandChoice {
	private StandChoice() {}

	public static Optional<Pos> nearest(List<Pos> open, Pos from) {
		Pos best = null;
		long bestD = Long.MAX_VALUE;
		for (Pos p : open) {
			long d = dist2(from, p);
			if (d < bestD) {
				best = p;
				bestD = d;
			}
		}
		return Optional.ofNullable(best);
	}

	/**
	 * The cells a worker may stand in to reach a chest at {@code box}: its four sides (north, east, south, west) at its own height, then
	 * the four sides one block lower, and so on down to {@code reachBelow} blocks lower. A chest stacked on another one is reached from
	 * the floor beside the stack (#76). {@link #nearest} to the chest prefers the higher layers.
	 */
	public static List<Pos> chestSides(Pos box, int reachBelow) {
		List<Pos> out = new ArrayList<>(4 * (reachBelow + 1));
		for (int drop = 0; drop <= reachBelow; drop++) {
			int y = box.y() - drop;
			out.add(new Pos(box.x(), y, box.z() - 1));
			out.add(new Pos(box.x() + 1, y, box.z()));
			out.add(new Pos(box.x(), y, box.z() + 1));
			out.add(new Pos(box.x() - 1, y, box.z()));
		}
		return out;
	}

	/**
	 * The cells above a worker's head that must be open for it to reach a chest from {@code stand}: the column beside the chest from two
	 * blocks above the feet up to the chest's height. Empty when the chest is at most one block higher than the feet (the worker's own two
	 * cells reach it).
	 */
	public static List<Pos> reachOver(Pos stand, Pos box) {
		List<Pos> out = new ArrayList<>();
		for (int y = stand.y() + 2; y <= box.y(); y++) out.add(new Pos(stand.x(), y, stand.z()));
		return out;
	}

	private static long dist2(Pos a, Pos b) {
		long dx = (long) a.x() - b.x(), dy = (long) a.y() - b.y(), dz = (long) a.z() - b.z();
		return dx * dx + dy * dy + dz * dz;
	}
}
