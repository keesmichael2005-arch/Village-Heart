package dev.villageheart.core.path;

/**
 * What sits on top of a column, for the estimated village path. Glue maps blocks and tags onto these;
 * {@link PathRibbon} never sees Minecraft ids.
 */
public enum GroundKind {
	/** Grass, dirt, sand, farmland, snow, stone, and similar. */
	NATURAL,
	/** {@code villageheart:preferred_path}. */
	TAGGED,
	STAIRS,
	/** Not natural, not tagged, not stairs: cobble, planks, and other paving. */
	PAVED
}
