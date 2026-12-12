package dev.villageheart.core.ranch;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.BlockView;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.GroundWalk;
import dev.villageheart.core.room.Pos;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Finds the pen a Pen marker hangs on (#61). The marker is on a fence post (or a wall); the pen is the ground on one side of it that a
 * walker cannot leave: fences, fence gates, walls, solid blocks two high and drops deeper than a walker climbs close it, with no gaps. The
 * side behind the post is tried first (the player usually hangs the marker from outside), then the marker's own side, then the two
 * others. The first side whose walk closes within {@link Balance#PEN_MAX_AREA} floor blocks is the pen.
 */
public final class PenScanner {
	private PenScanner() {}

	/**
	 * @param fencedIn  a pen was found
	 * @param floor     its columns (column key to the feet cell); empty when not fenced in
	 * @param notLoaded a cell the scan could not see (no verdict this time), or null
	 */
	public record PenScan(boolean fencedIn, Map<Long, Pos> floor, @Nullable Pos notLoaded) {
		public int area() { return floor.size(); }

		/**
		 * True when the block position stands in the pen: on a floor column, at most 2 above its feet cell, or on the pen's own fence (a column
		 * beside the floor: for a closed pen that is always its fence, gate or wall), where a crowded calf gets pushed up for a moment.
		 */
		public boolean holds(int x, int y, int z) {
			Pos f = floor.get(GroundWalk.column(x, z));
			if (f != null) return y >= f.y() - 1 && y <= f.y() + 2;
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				Pos n = floor.get(GroundWalk.column(x + dx, z + dz));
				if (n != null && y >= n.y() && y <= n.y() + 3) return true;
			}
			return false;
		}
	}

	public static PenScan scan(BlockView raw, Pos marker, Dir outward) {
		BlockView view = GroundWalk.markerPassable(raw, marker);
		Pos post = marker.offset(outward.opposite());
		Dir[] sides = {outward.opposite(), outward, outward.clockwise(), outward.counterClockwise()};
		Pos unloaded = null;
		for (Dir side : sides) {
			Pos next = post.offset(side);
			GroundWalk.Step s = GroundWalk.settle(view, next);
			if (s instanceof GroundWalk.Unloaded u) {
				if (unloaded == null) unloaded = u.at();
				continue;
			}
			if (!(s instanceof GroundWalk.Feet f)) continue;
			GroundWalk.Fill fill = GroundWalk.fill(view, f.at(), Balance.PEN_MAX_AREA, k -> true, true);
			// a side that reaches an unloaded area is not known to be closed: another side may still be the pen
			if (fill.notLoaded() != null) {
				if (unloaded == null) unloaded = fill.notLoaded();
				continue;
			}
			if (!fill.escaped()) return new PenScan(true, Map.copyOf(fill.feet()), null);
		}
		return new PenScan(false, Map.of(), unloaded);
	}
}
