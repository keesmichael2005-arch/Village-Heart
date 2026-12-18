package dev.villageheart.core.guard;

import dev.villageheart.core.Balance;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * #52 (Kees, 2026-12-18): the archer, a guard with role {@link GuardRole#BOW}. What it shoots: any mob that targets or hit a villager (a
 * guard or archer counts), one that hurt the archer, and every raider of a raid; <b>never a creeper</b> (owner rule). It keeps
 * {@link Balance#ARCHER_STANDOFF_MIN} to {@link Balance#ARCHER_STANDOFF_MAX} blocks back, holds fire while a villager, player or golem is in
 * the line, and takes the best bow, enchantments counted.
 */
public final class ArcherRules {
	private ArcherRules() {}

	/** Where the archer goes in a fight. */
	public enum Move { CLOSER, HOLD, AWAY }

	/**
	 * A mob the archer could shoot.
	 *
	 * @param hitVillager it hurt a villager a moment ago
	 * @param raidRaider  a raider of the village's running raid
	 */
	public record Candidate(int id, GuardTargets.Kind kind, double distSq, boolean visible, boolean targetsVillager, boolean hitVillager,
			boolean hurtMe, boolean raidRaider) {}

	/** An axis-aligned box: a villager, player or golem near the line of fire. */
	public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {}

	/** A bow's numbers: enchantment levels (power, punch, flame, the rest summed) and the durability left (1.0 new). */
	public record Bow(int power, int punch, int flame, int otherLevels, double durability, int order) {}

	/** The target: hurt me first, then what attacks villagers, then the nearest, then the lower id. Never a creeper. */
	public static Optional<Candidate> choose(List<Candidate> candidates) {
		double sight2 = (double) Balance.ARCHER_SIGHT * Balance.ARCHER_SIGHT;
		return candidates.stream().filter(c -> eligible(c, sight2)).min(Comparator.comparing((Candidate c) -> !c.hurtMe())
				.thenComparing(c -> !(c.targetsVillager() || c.hitVillager())).thenComparingDouble(Candidate::distSq).thenComparingInt(Candidate::id));
	}

	private static boolean eligible(Candidate c, double sight2) {
		if (c.kind() == GuardTargets.Kind.CREEPER) return false;
		if (!c.visible() || c.distSq() > sight2) return false;
		return c.targetsVillager() || c.hitVillager() || c.hurtMe() || (c.raidRaider() && c.kind() == GuardTargets.Kind.RAIDER);
	}

	/** Too close: step back. Too far, or no line of sight: close in. Else hold and shoot. */
	public static Move move(double distance, boolean lineOfSight) {
		if (distance < Balance.ARCHER_STANDOFF_MIN) return Move.AWAY;
		if (distance > Balance.ARCHER_STANDOFF_MAX || !lineOfSight) return Move.CLOSER;
		return Move.HOLD;
	}

	/** True when the segment from the archer's eye to the target crosses none of the friends' boxes. */
	public static boolean clearShot(double fx, double fy, double fz, double tx, double ty, double tz, List<Box> friends) {
		for (Box b : friends) if (crosses(fx, fy, fz, tx, ty, tz, b)) return false;
		return true;
	}

	/** Slab test of the segment against the box. */
	private static boolean crosses(double fx, double fy, double fz, double tx, double ty, double tz, Box b) {
		double t0 = 0, t1 = 1;
		double[] from = {fx, fy, fz}, d = {tx - fx, ty - fy, tz - fz}, lo = {b.minX(), b.minY(), b.minZ()}, hi = {b.maxX(), b.maxY(), b.maxZ()};
		for (int i = 0; i < 3; i++) {
			if (Math.abs(d[i]) < 1e-9) {
				if (from[i] < lo[i] || from[i] > hi[i]) return false;
				continue;
			}
			double a = (lo[i] - from[i]) / d[i], c = (hi[i] - from[i]) / d[i];
			t0 = Math.max(t0, Math.min(a, c));
			t1 = Math.min(t1, Math.max(a, c));
			if (t0 > t1) return false;
		}
		return true;
	}

	/** Enchantments count: Power three times, Flame twice, Punch and the rest once a level. */
	public static int bowScore(Bow b) { return 3 * b.power() + 2 * b.flame() + b.punch() + b.otherLevels(); }

	/** The best usable bow (enough durability left): by score, then durability, then the lower order. */
	public static Optional<Bow> bestBow(List<Bow> bows) {
		return bows.stream().filter(b -> b.durability() >= Balance.GEAR_MIN_DURABILITY - 1e-9)
				.max(Comparator.comparingInt(ArcherRules::bowScore).thenComparingDouble(Bow::durability).thenComparing(Comparator.comparingInt(Bow::order).reversed()));
	}

	/** Vanilla's arrow base damage, before the level bonus. */
	public static final double ARROW_BASE_DAMAGE = 2.0;

	/**
	 * An archer's arrow damage: the base and the level bonus, times its trait damage factor (#132: Brave x1.10, a Night Owl on the night
	 * shift x1.10, {@code TraitEffects.guardDamage}), as a sword guard's hit.
	 */
	public static double arrowDamage(int level, double traitFactor) {
		return (ARROW_BASE_DAMAGE + arrowBonus(level)) * traitFactor;
	}

	/** Extra arrow damage at this level (1..3). */
	public static double arrowBonus(int level) {
		int i = Math.max(1, Math.min(Balance.ARCHER_LEVEL_ARROW_DAMAGE.length, level)) - 1;
		return Balance.ARCHER_LEVEL_ARROW_DAMAGE[i];
	}
}
