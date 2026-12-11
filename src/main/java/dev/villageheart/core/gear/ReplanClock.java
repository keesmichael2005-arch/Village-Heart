package dev.villageheart.core.gear;

/**
 * When a job plans again. {@link #NOW} means "on the next tick". It is checked by name, because {@code now - Long.MIN_VALUE} overflows to a
 * negative number and would never reach the interval (#64: a worker stopped making tools for the rest of the day).
 */
public final class ReplanClock {
	public static final long NOW = Long.MIN_VALUE;

	private ReplanClock() {}

	public static boolean due(boolean haveDecision, long now, long lastPlan, long interval) {
		return !haveDecision || lastPlan == NOW || now - lastPlan >= interval;
	}
}
