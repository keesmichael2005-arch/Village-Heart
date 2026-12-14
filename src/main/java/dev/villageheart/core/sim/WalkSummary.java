package dev.villageheart.core.sim;

import dev.villageheart.core.sim.WalkLog.End;
import dev.villageheart.core.sim.WalkLog.Pos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The walk section of a simulation's {@code .summary.md} (#77), read back from the walk log ({@link WalkLog}): walks and arrival rate per
 * purpose, median and worst ticks, detour (walked / straight line), the spots walkers get stuck at, villagers seen in water and the night check.
 */
public final class WalkSummary {
	/** A detour ratio is only taken for walks with at least this straight line (blocks): a 1-block walk of 3 blocks is no detour. */
	public static final double DETOUR_MIN_STRAIGHT = 8;
	/** A found route whose end column is farther than this (flat) from the goal, or {@link #FAR_END_DY} up or down, ended far from it. */
	public static final double FAR_END_FLAT = 3;
	public static final int FAR_END_DY = 2;
	private static final int TOP_SPOTS = 15;

	public record PurposeStats(String purpose, int walks, int arrived, int unreachable, int released, int cutShort, int open, Double medianTicks,
			Long worstTicks, Double medianDetour, Double worstDetour, int stalls, int hopFails, int farEnds) {
		public double arrivalRate() { return walks == 0 ? 0 : (double) arrived / walks; }
	}

	public record Spot(Pos pos, int count, int hopFails, int stalls, int gaveUp, Set<String> purposes, Set<String> villagers) {}

	/**
	 * A villager seen in water. The samples are split by the route the walk was on: the dry way (so a dry way existed and the villager was
	 * in the water anyway), the dry way from a start in the water (swimming out), no dry way (the route swims), or no route at all.
	 */
	public record Water(String villager, String job, int samples, long firstT, Pos first, int onDryRoute, int swimmingOut, int noDryWay, int noRoute) {
		Water add(String route) {
			return new Water(villager, job, samples + 1, firstT, first, onDryRoute + (WalkLog.ROUTE_DRY.equals(route) ? 1 : 0),
					swimmingOut + (WalkLog.ROUTE_OUT.equals(route) ? 1 : 0), noDryWay + (WalkLog.ROUTE_WET.equals(route) ? 1 : 0), noRoute + (route == null ? 1 : 0));
		}
	}

	public record Night(int day, long dayTime, String villager, String job, Pos at, Pos bed, Double bedDist, String purpose, Pos goal) {}

	public record NightCheck(int day, long dayTime, int hired, int loaded, int asleep) {}

	public record Villager(String villager, String job, int walks, int arrived, int unreachable, int stalls, int hopFails, int waterSamples,
			int nightMisses) {}

	/** One walk as read from the log. */
	private static final class Walk {
		String v = "?", job = "?", purpose = "?";
		End how; // null: no end line (still walking when the log stopped)
		long ticks;
		double walked, straight;
		int stalls, hopFails, farEnds;
	}

	private final Map<String, Walk> walks = new LinkedHashMap<>();
	private final Map<String, int[]> spotCounts = new HashMap<>(); // pos -> {hop, stall, gaveUp}
	private final Map<String, Pos> spotPos = new HashMap<>();
	private final Map<String, Set<String>> spotPurposes = new HashMap<>(), spotVillagers = new HashMap<>();
	private final Map<String, Water> water = new LinkedHashMap<>();
	private final Map<String, String> jobs = new HashMap<>();
	private final List<Night> nights = new ArrayList<>();
	private final List<NightCheck> nightChecks = new ArrayList<>();
	private final Map<String, Integer> contactSpots = new HashMap<>();
	private final Map<String, Pos> contactPos = new HashMap<>();
	private int tracked, badLines, contacts, asides, waits, follows;

	private WalkSummary() {}

	public static WalkSummary of(List<String> lines) {
		WalkSummary s = new WalkSummary();
		int session = 0;
		for (String line : lines) {
			if (line.isBlank()) continue;
			Map<String, Object> m;
			try {
				m = Json.obj(Json.parse(line), "event");
			} catch (RuntimeException e) {
				s.badLines++;
				continue;
			}
			if (!(m.get("ev") instanceof String ev)) {
				s.badLines++;
				continue;
			}
			if (ev.equals("session")) {
				session++;
				continue;
			}
			try {
				s.read(session, ev, m);
			} catch (RuntimeException e) {
				s.badLines++;
			}
		}
		return s;
	}

	private static String str(Object o) { return o instanceof String s ? s : null; }

	private static long num(Object o) { return o instanceof Number n ? n.longValue() : 0; }

	private static double dbl(Object o) { return o instanceof Number n ? n.doubleValue() : 0; }

	private void read(int session, String ev, Map<String, Object> m) {
		String v = str(m.get("v"));
		if (v != null && m.get("job") instanceof String j) jobs.put(v, j);
		switch (ev) {
			case "track" -> {
				tracked++;
				if (Boolean.TRUE.equals(m.get("water"))) {
					Water w = water.get(v);
					if (w == null) w = new Water(v, str(m.get("job")), 0, num(m.get("t")), Pos.of(m.get("at")), 0, 0, 0, 0);
					water.put(v, w.add(str(m.get("route"))));
				}
				return;
			}
			case "contact" -> {
				contacts++;
				Pos at = Pos.of(m.get("at"));
				if (at != null) {
					contactSpots.merge(at.toString(), 1, Integer::sum);
					contactPos.put(at.toString(), at);
				}
				return;
			}
			case "night_check" -> {
				nightChecks.add(new NightCheck((int) num(m.get("day")), num(m.get("day_time")), (int) num(m.get("hired")), (int) num(m.get("loaded")),
						(int) num(m.get("asleep"))));
				return;
			}
			case "night" -> {
				Pos at = Pos.of(m.get("at"));
				nights.add(new Night((int) num(m.get("day")), num(m.get("day_time")), v, str(m.get("job")), at, Pos.of(m.get("bed")),
						m.get("bed_dist") instanceof Number n ? n.doubleValue() : null, str(m.get("purpose")), Pos.of(m.get("goal"))));
				return;
			}
			default -> { }
		}
		if (!(m.get("walk") instanceof Number id)) return;
		String key = session + ":" + id.longValue();
		Walk w = walks.get(key);
		if (w == null) {
			w = new Walk();
			if (v != null) w.v = v;
			walks.put(key, w);
		}
		switch (ev) {
			case "start" -> {
				w.job = String.valueOf(m.get("job"));
				w.purpose = String.valueOf(m.get("purpose"));
				w.straight = dbl(m.get("straight"));
			}
			case "plan" -> {
				if (m.get("end") != null && (dbl(m.get("end_flat")) > FAR_END_FLAT || Math.abs(num(m.get("end_dy"))) > FAR_END_DY)) w.farEnds++;
			}
			case "pass" -> {
				if ("wait".equals(m.get("how"))) waits++;
				else if ("follow".equals(m.get("how"))) follows++;
				else asides++;
			}
			case "hop_failed" -> {
				w.hopFails++;
				spot(Pos.of(m.get("at")), 0, w);
			}
			case "stall" -> {
				w.stalls++;
				spot(Pos.of(m.get("at")), 1, w);
			}
			case "end" -> {
				w.how = End.of(str(m.get("how")));
				w.ticks = num(m.get("ticks"));
				w.walked = dbl(m.get("walked"));
				if (m.get("straight") instanceof Number n) w.straight = n.doubleValue();
				if (w.how == End.UNREACHABLE) spot(Pos.of(m.get("at")), 2, w);
			}
			default -> { }
		}
	}

	private void spot(Pos p, int kind, Walk w) {
		if (p == null) return;
		String k = p.toString();
		spotPos.put(k, p);
		spotCounts.computeIfAbsent(k, x -> new int[3])[kind]++;
		spotPurposes.computeIfAbsent(k, x -> new java.util.TreeSet<>()).add(w.purpose);
		spotVillagers.computeIfAbsent(k, x -> new LinkedHashSet<>()).add(w.v);
	}

	// ---- results ----

	public int badLines() { return badLines; }

	public int tracked() { return tracked; }

	/** Blocking contacts between walkers ({@link BlockingContacts}). */
	public int blockingContacts() { return contacts; }

	/** Walkers that stepped aside for one coming the other way, and that waited before a narrow stretch ({@code pass} lines). */
	public int stepsAside() { return asides; }

	public int waitsBeforeNarrow() { return waits; }

	/** Walkers that held back behind one going the same way just ahead. */
	public int follows() { return follows; }

	public List<Night> nights() { return List.copyOf(nights); }

	public List<NightCheck> nightChecks() { return List.copyOf(nightChecks); }

	public List<Water> inWater() {
		List<Water> l = new ArrayList<>(water.values());
		l.sort(Comparator.comparingInt(Water::samples).reversed().thenComparing(Water::villager));
		return l;
	}

	public List<Spot> stuckSpots() {
		List<Spot> l = new ArrayList<>();
		for (var e : spotCounts.entrySet()) {
			int[] c = e.getValue();
			l.add(new Spot(spotPos.get(e.getKey()), c[0] + c[1] + c[2], c[0], c[1], c[2], spotPurposes.get(e.getKey()), spotVillagers.get(e.getKey())));
		}
		l.sort(Comparator.comparingInt(Spot::count).reversed().thenComparing(s -> s.pos().toString()));
		return l;
	}

	public Map<String, PurposeStats> byPurpose() {
		Map<String, List<Walk>> groups = new TreeMap<>();
		for (Walk w : walks.values()) groups.computeIfAbsent(w.purpose, k -> new ArrayList<>()).add(w);
		Map<String, PurposeStats> out = new LinkedHashMap<>();
		List<Map.Entry<String, List<Walk>>> sorted = new ArrayList<>(groups.entrySet());
		sorted.sort(Comparator.comparingInt((Map.Entry<String, List<Walk>> e) -> e.getValue().size()).reversed().thenComparing(Map.Entry::getKey));
		for (var e : sorted) out.put(e.getKey(), stats(e.getKey(), e.getValue()));
		return out;
	}

	public PurposeStats total() { return stats("all", new ArrayList<>(walks.values())); }

	public List<Villager> byVillager() {
		Map<String, List<Walk>> groups = new TreeMap<>();
		for (Walk w : walks.values()) groups.computeIfAbsent(w.v, k -> new ArrayList<>()).add(w);
		for (String v : water.keySet()) groups.computeIfAbsent(v, k -> new ArrayList<>());
		for (Night n : nights) groups.computeIfAbsent(n.villager(), k -> new ArrayList<>());
		List<Villager> out = new ArrayList<>();
		for (var e : groups.entrySet()) {
			List<Walk> ws = e.getValue();
			int arrived = 0, unreachable = 0, stalls = 0, hops = 0;
			for (Walk w : ws) {
				if (w.how == End.ARRIVED) arrived++;
				if (w.how == End.UNREACHABLE) unreachable++;
				stalls += w.stalls;
				hops += w.hopFails;
			}
			Water wa = water.get(e.getKey());
			int misses = (int) nights.stream().filter(n -> e.getKey().equals(n.villager())).count();
			out.add(new Villager(e.getKey(), jobs.getOrDefault(e.getKey(), "?"), ws.size(), arrived, unreachable, stalls, hops,
					wa == null ? 0 : wa.samples(), misses));
		}
		return out;
	}

	private static PurposeStats stats(String purpose, List<Walk> ws) {
		int arrived = 0, unreachable = 0, released = 0, cut = 0, open = 0, stalls = 0, hops = 0, far = 0;
		List<Double> ticks = new ArrayList<>(), detours = new ArrayList<>();
		long worst = -1;
		for (Walk w : ws) {
			stalls += w.stalls;
			hops += w.hopFails;
			far += w.farEnds;
			if (w.how == null || w.how == End.OPEN) {
				open++;
				continue;
			}
			switch (w.how) {
				case ARRIVED -> arrived++;
				case UNREACHABLE -> unreachable++;
				case RELEASED -> released++;
				case CUT_SHORT -> cut++;
				default -> { }
			}
			ticks.add((double) w.ticks);
			worst = Math.max(worst, w.ticks);
			if (w.how == End.ARRIVED && w.straight >= DETOUR_MIN_STRAIGHT) detours.add(w.walked / w.straight);
		}
		return new PurposeStats(purpose, ws.size(), arrived, unreachable, released, cut, open, median(ticks), worst < 0 ? null : worst,
				median(detours), detours.isEmpty() ? null : detours.stream().mapToDouble(Double::doubleValue).max().getAsDouble(), stalls, hops, far);
	}

	/** The median (the mean of the two middle values for an even count), or null for none. */
	public static Double median(List<Double> values) {
		if (values.isEmpty()) return null;
		List<Double> s = new ArrayList<>(values);
		s.sort(null);
		int n = s.size();
		return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
	}

	// ---- markdown ----

	private static String shortId(String uuid) { return uuid == null ? "?" : uuid.length() > 8 ? uuid.substring(0, 8) : uuid; }

	private static String or(Object o) { return o == null ? "-" : o.toString(); }

	private static String ticks(Double d) { return d == null ? "-" : String.format(java.util.Locale.ROOT, "%.0f", d); }

	private static String ratio(Double d) { return d == null ? "-" : String.format(java.util.Locale.ROOT, "%.2f", d); }

	private static void row(StringBuilder sb, PurposeStats p) {
		sb.append("| ").append(p.purpose()).append(" | ").append(p.walks()).append(" | ").append(p.arrived()).append(" | ")
				.append(Math.round(p.arrivalRate() * 100)).append("% | ").append(p.unreachable()).append(" | ").append(p.released()).append(" | ")
				.append(p.cutShort()).append(" | ").append(p.open()).append(" | ").append(ticks(p.medianTicks())).append(" | ").append(or(p.worstTicks()))
				.append(" | ").append(ratio(p.medianDetour())).append(" | ").append(ratio(p.worstDetour())).append(" | ").append(p.stalls()).append(" | ")
				.append(p.hopFails()).append(" | ").append(p.farEnds()).append(" |\n");
	}

	public String markdown() {
		StringBuilder sb = new StringBuilder("\n## Walks\n\n");
		Set<String> villagers = new LinkedHashSet<>();
		for (Walk w : walks.values()) villagers.add(w.v);
		if (walks.isEmpty()) sb.append("No walks were logged. ");
		else sb.append(walks.size()).append(" walks by ").append(villagers.size()).append(" villagers. ");
		sb.append(tracked).append(" track samples.");
		if (badLines > 0) sb.append(" ").append(badLines).append(badLines == 1 ? " unreadable line skipped." : " unreadable lines skipped.");
		sb.append("\n\n");
		if (!walks.isEmpty()) {
			sb.append("Ticks are game ticks from the start of a walk to its end (open walks are left out). Detour = blocks walked / straight line, for walks that arrived and were at least ")
					.append((int) DETOUR_MIN_STRAIGHT).append(" blocks. Far route ends: plans whose route ended more than ").append((int) FAR_END_FLAT)
					.append(" blocks (flat) or ").append(FAR_END_DY).append(" up or down from the goal.\n\n");
			sb.append("| purpose | walks | arrived | arrived % | unreachable | released | cut short | open | median ticks | worst ticks | median detour | worst detour | stalls | hops failed | far route ends |\n");
			sb.append("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
			for (PurposeStats p : byPurpose().values()) row(sb, p);
			row(sb, total());

			sb.append("\n### By villager\n\n| villager | job | walks | arrived | unreachable | stalls | hops failed | water samples | not in bed |\n|---|---|---|---|---|---|---|---|---|\n");
			for (Villager v : byVillager()) {
				sb.append("| ").append(shortId(v.villager())).append(" | ").append(v.job()).append(" | ").append(v.walks()).append(" | ").append(v.arrived())
						.append(" | ").append(v.unreachable()).append(" | ").append(v.stalls()).append(" | ").append(v.hopFails()).append(" | ")
						.append(v.waterSamples()).append(" | ").append(v.nightMisses()).append(" |\n");
			}
		}

		sb.append("\n### Stuck spots\n\n");
		List<Spot> spots = stuckSpots();
		if (spots.isEmpty()) sb.append("None: no failed hop, stall or give-up.\n");
		else {
			sb.append("Failed hops, stalls and give-ups (unreachable) by block, most first (top ").append(TOP_SPOTS).append(" of ").append(spots.size()).append(").\n\n");
			sb.append("| spot | count | failed hops | stalls | gave up | purposes | villagers |\n|---|---|---|---|---|---|---|\n");
			for (Spot s : spots.subList(0, Math.min(TOP_SPOTS, spots.size()))) {
				sb.append("| ").append(s.pos()).append(" | ").append(s.count()).append(" | ").append(s.hopFails()).append(" | ").append(s.stalls())
						.append(" | ").append(s.gaveUp()).append(" | ").append(String.join(", ", s.purposes())).append(" | ").append(s.villagers().size()).append(" |\n");
			}
		}

		sb.append("\n### Blocking contacts\n\n");
		sb.append("Blocking contacts: ").append(contacts).append(" (two walkers within ").append(BlockingContacts.NEAR)
				.append(" blocks, both walking, one of them not moving that tick; once per meeting). Passing: ").append(asides)
				.append(" steps aside, ").append(waits).append(" waits before a narrow stretch, ").append(follows)
				.append(" holds behind a walker just ahead.\n");
		if (!contactSpots.isEmpty()) {
			List<Map.Entry<String, Integer>> cs = new ArrayList<>(contactSpots.entrySet());
			cs.sort(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry::getKey));
			sb.append("\n| spot | contacts |\n|---|---|\n");
			for (var e : cs.subList(0, Math.min(TOP_SPOTS, cs.size()))) sb.append("| ").append(e.getKey()).append(" | ").append(e.getValue()).append(" |\n");
		}

		sb.append("\n### In water\n\n");
		List<Water> ws = inWater();
		if (ws.isEmpty()) sb.append("No hired villager was seen in water.\n");
		else {
			sb.append("Hired villagers seen in water (track samples, one every 20 ticks), by the route the walk was on: the dry way (a dry way existed),"
					+ " the dry way from a start in the water (swimming out), no dry way (the route swims), or no route.\n\n"
					+ "| villager | job | samples | on a dry route | swimming out | no dry way | no route | first seen (t) | first at |\n"
					+ "|---|---|---|---|---|---|---|---|---|\n");
			int dry = 0;
			for (Water w : ws) {
				dry += w.onDryRoute();
				sb.append("| ").append(shortId(w.villager())).append(" | ").append(or(w.job())).append(" | ").append(w.samples()).append(" | ")
						.append(w.onDryRoute()).append(" | ").append(w.swimmingOut()).append(" | ").append(w.noDryWay()).append(" | ").append(w.noRoute())
						.append(" | ").append(w.firstT()).append(" | ").append(or(w.first())).append(" |\n");
			}
			sb.append("\nWater samples during walks on a dry route: ").append(dry).append(".\n");
		}

		sb.append("\n### Night check\n\n");
		if (nightChecks.isEmpty()) sb.append("No night check ran.\n");
		else {
			sb.append("| day | day time | hired | loaded | asleep | not in bed |\n|---|---|---|---|---|---|\n");
			for (NightCheck c : nightChecks) {
				sb.append("| ").append(c.day()).append(" | ").append(c.dayTime()).append(" | ").append(c.hired()).append(" | ").append(c.loaded())
						.append(" | ").append(c.asleep()).append(" | ").append(c.loaded() - c.asleep()).append(" |\n");
			}
			sb.append("\n");
		}
		if (nights.isEmpty()) sb.append("Every loaded hired villager was asleep at each check.\n");
		else {
			sb.append("Hired villagers not in their bed at day time 13000 or 18000.\n\n| day | day time | villager | job | at | bed | bed dist | walk purpose | walk goal |\n|---|---|---|---|---|---|---|---|---|\n");
			for (Night n : nights) {
				sb.append("| ").append(n.day()).append(" | ").append(n.dayTime()).append(" | ").append(shortId(n.villager())).append(" | ").append(or(n.job()))
						.append(" | ").append(or(n.at())).append(" | ").append(or(n.bed())).append(" | ")
						.append(n.bedDist() == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f", n.bedDist())).append(" | ").append(or(n.purpose()))
						.append(" | ").append(or(n.goal())).append(" |\n");
			}
		}
		return sb.toString();
	}
}
