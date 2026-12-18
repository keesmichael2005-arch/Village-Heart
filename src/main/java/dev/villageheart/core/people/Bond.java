package dev.villageheart.core.people;

import java.util.Objects;
import java.util.UUID;

/**
 * How two villagers get on (#132). {@code tenths} is the score in tenths of a point, -1000 to +1000 (the screen shows whole points, -100
 * to +100): the Chatty and Shy factors make changes of a fraction of a point. {@code lastDay} is the day of the last event between them
 * (the fading counts from it). {@code a} sorts before {@code b}.
 */
public record Bond(UUID a, UUID b, int tenths, long lastDay) {
	public static final int MAX = 1000;

	public Bond {
		Objects.requireNonNull(a, "a");
		Objects.requireNonNull(b, "b");
		if (a.compareTo(b) >= 0) throw new IllegalArgumentException("a bond's ids must be in order and different: " + a + " " + b);
		tenths = Math.max(-MAX, Math.min(MAX, tenths));
	}

	/** The pair key of two different villagers, in order. */
	public static Key key(UUID x, UUID y) { return x.compareTo(y) < 0 ? new Key(x, y) : new Key(y, x); }

	public record Key(UUID a, UUID b) {
		public boolean has(UUID id) { return a.equals(id) || b.equals(id); }

		public UUID other(UUID id) { return a.equals(id) ? b : a; }
	}

	public Key key() { return new Key(a, b); }

	/** The score in whole points, rounded half away from zero. */
	public int score() { return RelationRules.points(tenths); }
}
