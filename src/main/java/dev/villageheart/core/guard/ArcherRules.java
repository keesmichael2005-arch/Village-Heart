package dev.villageheart.core.guard;

import java.util.List;
import java.util.Optional;

/** #52: the archer's rules. Stub: the rules come in the next commit. */
public final class ArcherRules {
	private ArcherRules() {}

	public enum Move { CLOSER, HOLD, AWAY }

	public record Candidate(int id, GuardTargets.Kind kind, double distSq, boolean visible, boolean targetsVillager, boolean hitVillager,
			boolean hurtMe, boolean raidRaider) {}

	/** An axis-aligned box: a villager, player or golem near the line of fire. */
	public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {}

	public record Bow(int power, int punch, int flame, int otherLevels, double durability, int order) {}

	public static Optional<Candidate> choose(List<Candidate> candidates) { return Optional.empty(); }

	public static Move move(double distance, boolean lineOfSight) { return Move.HOLD; }

	public static boolean clearShot(double fx, double fy, double fz, double tx, double ty, double tz, List<Box> friends) { return true; }

	public static int bowScore(Bow b) { return 0; }

	public static Optional<Bow> bestBow(List<Bow> bows) { return Optional.empty(); }

	public static double arrowBonus(int level) { return 0; }
}
