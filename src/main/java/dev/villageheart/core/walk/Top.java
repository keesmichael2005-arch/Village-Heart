package dev.villageheart.core.walk;

/**
 * What the glue reads at the top of a column, before the map turns it into a {@link Ground}. Live only: never saved, so the order may
 * change (the map stores the ordinal in a byte).
 */
public enum Top {
	/** Not natural terrain: cobble, bricks, planks, slabs, stairs, concrete, dirt path, anything tagged {@code villageheart:preferred_path}. */
	BUILT,
	/** Natural terrain that a road is made of: gravel, sand, plain stone, dirt, coarse dirt. A road when it differs from the ground around it. */
	NATURAL_ROADLIKE,
	/** Natural terrain that is never a road: grass, snow, podzol, mycelium, moss, farmland. */
	NATURAL_PLAIN,
	/** Water at the walk height. */
	WATER,
	/** Leaves or a log in the way, a fence or wall top, lava, a cactus or fire. */
	CLOSED
}
