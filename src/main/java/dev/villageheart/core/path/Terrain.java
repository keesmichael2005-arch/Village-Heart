package dev.villageheart.core.path;

/** What a hired villager meets in one ground column, for {@link PathPlanner}. Glue maps blocks onto these. */
public enum Terrain {
	/** Natural or built ground that is not a road. */
	OPEN,
	/** A village path, stairs, or a bridge. */
	ROAD,
	/** Swimmable, and slow. */
	WATER,
	/** A wall, fence, tree, lava, unloaded chunk, or anything else a villager cannot stand on or walk through. */
	BLOCKED
}
