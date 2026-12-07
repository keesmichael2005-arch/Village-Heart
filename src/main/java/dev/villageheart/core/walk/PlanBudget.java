package dev.villageheart.core.walk;

/** At most {@code perTick} route plans in one game tick, over all villagers. */
public final class PlanBudget {
	private final int perTick;
	private long tick = Long.MIN_VALUE;
	private int used;

	public PlanBudget(int perTick) { this.perTick = perTick; }

	/** True when a plan may be made at {@code now}; each true counts. */
	public boolean take(long now) {
		if (now != tick) {
			tick = now;
			used = 0;
		}
		if (used >= perTick) return false;
		used++;
		return true;
	}

	public void reset() {
		tick = Long.MIN_VALUE;
		used = 0;
	}
}
