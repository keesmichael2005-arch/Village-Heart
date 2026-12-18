package dev.villageheart.core.people;

import dev.villageheart.core.Balance;
import java.util.UUID;

/**
 * How relationships move (#132, DESIGN "People"). One score per pair, -100 to +100 (kept in tenths, {@link Bond}). Events add to it,
 * scaled by both villagers' Chatty/Shy factor; about 1 pair in {@link Balance#RELATION_CLASH_ONE_IN} is a personality clash, fixed for
 * life, and takes every event the other way. With no events a score moves 1 point toward 0 (family: toward its start) every
 * {@link Balance#RELATION_FADE_DAYS} days.
 */
public final class RelationRules {
	private RelationRules() {}

	/** Tenths to whole points, rounded half away from zero. */
	public static int points(int tenths) { return tenths >= 0 ? (tenths + 5) / 10 : -((-tenths + 5) / 10); }

	/** True when the two just don't get on: a pure, symmetric function of the two ids. Family is never a clash (the caller checks). */
	public static boolean clash(UUID x, UUID y) {
		if (x.equals(y)) return false;
		UUID a = x.compareTo(y) < 0 ? x : y, b = a == x ? y : x;
		long h = Traits.mix(a.getMostSignificantBits() ^ Traits.mix(a.getLeastSignificantBits() ^ Traits.mix(b.getMostSignificantBits()
				^ Traits.mix(b.getLeastSignificantBits() ^ 0xC1A5_4C1A5L))));
		return Math.floorMod(h, (long) Balance.RELATION_CLASH_ONE_IN) == 0;
	}

	/** The change in tenths of one event for a pair with these traits: its points times both Chatty/Shy factors, negative for a clash. */
	public static int change(RelationEvent e, Traits ta, Traits tb, boolean clash) {
		double t = e.points() * 10.0 * TraitEffects.friendship(ta) * TraitEffects.friendship(tb);
		int n = (int) Math.round(t);
		return clash ? -n : n;
	}

	/**
	 * The score after the day pass of {@code day}: when {@code day - lastDay} is a positive multiple of {@link Balance#RELATION_FADE_DAYS},
	 * one point toward {@code targetTenths} (never past it); else unchanged.
	 */
	public static int fade(int tenths, int targetTenths, long lastDay, long day) {
		long since = day - lastDay;
		if (since <= 0 || since % Balance.RELATION_FADE_DAYS != 0 || tenths == targetTenths) return tenths;
		if (tenths > targetTenths) return Math.max(targetTenths, tenths - 10);
		return Math.min(targetTenths, tenths + 10);
	}

	public static boolean friend(int score) { return score >= Balance.RELATION_FRIEND; }

	public static boolean dislike(int score) { return score <= Balance.RELATION_DISLIKE; }

	/** The work speed factor of a worker with this many liked and disliked coworkers in its building: +5% each liked (cap +10%), -10% each disliked (cap -20%). */
	public static double coworkerFactor(int liked, int disliked) {
		double up = Math.min(Balance.TEAM_LIKED_CAP, liked * Balance.TEAM_LIKED_EACH);
		double down = Math.min(Balance.TEAM_DISLIKED_CAP, disliked * Balance.TEAM_DISLIKED_EACH);
		return 1.0 + up - down;
	}

	/** A team factor as a whole percent change (+5, -10, 0). */
	public static int percent(double factor) { return (int) Math.round((factor - 1.0) * 100.0); }
}
