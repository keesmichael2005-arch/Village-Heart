package dev.villageheart.core.path;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;
import java.util.Set;

/** Path cost for a hired walk. Preference is cheaper, never a hard rail. On-duty guards pay 1 per cell. */
public final class PathCost {
	private PathCost() {}

	public static int cell(boolean preferPath, boolean pathCell) {
		if (!preferPath || pathCell) return 1;
		return Balance.PATH_GRASS_COST;
	}

	public static int route(Iterable<Pos> cells, Set<Long> pathCells, boolean preferPath) {
		int n = 0;
		for (Pos p : cells) n += cell(preferPath, pathCells.contains(p.pack()));
		return n;
	}
}
