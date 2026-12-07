package dev.villageheart.core.walk;

/** The map the route planner reads: per column, the kind of ground and the walk height. */
public interface WalkGrid {
	/** A walk height nobody knows (the column's chunk is not loaded): any step to or from it is allowed. */
	int UNKNOWN_Y = Short.MIN_VALUE;

	/** The kind of ground at the column; an unknown column is {@link Ground#GROUND}. */
	Ground kind(int x, int z);

	/** The feet height of a villager standing on the column, or {@link #UNKNOWN_Y}. */
	int y(int x, int z);
}
