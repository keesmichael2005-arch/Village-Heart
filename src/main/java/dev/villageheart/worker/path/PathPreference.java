package dev.villageheart.worker.path;

import java.util.Set;

/** Thread-local: hired WalkTo is planning and should bias toward estimated path cells. */
public final class PathPreference {
	private static final ThreadLocal<Set<Long>> CELLS = new ThreadLocal<>();

	private PathPreference() {}

	public static void push(Set<Long> pathCells) { CELLS.set(pathCells); }

	public static void pop() { CELLS.remove(); }

	public static boolean active() { return CELLS.get() != null; }

	public static boolean pathCell(int x, int z) {
		Set<Long> cells = CELLS.get();
		return cells != null && cells.contains(dev.villageheart.core.path.PathRibbon.pack(x, z));
	}
}
