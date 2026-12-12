package dev.villageheart.core.ranch;

import dev.villageheart.core.Balance;
import dev.villageheart.core.building.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The Pen's own rules (#61, DESIGN 3.3). A pen is the ground closed in by fences, fence gates, walls or solid blocks at least 2 high,
 * with no gaps, up to {@link Balance#PEN_MAX_AREA} floor blocks. It holds one kind of animal (cow, sheep, pig or chicken) and the player
 * puts the first two in. Its limit is one animal per {@link Balance#PEN_BLOCKS_PER_ANIMAL} floor blocks, between
 * {@link Balance#PEN_MIN_ANIMALS} and {@link Balance#PEN_MAX_ANIMALS}; babies count toward it. Linking to the nearest Barn is the site
 * link ({@code BuildingRules.checkSite}).
 */
public final class PenRules {
	private PenRules() {}

	/** The number of animals the rancher keeps the pen at after the morning cull. */
	public static int limit(int area) {
		return Math.max(Balance.PEN_MIN_ANIMALS, Math.min(Balance.PEN_MAX_ANIMALS, area / Balance.PEN_BLOCKS_PER_ANIMAL));
	}

	/** The pen's one kind, or empty when it holds none or several. */
	public static Optional<AnimalKind> kind(PenFacts f) {
		return f.animals().size() == 1 ? Optional.of(f.animals().keySet().iterator().next()) : Optional.empty();
	}

	/**
	 * Reasons in order: "Not fenced in" (then stop: the animals of a fill that leaked are not the pen's), "Mixed animals: cows and sheep",
	 * "Needs at least 2 animals". Empty for a good pen. A null survey reads as not fenced in.
	 */
	public static List<Reason> reasons(PenFacts f) {
		List<Reason> out = new ArrayList<>();
		if (f == null || !f.fencedIn()) {
			out.add(Reason.notFencedIn());
			return out;
		}
		if (f.animals().size() > 1) {
			out.add(Reason.mixedAnimals(kinds(f)));
			return out;
		}
		int n = kind(f).map(f::count).orElse(0);
		if (n < Balance.PEN_MIN_ANIMALS) out.add(Reason.tooFewAnimals(Balance.PEN_MIN_ANIMALS));
		return out;
	}

	/** "cows and sheep", "cows, sheep and pigs" (kind order). */
	static String kinds(PenFacts f) {
		List<String> names = new ArrayList<>();
		for (AnimalKind k : AnimalKind.values()) if (f.count(k) > 0) names.add(k.many());
		if (names.size() == 1) return names.get(0);
		return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
	}
}
