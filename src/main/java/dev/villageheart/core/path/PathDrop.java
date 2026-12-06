package dev.villageheart.core.path;

import dev.villageheart.core.Balance;

/** Hired pathfinding: a drop of more than {@link Balance#PATH_MAX_DROP} blocks is not a legal step. */
public final class PathDrop {
	private PathDrop() {}

	public static int maxBlocks() { return Balance.PATH_MAX_DROP; }

	public static boolean allows(int dropBlocks) { return dropBlocks <= maxBlocks(); }
}
