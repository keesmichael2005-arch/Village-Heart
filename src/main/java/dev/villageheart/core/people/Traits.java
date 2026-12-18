package dev.villageheart.core.people;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A villager's two traits (#132), or none ({@link #NONE}: what the GameTests give everybody unless a test turns traits on). Rolled once
 * from the villager's id the first time the mod sees it and then saved, so a trait added later never reshuffles anyone.
 */
public record Traits(List<Trait> list) {
	public static final Traits NONE = new Traits(List.of());

	public Traits {
		Objects.requireNonNull(list, "list");
		list = List.copyOf(list);
		if (list.size() != 0 && list.size() != 2) throw new IllegalArgumentException("a villager has two traits or none: " + list);
		if (list.size() == 2 && (list.get(0) == list.get(1) || Trait.contradict(list.get(0), list.get(1)))) {
			throw new IllegalArgumentException("contradicting traits: " + list);
		}
	}

	public static Traits of(Trait a, Trait b) { return new Traits(List.of(a, b)); }

	public boolean has(Trait t) { return list.contains(t); }

	public boolean isEmpty() { return list.isEmpty(); }

	/** The two traits of this villager: a pure function of its id. Any first trait; the second is any other that does not contradict it. */
	public static Traits roll(UUID villager) {
		Trait[] all = Trait.values();
		long h = mix(villager.getMostSignificantBits() ^ mix(villager.getLeastSignificantBits() ^ 0x7121_75A1_7EA1_75L));
		Trait first = all[(int) Math.floorMod(h, (long) all.length)];
		List<Trait> rest = new ArrayList<>();
		for (Trait t : all) if (t != first && !Trait.contradict(first, t)) rest.add(t);
		long h2 = mix(h ^ 0x5EC0_4D00L);
		Trait second = rest.get((int) Math.floorMod(h2, (long) rest.size()));
		return of(first, second);
	}

	/** SplitMix64's finaliser. */
	static long mix(long z) {
		z = (z ^ (z >>> 30)) * 0xBF58_476D_1CE4_E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D0_49BB_1331_11EBL;
		return z ^ (z >>> 31);
	}
}
