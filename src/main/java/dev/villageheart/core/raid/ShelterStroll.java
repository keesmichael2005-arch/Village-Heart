package dev.villageheart.core.raid;

import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * #118 (Kees, 2026-12-18): a sheltering villager is not frozen at the bed: it walks about inside the room it sheltered in, from one floor
 * cell of the room to another, and never out of it. The door stays shut while villagers shelter, unless someone is in the doorway.
 */
public final class ShelterStroll {
	private ShelterStroll() {}

	/** As {@link #cells(Set, Set)} with no furniture. */
	public static List<Pos> cells(Set<Long> interior) { return cells(interior, Set.of()); }

	/**
	 * The cells a villager walks to: an air cell of the room with an air cell of the room above it and none below (the floor), never on or in a
	 * piece of furniture (a bed, a chest, a workstation: {@code furniture}, packed): a sheltering villager walks about the floor, it does not
	 * climb onto the bed.
	 */
	public static List<Pos> cells(Set<Long> interior, Set<Long> furniture) {
		List<Pos> out = new ArrayList<>();
		for (long packed : interior) {
			Pos p = Pos.unpack(packed);
			if (furniture.contains(packed) || furniture.contains(new Pos(p.x(), p.y() - 1, p.z()).pack())) continue;
			if (!interior.contains(new Pos(p.x(), p.y() + 1, p.z()).pack())) continue;
			if (interior.contains(new Pos(p.x(), p.y() - 1, p.z()).pack())) continue;
			out.add(p);
		}
		out.sort(Comparator.comparingInt(Pos::y).thenComparingInt(Pos::x).thenComparingInt(Pos::z));
		return out;
	}

	/** The next cell to walk to: another cell of the room, picked by {@code roll}; empty when there is no other. */
	public static Optional<Pos> next(List<Pos> cells, Pos me, int roll) {
		List<Pos> others = new ArrayList<>();
		for (Pos c : cells) if (!c.equals(me)) others.add(c);
		if (others.isEmpty()) return Optional.empty();
		return Optional.of(others.get(Math.floorMod(roll, others.size())));
	}

	/** Close the room's door: it is open, villagers shelter there, and nobody stands in the doorway (one still coming in). */
	public static boolean closeDoor(boolean open, boolean sheltering, boolean someoneInTheDoorway) {
		return open && sheltering && !someoneInTheDoorway;
	}
}
