package dev.villageheart.core.sim;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The walk log (#77): one JSON object per line, written by the walker only when the simulation turns it on
 * ({@code -Dvillageheart.walklog=<file>}; play writes nothing). Every line has {@code t} (game time) and {@code ev}; a walk's lines carry its
 * {@code walk} id and the villager {@code v}. {@link WalkSummary} reads the file back for the run summary.
 *
 * <ul>
 *   <li>{@code start}: job, purpose, from, goal, reach, keep_trying, fastest, resumed (walking again after it had arrived), straight</li>
 *   <li>{@code plan}: the mode chosen and the planner's answer: status, route_len, the route's end column against the goal (end_flat, end_dy), wide, note</li>
 *   <li>{@code hop_failed} (at, the blocked stretch, fails_in_row), {@code back} (a back-up along the trail), {@code direct} (a fall-back to
 *   Minecraft's own walker), {@code retarget}, {@code stall}</li>
 *   <li>{@code end}: how (arrived, unreachable, released, cut_short, open), ticks, walked, route_len, straight, dist_left, plans, hop_fails, stalls, ticked</li>
 *   <li>{@code track}: a hired villager's position, walk mode, goal, purpose and whether it is in water (every 20 ticks)</li>
 *   <li>{@code pass}: a walker steps aside for one coming the other way, or waits for it before a narrow stretch: at, how (aside, wait, follow), other</li>
 *   <li>{@code contact}: a blocking contact between two walkers ({@link BlockingContacts}): v, other, at</li>
 *   <li>{@code night}: a hired villager not in its bed at day time 13000 or 18000; {@code night_check}: the counts of one check</li>
 *   <li>{@code session}: the file was opened by a new process (walk ids start again); {@code note}: a remark of the harness</li>
 * </ul>
 */
public final class WalkLog {
	private WalkLog() {}

	/** The system property that turns the log on: the file it is written to. */
	public static final String PROPERTY = "villageheart.walklog";

	public record Pos(int x, int y, int z) {
		List<Long> json() { return List.of((long) x, (long) y, (long) z); }

		static Pos of(Object o) {
			if (!(o instanceof List<?> l) || l.size() != 3) return null;
			return new Pos(((Number) l.get(0)).intValue(), ((Number) l.get(1)).intValue(), ((Number) l.get(2)).intValue());
		}

		public double distance(Pos o) {
			double dx = x - o.x, dy = y - o.y, dz = z - o.z;
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}

		@Override public String toString() { return x + " " + y + " " + z; }
	}

	/** How a walk ended. {@link #OPEN}: still walking when the run stopped. */
	public enum End {
		ARRIVED, UNREACHABLE, RELEASED, CUT_SHORT, OPEN;

		public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

		public static End of(String id) {
			for (End e : values()) if (e.id().equals(id)) return e;
			return null;
		}
	}

	private static Map<String, Object> head(long t, String ev, Long walk, String v) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("t", t);
		m.put("ev", ev);
		if (walk != null) m.put("walk", walk);
		if (v != null) m.put("v", v);
		return m;
	}

	private static String line(Map<String, Object> m) { return Json.write(m, false); }

	private static Object pos(Pos p) { return p == null ? null : p.json(); }

	static double tenth(double d) { return Math.round(d * 10) / 10.0; }

	/**
	 * The first line a process writes, when it opens the file (no game time yet): walk ids count from 1 again after it (a {@code --reload-at}
	 * run has two).
	 */
	public static String session(String note) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("ev", "session");
		m.put("note", note);
		return line(m);
	}

	/** A remark of the harness (the run starts); the summary does not read it. */
	public static String note(long t, String text) {
		Map<String, Object> m = head(t, "note", null, null);
		m.put("text", text);
		return line(m);
	}

	/** One night check ran: how many villagers are hired, how many of them are loaded and how many of those are asleep. */
	public static String nightCheck(long t, int day, long dayTime, int hired, int loaded, int asleep) {
		Map<String, Object> m = head(t, "night_check", null, null);
		m.put("day", (long) day);
		m.put("day_time", dayTime);
		m.put("hired", (long) hired);
		m.put("loaded", (long) loaded);
		m.put("asleep", (long) asleep);
		return line(m);
	}

	public static String start(long t, long walk, String v, String job, String purpose, Pos from, Pos goal, double reach, boolean keepTrying,
			boolean fastest, boolean resumed) {
		Map<String, Object> m = head(t, "start", walk, v);
		m.put("job", job);
		m.put("purpose", purpose);
		m.put("from", pos(from));
		m.put("goal", pos(goal));
		m.put("reach", tenth(reach));
		m.put("keep_trying", keepTrying);
		m.put("fastest", fastest);
		m.put("resumed", resumed);
		m.put("straight", tenth(from.distance(goal)));
		return line(m);
	}

	/** @param end the route's last column, or null when no route was found */
	public static String plan(long t, long walk, String v, String mode, String status, int routeLen, Pos end, Pos goal, boolean wide, String note) {
		Map<String, Object> m = head(t, "plan", walk, v);
		m.put("mode", mode);
		m.put("status", status);
		m.put("route_len", (long) routeLen);
		m.put("goal", pos(goal));
		m.put("end", pos(end));
		if (end != null) {
			double dx = end.x - goal.x, dz = end.z - goal.z;
			m.put("end_flat", tenth(Math.sqrt(dx * dx + dz * dz)));
			m.put("end_dy", (long) (end.y - goal.y));
		}
		m.put("wide", wide);
		m.put("note", note);
		return line(m);
	}

	/** @param blocked the columns (x, z) of the stretch marked blocked */
	public static String hopFailed(long t, long walk, String v, Pos at, List<int[]> blocked, int failsInRow) {
		Map<String, Object> m = head(t, "hop_failed", walk, v);
		m.put("at", pos(at));
		List<Object> cols = new ArrayList<>();
		for (int[] c : blocked) cols.add(List.of((long) c[0], (long) c[1]));
		m.put("blocked", cols);
		m.put("fails_in_row", (long) failsInRow);
		return line(m);
	}

	public static String backUp(long t, long walk, String v, Pos at, int steps) {
		Map<String, Object> m = head(t, "back", walk, v);
		m.put("at", pos(at));
		m.put("steps", (long) steps);
		return line(m);
	}

	public static String direct(long t, long walk, String v, Pos at, String reason) {
		Map<String, Object> m = head(t, "direct", walk, v);
		m.put("at", pos(at));
		m.put("reason", reason);
		return line(m);
	}

	/** @param how {@code aside}, {@code wait} or {@code follow}; @param other the entity id of the walker passed */
	public static String pass(long t, long walk, String v, Pos at, String how, int other) {
		Map<String, Object> m = head(t, "pass", walk, v);
		m.put("at", pos(at));
		m.put("how", how);
		m.put("other", (long) other);
		return line(m);
	}

	public static String retarget(long t, long walk, String v, Pos goal) {
		Map<String, Object> m = head(t, "retarget", walk, v);
		m.put("goal", pos(goal));
		return line(m);
	}

	public static String stall(long t, long walk, String v, Pos at, double dist) {
		Map<String, Object> m = head(t, "stall", walk, v);
		m.put("at", pos(at));
		m.put("dist", tenth(dist));
		return line(m);
	}

	/**
	 * @param ticks    game ticks from the start to the end
	 * @param walked   blocks actually walked (the sum of the steps between ticks)
	 * @param straight the straight line from the start to the goal
	 * @param ticked   ticks the walk was actually ticked (a paused walk is not)
	 */
	public static String end(long t, long walk, String v, End how, String reason, long ticks, double walked, int routeLen, double straight, Pos at,
			double distLeft, int plans, int hopFails, int stalls, long ticked) {
		Map<String, Object> m = head(t, "end", walk, v);
		m.put("how", how.id());
		m.put("reason", reason);
		m.put("ticks", ticks);
		m.put("walked", tenth(walked));
		m.put("route_len", (long) routeLen);
		m.put("straight", tenth(straight));
		m.put("at", pos(at));
		m.put("dist_left", tenth(distLeft));
		m.put("plans", (long) plans);
		m.put("hop_fails", (long) hopFails);
		m.put("stalls", (long) stalls);
		m.put("ticked", ticked);
		return line(m);
	}

	/** @param mode the current walk's mode, or IDLE; goal and purpose are null without a walk */
	public static String track(long t, String v, String job, Pos at, String mode, Pos goal, String purpose, boolean water) {
		return track(t, v, job, at, mode, goal, purpose, water, null);
	}

	/**
	 * @param route the route the walk is on: {@link #ROUTE_DRY} (the dry way on the surface), {@link #ROUTE_OUT} (the same, from a start in
	 *              the water: it swims out first), {@link #ROUTE_WET} (there was no dry way: it swims or goes through a cave), or null
	 *              (no route: not walking one, or walked by Minecraft's own walker)
	 */
	public static String track(long t, String v, String job, Pos at, String mode, Pos goal, String purpose, boolean water, String route) {
		Map<String, Object> m = head(t, "track", null, v);
		m.put("job", job);
		m.put("at", pos(at));
		m.put("mode", mode);
		m.put("goal", pos(goal));
		m.put("purpose", purpose);
		m.put("water", water);
		if (route != null) m.put("route", route);
		return line(m);
	}

	/** A route that is the dry way on the surface. */
	public static final String ROUTE_DRY = "dry";
	/** The dry way on the surface from a start in the water: it swims out first. */
	public static final String ROUTE_OUT = "out";
	/** No dry way existed: the route swims or goes through a cave. */
	public static final String ROUTE_WET = "wet";

	/** A blocking contact ({@link BlockingContacts}): walkers {@code v} and {@code other} met at {@code at} and one of them stood still. */
	public static String contact(long t, String v, String other, Pos at) {
		Map<String, Object> m = head(t, "contact", null, v);
		m.put("other", other);
		m.put("at", pos(at));
		return line(m);
	}

	/** A hired villager not in its bed at {@code dayTime} (13000 or 18000) of sim day {@code day}. */
	public static String night(long t, int day, long dayTime, String v, String job, Pos at, Pos bed, Pos goal, String purpose) {
		Map<String, Object> m = head(t, "night", null, v);
		m.put("day", (long) day);
		m.put("day_time", dayTime);
		m.put("job", job);
		m.put("at", pos(at));
		m.put("bed", pos(bed));
		m.put("bed_dist", bed == null ? null : tenth(at.distance(bed)));
		m.put("goal", pos(goal));
		m.put("purpose", purpose);
		return line(m);
	}

	/** The default purpose of a walk: the simple class (outer class) and method that began it ({@code LumberJob.walkToTree}). */
	public static String purposeOf(String className, String method) {
		String c = className.substring(className.lastIndexOf('.') + 1);
		int inner = c.indexOf('$');
		if (inner >= 0) c = c.substring(0, inner);
		String m = method;
		if (m.startsWith("lambda$")) {
			String rest = m.substring("lambda$".length());
			int d = rest.indexOf('$');
			m = d >= 0 ? rest.substring(0, d) : rest;
		}
		return c + "." + m;
	}
}
