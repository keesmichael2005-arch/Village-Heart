package dev.villageheart.core.heart;

import dev.villageheart.core.Balance;
import dev.villageheart.core.ClaimGeometry;
import dev.villageheart.core.ClaimRules;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import org.jetbrains.annotations.Nullable;

/**
 * Moving the Village Heart (#146, Kees 2026-12-20). An Owner or Steward packs the Heart into a Packed Village Heart; the village keeps
 * running around the old spot until the item is placed again near a bell inside the current claim. A lost item sends the Heart home.
 * Breaking the claimed Heart takes two breaks by the same player within {@link Balance#HEART_BREAK_CONFIRM_TICKS}.
 */
public final class HeartMove {
	private HeartMove() {}

	/** The Owner and Stewards may pack the Heart. Only the Owner may still release the village ({@link Permission#BREAK_HEART}). */
	public static boolean mayMove(Rank rank) {
		return Permissions.allows(rank, Permission.MOVE_HEART);
	}

	/** Whether a packed Heart may stand at a new spot, and why not. */
	public enum Spot {
		OK, OTHER_DIMENSION, OUTSIDE_CLAIM, NO_BELL_NEARBY;

		/** Lang key of the refusal (the action bar). */
		public String langKey() { return "message.villageheart.heart.move." + name().toLowerCase(Locale.ROOT); }
	}

	/**
	 * Checks a new spot against the claim of the Heart's current position {@code claimCentre}: the same dimension, inside the claim
	 * ({@link Balance#CLAIM_RADIUS}, the edge counts), and a bell within {@link ClaimRules#MAX_BELL_DISTANCE}.
	 *
	 * @param bellDistance distance from the spot to the nearest bell, or -1 when none was found
	 */
	public static Spot checkSpot(HeartLocation claimCentre, HeartLocation spot, double bellDistance) {
		if (!claimCentre.dimension().equals(spot.dimension())) return Spot.OTHER_DIMENSION;
		if (!ClaimGeometry.inClaim(claimCentre, spot)) return Spot.OUTSIDE_CLAIM;
		if (bellDistance < 0 || bellDistance > ClaimRules.MAX_BELL_DISTANCE) return Spot.NO_BELL_NEARBY;
		return Spot.OK;
	}

	/**
	 * Every cell a lost Heart may go home to, in the order they are tried: the old spot, then the cells within
	 * {@link Balance#HEART_HOME_SEARCH_RADIUS} by distance (ties: lower y first, then x, then z).
	 */
	public static List<HeartLocation> homeOrder(HeartLocation old) {
		int r = Balance.HEART_HOME_SEARCH_RADIUS;
		long r2 = (long) r * r;
		List<int[]> cells = new ArrayList<>();
		for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
			if ((long) dx * dx + (long) dy * dy + (long) dz * dz <= r2) cells.add(new int[] {dx, dy, dz});
		}
		cells.sort(Comparator.<int[]>comparingLong(c -> (long) c[0] * c[0] + (long) c[1] * c[1] + (long) c[2] * c[2])
				.thenComparingInt(c -> c[1]).thenComparingInt(c -> c[0]).thenComparingInt(c -> c[2]));
		List<HeartLocation> out = new ArrayList<>(cells.size());
		for (int[] c : cells) out.add(new HeartLocation(old.dimension(), old.x() + c[0], old.y() + c[1], old.z() + c[2]));
		return out;
	}

	/**
	 * Where a lost Heart goes: the old spot when it is free (it needs no bell: it stood there), else the nearest free cell that is still
	 * within {@link ClaimRules#MAX_BELL_DISTANCE} of a bell and inside the claim. Empty when there is none: the Heart stays packed.
	 *
	 * @param free         a cell the Heart can stand in without replacing anything (air or a replaceable block)
	 * @param bellDistance distance from a cell to the nearest bell, or -1
	 */
	public static Optional<HeartLocation> pickHome(HeartLocation old, Predicate<HeartLocation> free, ToDoubleFunction<HeartLocation> bellDistance) {
		boolean first = true;
		for (HeartLocation cell : homeOrder(old)) {
			boolean oldSpot = first;
			first = false;
			if (!free.test(cell)) continue;
			if (oldSpot || checkSpot(old, cell, bellDistance.applyAsDouble(cell)) == Spot.OK) return Optional.of(cell);
		}
		return Optional.empty();
	}

	// ---- the token -------------------------------------------------------------------------------

	/** Only the item whose token the village holds right now can be placed; 0 means "not packed". */
	public static boolean isLive(long itemToken, long villageToken) {
		return villageToken != 0 && itemToken == villageToken;
	}

	/** A fresh token for a packing: never 0. */
	public static long newToken(LongSupplier random) {
		long t;
		do t = random.getAsLong(); while (t == 0);
		return t;
	}

	// ---- the two-step break ----------------------------------------------------------------------

	/** One player's first break of the claimed Heart, and the last tick their second break releases the village. */
	public record BreakArm(UUID player, long until) {
		public BreakArm { Objects.requireNonNull(player, "player"); }
	}

	/** What one break does: release the village (then nothing stays armed), or warn and arm the window for this player. */
	public record BreakStep(boolean release, @Nullable BreakArm armed) {}

	/**
	 * A player who may release the village breaks the claimed Heart at tick {@code now}. A second break by the same player within the
	 * window releases; anything else (a first break, a late one, another player's) warns and arms the window for this player from now.
	 */
	public static BreakStep onBreak(@Nullable BreakArm armed, UUID player, long now) {
		if (armed != null && armed.player().equals(player) && now <= armed.until()) return new BreakStep(true, null);
		return new BreakStep(false, new BreakArm(player, now + Balance.HEART_BREAK_CONFIRM_TICKS));
	}
}
