package dev.villageheart.core.room;

import dev.villageheart.core.Balance;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;
import org.jetbrains.annotations.Nullable;

/**
 * Walking on the ground, as a villager or an animal would (#61): the open job sites and the Pens are read with it. A walker stands with
 * its feet in an OPEN cell above a cell that is not OPEN, with an OPEN head cell above. It moves to a neighbouring column (north, south,
 * west, east; never diagonally) when it can step there level, step up one block (with room to jump) or drop at most
 * {@link Balance#WALK_MAX_DROP} blocks. Blocked are: fences, fence gates and walls ({@link RoomContents#TALL}, whatever their height;
 * nobody steps onto one or stands on one), solid blocks two high and low ceilings. A deeper drop is a way out, not a wall: whoever goes
 * over the edge is gone ({@link Stop#FALL}). Pure; the world is seen through a {@link BlockView}.
 */
public final class GroundWalk {
	private GroundWalk() {}

	public static final Dir[] HORIZONTAL = {Dir.NORTH, Dir.SOUTH, Dir.WEST, Dir.EAST};

	/** One step: where the feet land, or why not. */
	public sealed interface Step {}

	public record Feet(Pos at) implements Step {}

	/** BLOCKED: a wall, a fence, a step too high. FALL: a drop deeper than a walker climbs back, so the walk leaves the area there. */
	public enum Stop implements Step { BLOCKED, FALL }

	public record Unloaded(Pos at) implements Step {}

	public static boolean tall(Cell c) { return c.kind() == CellKind.SOLID && c.contents().contains(RoomContents.TALL); }

	/** The view with the marker plaque's own cell OPEN: a plaque never closes or narrows anything (as in {@link RoomScanner}). */
	public static BlockView markerPassable(BlockView inner, Pos marker) {
		long mk = marker.pack();
		return new BlockView() {
			@Override
			public Cell cell(int x, int y, int z) { return Pos.pack(x, y, z) == mk ? Cell.OPEN : inner.cell(x, y, z); }

			@Override
			public boolean openToSky(int x, int y, int z) { return inner.openToSky(x, y, z); }
		};
	}

	/** Column key of (x, z): the packed position at y 0. */
	public static long column(int x, int z) { return Pos.pack(x, 0, z); }

	public static int columnX(long key) { return Pos.unpack(key).x(); }

	public static int columnZ(long key) { return Pos.unpack(key).z(); }

	/**
	 * The feet a walker standing at or falling from {@code p} ends up with: an OPEN cell drops to the floor (at most
	 * {@link Balance#WALK_MAX_DROP}); a non-tall SOLID cell with room above is stepped onto. BLOCKED when neither works.
	 */
	public static Step settle(BlockView view, Pos p) {
		Cell c = view.cell(p);
		if (c.kind() == CellKind.UNLOADED) return new Unloaded(p);
		if (c.kind() == CellKind.SOLID) {
			if (tall(c)) return Stop.BLOCKED;
			Pos up = p.above();
			Cell u = view.cell(up), u2 = view.cell(up.above());
			if (u.kind() == CellKind.UNLOADED) return new Unloaded(up);
			if (u2.kind() == CellKind.UNLOADED) return new Unloaded(up.above());
			return u.kind() == CellKind.OPEN && u2.kind() == CellKind.OPEN ? new Feet(up) : Stop.BLOCKED;
		}
		Cell head = view.cell(p.above());
		if (head.kind() == CellKind.UNLOADED) return new Unloaded(p.above());
		if (head.kind() != CellKind.OPEN) return Stop.BLOCKED;
		return drop(view, p);
	}

	private static Step drop(BlockView view, Pos p) {
		int y = p.y();
		for (int i = 0; i <= Balance.WALK_MAX_DROP; i++) {
			Cell below = view.cell(p.x(), y - 1, p.z());
			if (below.kind() == CellKind.UNLOADED) return new Unloaded(new Pos(p.x(), y - 1, p.z()));
			if (below.kind() != CellKind.OPEN) return tall(below) ? Stop.BLOCKED : new Feet(new Pos(p.x(), y, p.z())); // nobody stands on a fence
			if (i == Balance.WALK_MAX_DROP) break;
			y--;
		}
		return Stop.FALL; // a cliff: deeper than a walker climbs back
	}

	/** One step from the feet at {@code from} to the neighbouring column in {@code d}. */
	public static Step step(BlockView view, Pos from, Dir d) {
		int nx = from.x() + d.dx, nz = from.z() + d.dz, y = from.y();
		Cell a = view.cell(nx, y, nz);
		if (a.kind() == CellKind.UNLOADED) return new Unloaded(new Pos(nx, y, nz));
		if (a.kind() == CellKind.OPEN) {
			Cell head = view.cell(nx, y + 1, nz);
			if (head.kind() == CellKind.UNLOADED) return new Unloaded(new Pos(nx, y + 1, nz));
			if (head.kind() != CellKind.OPEN) return Stop.BLOCKED;
			return drop(view, new Pos(nx, y, nz));
		}
		if (tall(a)) return Stop.BLOCKED;
		Cell up = view.cell(nx, y + 1, nz), up2 = view.cell(nx, y + 2, nz), own = view.cell(from.x(), y + 2, from.z());
		if (up.kind() == CellKind.UNLOADED) return new Unloaded(new Pos(nx, y + 1, nz));
		if (up2.kind() == CellKind.UNLOADED) return new Unloaded(new Pos(nx, y + 2, nz));
		if (own.kind() == CellKind.UNLOADED) return new Unloaded(new Pos(from.x(), y + 2, from.z()));
		if (up.kind() == CellKind.OPEN && up2.kind() == CellKind.OPEN && own.kind() == CellKind.OPEN) return new Feet(new Pos(nx, y + 1, nz));
		return Stop.BLOCKED;
	}

	/**
	 * A breadth-first walk over columns.
	 *
	 * @param feet      column key to the feet of the first visit, in visiting order
	 * @param blocked   columns a step into was refused (fences, walls, cliffs ...), not counting those walked on another way
	 * @param escaped   the walk found more than {@code max} columns, or left {@code inside}
	 * @param notLoaded a cell the walk could not see, or null
	 */
	public record Fill(Map<Long, Pos> feet, Set<Long> blocked, boolean escaped, @Nullable Pos notLoaded) {
		public int area() { return feet.size(); }

		public boolean contains(int x, int z) { return feet.containsKey(column(x, z)); }
	}

	/**
	 * Walks from {@code start} (feet) over at most {@code max} columns that pass {@code inside} (a column key test). Stops at the first
	 * unloaded cell. With {@code stopOnEscape} the walk ends as soon as it escapes (a pen check); otherwise it keeps the columns inside.
	 */
	public static Fill fill(BlockView view, Pos start, int max, LongPredicate inside, boolean stopOnEscape) {
		Map<Long, Pos> feet = new LinkedHashMap<>();
		Set<Long> refused = new LinkedHashSet<>();
		ArrayDeque<Pos> queue = new ArrayDeque<>();
		boolean escaped = false;
		long sk = column(start.x(), start.z());
		if (!inside.test(sk)) return new Fill(Map.of(), Set.of(), true, null);
		feet.put(sk, start);
		queue.add(start);
		while (!queue.isEmpty()) {
			Pos cur = queue.poll();
			for (Dir d : HORIZONTAL) {
				long nk = column(cur.x() + d.dx, cur.z() + d.dz);
				if (feet.containsKey(nk)) continue;
				Step s = step(view, cur, d);
				if (s instanceof Unloaded u) return new Fill(feet, refused, escaped, u.at());
				if (s == Stop.FALL) {
					escaped = true; // over the edge and away
					if (stopOnEscape) return new Fill(feet, refused, true, null);
					continue;
				}
				if (s == Stop.BLOCKED) {
					refused.add(nk);
					continue;
				}
				if (!inside.test(nk) || feet.size() >= max) {
					escaped = true;
					if (stopOnEscape) return new Fill(feet, refused, true, null);
					continue;
				}
				Pos at = ((Feet) s).at();
				feet.put(nk, at);
				queue.add(at);
			}
		}
		refused.removeAll(feet.keySet());
		return new Fill(feet, refused, escaped, null);
	}
}
