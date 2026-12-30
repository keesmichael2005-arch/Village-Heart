package dev.villageheart.core.worker;

import dev.villageheart.core.Balance;

/**
 * A worker's needs, a derived copy written by the needs system (M11): fed, hunger, housing and wages (paid is stubbed true until M12).
 * {@code cheerful} (#116) is the morning after a dinner at the tavern: not a need, but a work speed factor like them (not saved: it is worked
 * out again from the tavern attachment and the time of day). {@code person} (#132) is the factor of the worker's traits and its team in its
 * building: not saved either, worked out again at each needs refresh. {@code mood} (#133) is the factor of its mood band, the same way.
 * Invariant: {@code fed == (hungryDays == 0)}.
 */
public record Needs(boolean fed, int hungryDays, boolean housed, boolean paid, boolean cheerful, double person, double mood) {
	public static final Needs DEFAULT = new Needs(true, 0, true, true);

	public Needs(boolean fed, int hungryDays, boolean housed, boolean paid) { this(fed, hungryDays, housed, paid, false); }

	public Needs(boolean fed, int hungryDays, boolean housed, boolean paid, boolean cheerful) { this(fed, hungryDays, housed, paid, cheerful, 1.0); }

	public Needs(boolean fed, int hungryDays, boolean housed, boolean paid, boolean cheerful, double person) {
		this(fed, hungryDays, housed, paid, cheerful, person, 1.0);
	}

	public Needs {
		if (hungryDays < 0) throw new IllegalArgumentException("hungryDays must be >= 0: " + hungryDays);
		if (!(person > 0) || Double.isInfinite(person)) throw new IllegalArgumentException("person must be > 0: " + person);
		if (!(mood > 0) || Double.isInfinite(mood)) throw new IllegalArgumentException("mood must be > 0: " + mood);
		if (fed != (hungryDays == 0)) throw new IllegalArgumentException("fed must equal (hungryDays == 0): fed=" + fed + ", hungryDays=" + hungryDays);
	}

	/** Needs from the number of missed dinners. */
	public static Needs of(int hungryDays, boolean housed, boolean paid) { return new Needs(hungryDays == 0, hungryDays, housed, paid); }

	public Needs withCheerful(boolean c) { return c == cheerful ? this : new Needs(fed, hungryDays, housed, paid, c, person, mood); }

	/** The same needs with the traits-and-team factor (#132). */
	public Needs withPerson(double f) { return f == person ? this : new Needs(fed, hungryDays, housed, paid, cheerful, f, mood); }

	/** The same needs with the mood factor (#133). */
	public Needs withMood(double f) { return f == mood ? this : new Needs(fed, hungryDays, housed, paid, cheerful, person, f); }

	/** Speed factor of hunger alone: x1 fed, x0.5 after one missed dinner, 0 after two or more. */
	public static double fedFactor(int hungryDays) {
		return Balance.HUNGER_SPEED[Math.max(0, Math.min(hungryDays, Balance.HUNGER_SPEED.length - 1))];
	}

	/**
	 * Work speed factor of these needs (DESIGN section 4). M9/M10 read it through WorkSpeed. Every need met: 1.0; cheerful x1.25 on top; the
	 * traits and team factor (#132) and the mood factor (#133) multiply with the rest.
	 */
	public double speed() {
		return fedFactor(hungryDays) * (housed ? 1.0 : Balance.UNHOUSED_SPEED) * (paid ? 1.0 : 0.0) * (cheerful ? Balance.CHEERFUL_SPEED : 1.0) * person * mood;
	}
}
