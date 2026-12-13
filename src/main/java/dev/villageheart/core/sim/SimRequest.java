package dev.villageheart.core.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The request file scripts/simulate.sh writes for the harness. {@code world} (#77) is the saved world folder the run dir's world was copied
 * from (null on a seeded run; then {@code scenarioFile} is required). {@code walkLog} is the walk log file, or null for none.
 */
public record SimRequest(String scenarioFile, String scenario, int days, String out, List<String> extraAssertions,
		Integer stopAfterDay, boolean resume, String world, String walkLog) {

	public SimRequest {
		extraAssertions = List.copyOf(extraAssertions);
	}

	public SimRequest(String scenarioFile, String scenario, int days, String out, List<String> extraAssertions, Integer stopAfterDay, boolean resume) {
		this(scenarioFile, scenario, days, out, extraAssertions, stopAfterDay, resume, null, null);
	}

	/** A saved player world: no claim, no scenario actions; the village is already in the save. */
	public boolean savedWorld() { return world != null; }

	public static SimRequest parse(String json) {
		Map<String, Object> m = Json.obj(Json.parse(json), "request");
		List<String> extra = new ArrayList<>();
		for (Object o : Json.arr(m.getOrDefault("extra_assertions", List.of()), "extra_assertions")) {
			if (!(o instanceof String s)) throw new Json.JsonException("extra_assertions must be strings");
			extra.add(s);
		}
		Object stop = m.get("stop_after_day");
		if (stop != null && !(stop instanceof Long)) throw new Json.JsonException("stop_after_day must be an integer or null");
		String world = optStr(m, "world");
		return new SimRequest(world != null ? optStr(m, "scenario_file") : str(m, "scenario_file"), str(m, "scenario"), num(m, "days"), str(m, "out"),
				extra, stop == null ? null : ((Long) stop).intValue(), Boolean.TRUE.equals(m.get("resume")), world, optStr(m, "walk_log"));
	}

	private static String str(Map<String, Object> m, String k) {
		if (!(m.get(k) instanceof String s)) throw new Json.JsonException("request needs string \"" + k + "\"");
		return s;
	}

	private static String optStr(Map<String, Object> m, String k) {
		Object o = m.get(k);
		if (o == null) return null;
		if (!(o instanceof String s)) throw new Json.JsonException("\"" + k + "\" must be a string or null");
		return s;
	}

	private static int num(Map<String, Object> m, String k) {
		if (!(m.get(k) instanceof Long l)) throw new Json.JsonException("request needs integer \"" + k + "\"");
		return l.intValue();
	}
}
