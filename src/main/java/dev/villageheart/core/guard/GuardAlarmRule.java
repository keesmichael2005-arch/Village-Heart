package dev.villageheart.core.guard;

import java.util.UUID;
import java.util.function.Supplier;

/** #19: which hostiles may raise or hold the guard alarm. Stub: the rules come in the next commit. */
public final class GuardAlarmRule {
	/** The answer of a path check: a path to the villager, none, or the mob cannot plan right now (in mid-air). */
	public enum Reach { YES, NO, UNKNOWN }

	public void beginRefresh(long now) {}

	public boolean holds(UUID hostile, UUID target, long now, Supplier<Reach> reach) { return true; }

	public int size() { return 0; }

	public void reset() {}
}
