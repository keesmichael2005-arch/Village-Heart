package dev.villageheart.core.death;

/**
 * English for the death chat line: name, job, and the block they died on.
 */
public final class DeathNotice {
	private DeathNotice() {}

	public static String line(String name, String job, int x, int y, int z) {
		return name + " the " + job + " died at " + x + ", " + y + ", " + z;
	}
}
