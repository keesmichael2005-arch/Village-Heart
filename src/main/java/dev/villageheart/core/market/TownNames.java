package dev.villageheart.core.market;

import java.util.List;
import java.util.SplittableRandom;

/** Made-up rival towns (caravans #91). No town is a real place the player can visit. */
public final class TownNames {
	private TownNames() {}

	public static final List<String> ALL = List.of("Ashford", "Brindlemere", "Copperhollow", "Dunmarrow", "Elmwyck", "Fernhallow", "Greywatch",
			"Hollowmere", "Ironvale", "Juniper Cross", "Kettlebrook", "Larkspire", "Mossbury", "Nettlecombe", "Oakhaven", "Pebbleford", "Quillhaven",
			"Redbarrow", "Saltmere", "Thistledown", "Umberfold", "Willowmere");

	/** {@code n} distinct towns, in a seeded order. */
	public static List<String> pick(SplittableRandom rng, int n) {
		java.util.ArrayList<String> all = new java.util.ArrayList<>(ALL);
		for (int i = all.size() - 1; i > 0; i--) java.util.Collections.swap(all, i, rng.nextInt(i + 1));
		return List.copyOf(all.subList(0, Math.min(n, all.size())));
	}

	/** One seeded stream per (world seed, cycle, purpose): the same inputs always give the same draws. */
	public static SplittableRandom rng(long worldSeed, long cycle, long salt) {
		long h = worldSeed * 0x9E3779B97F4A7C15L + cycle * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L;
		h ^= (h >>> 33);
		h *= 0xFF51AFD7ED558CCDL;
		h ^= (h >>> 33);
		return new SplittableRandom(h);
	}
}
