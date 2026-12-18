package dev.villageheart.core.guard;

import dev.villageheart.core.Balance;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * #19 (Kees, 2026-12-18): which hostiles may raise or hold the guard alarm in its refresh. A hostile that hunts a villager counts only when it
 * has a walkable path to that villager (a zombie outside a closed wall ring or across water does not), and one hostile counts for at most
 * {@link Balance#GUARD_ALARM_HOSTILE_CAP_TICKS}, from when it first held the alarm. A villager that is actually hit still raises the alarm:
 * that is not this rule.
 *
 * <p>The path check is the glue's (it plans a path in the world); this class caches its answer per hostile for
 * {@link Balance#GUARD_ALARM_PATH_RECHECK_TICKS} (or until the hostile's target changes), asks at most
 * {@link Balance#GUARD_ALARM_PATHS_PER_REFRESH} new questions in one refresh, and forgets a hostile not seen for
 * {@link Balance#GUARD_ALARM_FORGET_TICKS}.
 */
public final class GuardAlarmRule {
	/** The answer of a path check: a path to the villager, none, or the mob cannot plan right now (in mid-air). */
	public enum Reach { YES, NO, UNKNOWN }

	private static final long NEVER = Long.MIN_VALUE;

	private static final class Entry {
		UUID target;
		boolean reachable;
		long checkedAt = NEVER;
		long firstHeld = NEVER;
		long lastSeen;
	}

	private final Map<UUID, Entry> seen = new HashMap<>();
	private int checksLeft;

	/** Starts one refresh: resets the path budget and forgets hostiles not seen for a while. */
	public void beginRefresh(long now) {
		checksLeft = Balance.GUARD_ALARM_PATHS_PER_REFRESH;
		seen.values().removeIf(e -> now - e.lastSeen >= Balance.GUARD_ALARM_FORGET_TICKS);
	}

	/**
	 * Whether {@code hostile}, which hunts {@code target}, raises or holds the alarm at {@code now}. {@code reach} plans its path and is
	 * asked only when the cached answer is missing or stale and the refresh's budget allows.
	 */
	public boolean holds(UUID hostile, UUID target, long now, Supplier<Reach> reach) {
		Entry e = seen.computeIfAbsent(hostile, k -> new Entry());
		e.lastSeen = now;
		boolean sameTarget = target.equals(e.target);
		boolean fresh = sameTarget && e.checkedAt != NEVER && now - e.checkedAt < Balance.GUARD_ALARM_PATH_RECHECK_TICKS;
		boolean known = sameTarget && e.checkedAt != NEVER;
		if (!fresh && checksLeft > 0) {
			checksLeft--;
			Reach r = reach.get();
			if (r != Reach.UNKNOWN) {
				e.target = target;
				e.reachable = r == Reach.YES;
				e.checkedAt = now;
				known = true;
			}
		}
		if (!known || !e.reachable) return false;
		if (e.firstHeld == NEVER) e.firstHeld = now;
		return now - e.firstHeld < Balance.GUARD_ALARM_HOSTILE_CAP_TICKS;
	}

	/** Hostiles remembered (for tests). */
	public int size() { return seen.size(); }

	public void reset() {
		seen.clear();
		checksLeft = 0;
	}
}
