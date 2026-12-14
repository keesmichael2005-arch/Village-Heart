package dev.villageheart.core.walk;

/** The blocks the walk map is built from, one {@link BlockInfo} per block. The glue reads a loaded chunk; tests make up a world. */
@FunctionalInterface
public interface BlockView {
	/** The block at (x, y, z), packed with {@link BlockInfo}; {@link BlockInfo#UNKNOWN} when its chunk is not loaded. */
	long block(int x, int y, int z);
}
