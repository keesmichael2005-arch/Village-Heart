package dev.villageheart.core.worker;

import dev.villageheart.core.Balance;

/**
 * The morning stroll of a hired worker (#29): in the wake-up hour before work it strolls about near its workplace, within
 * {@link Balance#MORNING_STROLL_RADIUS} (flat) of its job block, instead of vanilla's village-bound random walk, which took workers 40 blocks
 * and more away by the time work began. A worker farther off than that walks back towards the job block first; a stroll spot outside the
 * radius is not taken.
 */
public final class MorningStroll {
	private MorningStroll() {}

	/** True when a worker at (x, z) is farther than the radius from its job block at (ax, az): it walks back first. */
	public static boolean tooFar(double ax, double az, double x, double z) {
		return Math.hypot(x - ax, z - az) > Balance.MORNING_STROLL_RADIUS;
	}

	/** True when a stroll spot at (x, z) is inside the radius round the job block at (ax, az). */
	public static boolean allowed(double ax, double az, double x, double z) {
		return Math.hypot(x - ax, z - az) <= Balance.MORNING_STROLL_RADIUS;
	}
}
