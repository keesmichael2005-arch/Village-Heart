package dev.villageheart.core.raid;

import dev.villageheart.core.room.Pos;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** #118: walking about inside the shelter room. Stub: the rules come in the next commit. */
public final class ShelterStroll {
	private ShelterStroll() {}

	public static List<Pos> cells(Set<Long> interior) { return List.of(); }

	public static Optional<Pos> next(List<Pos> cells, Pos me, int roll) { return Optional.empty(); }

	public static boolean closeDoor(boolean open, boolean sheltering, boolean someoneInTheDoorway) { return false; }
}
