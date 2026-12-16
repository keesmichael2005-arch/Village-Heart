package dev.villageheart.core.market;

import java.util.Objects;

/**
 * A contract the village posts to the towns (caravans #91, phase 2): {@code count} of {@code item} for {@code held} emeralds in all, taken
 * from the treasury at posting and held. The returns of caravans {@code firstTrip} .. {@code dueTrip} fill part or all of what is open; the
 * goods filled are paid from the held money at the offered price each; after the due caravan the money for the unfilled part comes back.
 * {@code firstTrip} is the first caravan that leaves after posting: until it leaves, cancelling refunds everything. Immutable.
 */
public record PostedContract(int id, String item, int count, int held, long firstTrip, long dueTrip, int filled) {
	public PostedContract {
		Objects.requireNonNull(item, "item");
		if (count < 1 || held < 1 || filled < 0 || filled > count || firstTrip < 1 || dueTrip < firstTrip) {
			throw new IllegalArgumentException("bad posted contract " + id + ": " + filled + "/" + count + " for " + held + ", trips " + firstTrip + ".." + dueTrip);
		}
	}

	/** The offered price per item. */
	public double each() { return held / (double) count; }

	public int open() { return count - filled; }

	/** The held money already paid for the goods filled (rounded down, so all of it once everything is filled). */
	public int spent() { return (int) ((long) held * filled / count); }

	/** The held money that comes back when the contract closes now. */
	public int refund() { return held - spent(); }

	/** True while no caravan has left since posting ({@code lastTripLeft} is the clock's trip). */
	public boolean cancellable(long lastTripLeft) { return lastTripLeft < firstTrip; }

	/** True when the return of caravan {@code trip} fills it. */
	public boolean fillsOn(long trip) { return trip >= firstTrip && trip <= dueTrip && open() > 0; }

	public PostedContract fill(int n) { return new PostedContract(id, item, count, held, firstTrip, dueTrip, Math.min(count, filled + Math.max(0, n))); }
}
