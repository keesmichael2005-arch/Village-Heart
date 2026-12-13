package dev.villageheart.core.walk;

/**
 * The road rule for natural ground: a road-like natural block (gravel, sand, plain stone, dirt) is a road when it differs from the most
 * common block stood on in the 9 x 9 columns around it, at about its height, so a gravel strip through grass is a road and a gravel beach is
 * ground. A built block is always a road ({@link WalkMap}).
 */
public final class GroundClass {
	/** Half the side of the square the most common block stood on is counted in (4: a 9 x 9 square). */
	public static final int AROUND = 4;

	private GroundClass() {}

	/**
	 * True when {@code id} is not the most common of {@code ids[0..n)} (the blocks stood on in the square around the cell, the cell itself
	 * included). A tie with the most common counts as common. Sorts {@code ids[0..n)} in place (pass a scratch copy).
	 */
	public static boolean differs(int id, int[] ids, int n) {
		java.util.Arrays.sort(ids, 0, n);
		int own = 0, best = 0;
		for (int i = 0; i < n;) {
			int j = i;
			while (j < n && ids[j] == ids[i]) j++;
			if (ids[i] == id) own = j - i;
			else best = Math.max(best, j - i);
			i = j;
		}
		return own < best;
	}
}
