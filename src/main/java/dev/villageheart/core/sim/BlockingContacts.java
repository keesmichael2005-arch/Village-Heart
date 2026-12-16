package dev.villageheart.core.sim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Blocking contacts between walkers (#79 phase 3), for the walk log: two walkers within {@link #NEAR} blocks of each other (flat, on the same
 * floor), both walking, and one of them not moving that tick. Counted once per meeting: a pair that stays together, or steps apart for less
 * than {@link #APART_TICKS}, is the same meeting. Fed one tick at a time with every walker's position.
 */
public final class BlockingContacts {
	/** Two walkers closer than this (flat, blocks) touch: a villager is 0.6 wide. */
	public static final double NEAR = 0.8;
	/** A walker that moved less than this (flat, blocks) since the tick before is not moving. */
	public static final double STILL = 0.02;
	/** A pair apart for longer than this (ticks) meets anew when they come together again. */
	public static final int APART_TICKS = 20;
	/** Two walkers more than this apart in height are on different floors. */
	private static final double SAME_FLOOR = 1.0;

	/** One villager this tick: where it is and whether it is walking. */
	public record Walker(String id, double x, double y, double z, boolean walking) {}

	/** A blocking contact: the two walkers and the point between them. */
	public record Contact(String a, String b, double x, double y, double z) {}

	private record Seen(long t, double x, double z) {}

	private final Map<String, Seen> last = new HashMap<>();
	/** Meetings by pair ("a|b", a < b): {last tick near, counted (1) or not (0)}. */
	private final Map<String, long[]> meetings = new HashMap<>();
	private long total;

	/** How many contacts were counted so far. */
	public long total() { return total; }

	/** The walkers of tick {@code now}; returns the contacts that started this tick. */
	public List<Contact> tick(long now, List<Walker> walkers) {
		List<Contact> out = new ArrayList<>();
		int n = walkers.size();
		boolean[] moving = new boolean[n];
		for (int i = 0; i < n; i++) {
			Walker w = walkers.get(i);
			Seen s = last.get(w.id());
			// no position from the tick before: not known to stand still
			moving[i] = s == null || s.t() != now - 1 || Math.hypot(w.x() - s.x(), w.z() - s.z()) >= STILL;
		}
		for (int i = 0; i < n; i++) {
			Walker a = walkers.get(i);
			if (!a.walking()) continue;
			for (int j = i + 1; j < n; j++) {
				Walker b = walkers.get(j);
				if (!b.walking() || a.id().equals(b.id())) continue;
				if (Math.abs(a.y() - b.y()) > SAME_FLOOR || Math.hypot(a.x() - b.x(), a.z() - b.z()) >= NEAR) continue;
				String key = a.id().compareTo(b.id()) < 0 ? a.id() + "|" + b.id() : b.id() + "|" + a.id();
				long[] m = meetings.get(key);
				if (m == null || now - m[0] > APART_TICKS) {
					m = new long[] {now, 0};
					meetings.put(key, m);
				}
				m[0] = now;
				if (m[1] == 0 && (!moving[i] || !moving[j])) {
					m[1] = 1;
					total++;
					out.add(new Contact(a.id(), b.id(), (a.x() + b.x()) / 2, (a.y() + b.y()) / 2, (a.z() + b.z()) / 2));
				}
			}
		}
		for (Walker w : walkers) last.put(w.id(), new Seen(now, w.x(), w.z()));
		if (now % 200 == 0) {
			for (Iterator<long[]> it = meetings.values().iterator(); it.hasNext();) if (now - it.next()[0] > APART_TICKS) it.remove();
			for (Iterator<Seen> it = last.values().iterator(); it.hasNext();) if (now - it.next().t() > 1) it.remove();
		}
		return out;
	}
}
