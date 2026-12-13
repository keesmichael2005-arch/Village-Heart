package dev.villageheart.core.sim;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.sim.WalkLog.End;
import dev.villageheart.core.sim.WalkLog.Pos;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The walk log (#77): one JSON object per line, fixed keys, numbers the summary can read back. */
class WalkLogTest {
	private static final String V = "0f1e2d3c-0000-0000-0000-000000000001";

	private static Map<String, Object> read(String line) {
		assertFalse(line.contains("\n"), "one event per line");
		return Json.obj(Json.parse(line), "event");
	}

	@Test
	void startCarriesWhoWhyFromAndGoal() {
		Map<String, Object> m = read(WalkLog.start(1200, 7, V, "farmer", "deposit", new Pos(1, 64, 2), new Pos(30, 70, -4), 1.5, true, false, false));
		assertEquals("start", m.get("ev"));
		assertEquals(1200L, m.get("t"));
		assertEquals(7L, m.get("walk"));
		assertEquals(V, m.get("v"));
		assertEquals("farmer", m.get("job"));
		assertEquals("deposit", m.get("purpose"));
		assertEquals(List.of(1L, 64L, 2L), m.get("from"));
		assertEquals(List.of(30L, 70L, -4L), m.get("goal"));
		assertEquals(true, m.get("keep_trying"));
		assertEquals(false, m.get("fastest"));
		assertEquals(false, m.get("resumed"));
		// straight line from the start to the goal, 3D, rounded to a tenth
		assertEquals(30.2, (Double) m.get("straight"), 1e-9);
	}

	@Test
	void planComparesTheRouteEndWithTheGoal() {
		Map<String, Object> m = read(WalkLog.plan(5, 7, V, "ROUTE", "FOUND", 42, new Pos(10, 70, 0), new Pos(13, 66, 4), true, "plan"));
		assertEquals("plan", m.get("ev"));
		assertEquals("ROUTE", m.get("mode"));
		assertEquals("FOUND", m.get("status"));
		assertEquals(42L, m.get("route_len"));
		assertEquals(List.of(10L, 70L, 0L), m.get("end"));
		assertEquals(List.of(13L, 66L, 4L), m.get("goal"));
		assertEquals(5.0, (Double) m.get("end_flat"), 1e-9); // 3-4-5
		assertEquals(4L, m.get("end_dy")); // the route ends 4 above the goal
		assertEquals(true, m.get("wide"));
		// no route: no end
		Map<String, Object> none = read(WalkLog.plan(5, 7, V, "DIRECT", "NO_ROUTE", 0, null, new Pos(13, 66, 4), false, "plan"));
		assertNull(none.get("end"));
		assertNull(none.get("end_flat"));
	}

	@Test
	void hopFailedListsTheBlockedStretch() {
		Map<String, Object> m = read(WalkLog.hopFailed(9, 7, V, new Pos(3, 64, 3), List.of(new int[] {4, 3}, new int[] {5, 3}), 2));
		assertEquals("hop_failed", m.get("ev"));
		assertEquals(List.of(3L, 64L, 3L), m.get("at"));
		assertEquals(List.of(List.of(4L, 3L), List.of(5L, 3L)), m.get("blocked"));
		assertEquals(2L, m.get("fails_in_row"));
	}

	@Test
	void backUpDirectStallRetarget() {
		assertEquals(12L, read(WalkLog.backUp(1, 7, V, new Pos(0, 0, 0), 12)).get("steps"));
		Map<String, Object> d = read(WalkLog.direct(1, 7, V, new Pos(0, 0, 0), "back_shut"));
		assertEquals("direct", d.get("ev"));
		assertEquals("back_shut", d.get("reason"));
		Map<String, Object> s = read(WalkLog.stall(1, 7, V, new Pos(1, 2, 3), 17.26));
		assertEquals("stall", s.get("ev"));
		assertEquals(17.3, (Double) s.get("dist"), 1e-9);
		assertEquals(List.of(9L, 9L, 9L), read(WalkLog.retarget(1, 7, V, new Pos(9, 9, 9))).get("goal"));
	}

	@Test
	void endSaysHowLongHowFarAndHow() {
		Map<String, Object> m = read(WalkLog.end(900, 7, V, End.UNREACHABLE, "no movement for 400 ticks", 640, 51.234, 48, 30.0, new Pos(5, 64, 5),
				12.04, 3, 4, 1, 2));
		assertEquals("end", m.get("ev"));
		assertEquals("unreachable", m.get("how"));
		assertEquals("no movement for 400 ticks", m.get("reason"));
		assertEquals(640L, m.get("ticks"));
		assertEquals(51.2, (Double) m.get("walked"), 1e-9);
		assertEquals(48L, m.get("route_len"));
		assertEquals(30.0, (Double) m.get("straight"), 1e-9);
		assertEquals(12.0, (Double) m.get("dist_left"), 1e-9);
		assertEquals(3L, m.get("plans"));
		assertEquals(4L, m.get("hop_fails"));
		assertEquals(1L, m.get("stalls"));
		assertEquals(2L, m.get("ticked"));
		for (End e : End.values()) assertEquals(e, End.of(e.id()));
	}

	@Test
	void trackAndNight() {
		Map<String, Object> t = read(WalkLog.track(20, V, "lumberjack", new Pos(1, 2, 3), "ROUTE", new Pos(4, 5, 6), "deposit", true));
		assertEquals("track", t.get("ev"));
		assertEquals("ROUTE", t.get("mode"));
		assertEquals(true, t.get("water"));
		Map<String, Object> idle = read(WalkLog.track(20, V, "lumberjack", new Pos(1, 2, 3), "IDLE", null, null, false));
		assertNull(idle.get("goal"));
		assertNull(idle.get("purpose"));
		Map<String, Object> n = read(WalkLog.night(37000, 2, 13000, V, "miner", new Pos(1, 64, 1), new Pos(4, 64, 5), new Pos(9, 64, 9), "home"));
		assertEquals("night", n.get("ev"));
		assertEquals(2L, n.get("day"));
		assertEquals(13000L, n.get("day_time"));
		assertEquals(List.of(4L, 64L, 5L), n.get("bed"));
		assertEquals(5.0, (Double) n.get("bed_dist"), 1e-9);
		assertEquals("home", n.get("purpose"));
		assertNull(read(WalkLog.night(1, 1, 18000, V, "miner", new Pos(1, 64, 1), null, null, null)).get("bed_dist"));
	}

	@Test
	void sessionNoteAndNightCheck() {
		Map<String, Object> s = read(WalkLog.session("process start"));
		assertEquals("session", s.get("ev"));
		assertNull(s.get("t"), "written when the file opens, before any game time");
		Map<String, Object> n = read(WalkLog.note(5, "saved world x"));
		assertEquals("note", n.get("ev"));
		assertEquals("saved world x", n.get("text"));
		Map<String, Object> c = read(WalkLog.nightCheck(18000, 1, 18000, 12, 11, 9));
		assertEquals("night_check", c.get("ev"));
		assertEquals(12L, c.get("hired"));
		assertEquals(11L, c.get("loaded"));
		assertEquals(9L, c.get("asleep"));
	}

	@Test
	void purposeFromCaller() {
		assertEquals("LumberJob.walkToTree", WalkLog.purposeOf("dev.villageheart.worker.lumber.LumberJob", "walkToTree"));
		assertEquals("Outer.tick", WalkLog.purposeOf("a.b.Outer$Inner", "lambda$tick$0"));
	}
}
