package dev.villageheart.core.walk;

/**
 * Which {@link Ground} a column is. A built top is a road, or a bridge when water or a drop is under it. A road-like natural top (gravel,
 * sand, plain stone, dirt) is a road when it differs from the most common top block in the 9 x 9 columns around it, so a gravel strip
 * through grass is a road and a gravel beach is ground.
 */
public final class GroundClass {
	/** Half the side of the square the most common top block is counted in (4: a 9 x 9 square). */
	public static final int AROUND = 4;

	private GroundClass() {}

	/**
	 * @param top               what the column's top is
	 * @param hollow            water or a drop of two or more blocks right under the top block
	 * @param differsFromAround the top block is not the most common top block of the 9 x 9 around it (only read for a road-like natural top)
	 */
	public static Ground classify(Top top, boolean hollow, boolean differsFromAround) {
		return switch (top) {
			case WATER -> Ground.WATER;
			case CLOSED -> Ground.CLOSED;
			case BUILT -> hollow ? Ground.BRIDGE : Ground.ROAD;
			case NATURAL_ROADLIKE -> differsFromAround ? Ground.ROAD : Ground.GROUND;
			case NATURAL_PLAIN -> Ground.GROUND;
		};
	}

	/**
	 * True when {@code id} is not the most common of {@code ids[0..n)} (the top blocks of the square around the column, the column itself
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
