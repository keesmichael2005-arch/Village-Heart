package dev.villageheart.core.sim;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.sim.WalkLog.End;
import dev.villageheart.core.sim.WalkLog.Pos;
import dev.villageheart.core.sim.WalkSummary.PurposeStats;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The walk section of the run summary (#77), computed from the walk log lines. */
class WalkSummaryTest {
	private static final String A = "aaaaaaaa-0000-0000-0000-000000000001";
	private static final String B = "bbbbbbbb-0000-0000-0000-000000000002";
	private static final Pos O = new Pos(0, 64, 0);
	private static final Pos STUCK = new Pos(5, 64, 5);

	private static List<String> log() {
		List<String> l = new ArrayList<>();
		// 1: deposit, arrived, walked 30 for a straight 20
		l.add(WalkLog.start(0, 1, A, "farmer", "deposit", O, new Pos(20, 64, 0), 1.5, true, false, false));
		l.add(WalkLog.plan(1, 1, A, "ROUTE", "FOUND", 22, new Pos(20, 64, 0), new Pos(20, 64, 0), false, "plan"));
		l.add(WalkLog.end(100, 1, A, End.ARRIVED, "", 100, 30, 22, 20, new Pos(20, 64, 0), 0.5, 1, 0, 0, 100));
		// 2: deposit, stuck at STUCK and given up there
		l.add(WalkLog.start(200, 2, A, "farmer", "deposit", O, new Pos(40, 64, 0), 1.5, false, false, false));
		l.add(WalkLog.hopFailed(300, 2, A, STUCK, List.of(new int[] {6, 5}), 1));
		l.add(WalkLog.stall(500, 2, A, STUCK, 35));
		l.add(WalkLog.end(1100, 2, A, End.UNREACHABLE, "no movement", 900, 7, 40, 40, STUCK, 35, 2, 1, 1, 900));
		// 3: home, arrived, a straight walk, but the planned route ended 6 blocks from the bed
		l.add(WalkLog.start(0, 3, B, "miner", "home", O, new Pos(10, 64, 0), 1.0, true, false, false));
		l.add(WalkLog.plan(1, 3, B, "ROUTE", "FOUND", 10, new Pos(4, 64, 0), new Pos(10, 64, 0), false, "plan"));
		l.add(WalkLog.hopFailed(50, 3, B, new Pos(1, 64, 1), List.of(), 1));
		l.add(WalkLog.end(300, 3, B, End.ARRIVED, "", 300, 10, 10, 10, new Pos(10, 64, 0), 0.2, 1, 1, 0, 300));
		// 4: home, still walking when the run ended (no end line at all)
		l.add(WalkLog.start(400, 4, B, "miner", "home", O, new Pos(10, 64, 0), 1.0, true, false, false));
		// 5: deposit, arrived, too short for a detour ratio
		l.add(WalkLog.start(2000, 5, A, "farmer", "deposit", O, new Pos(1, 64, 0), 1.5, true, false, false));
		l.add(WalkLog.end(2200, 5, A, End.ARRIVED, "", 200, 2, 0, 1, new Pos(1, 64, 0), 0.1, 0, 0, 0, 200));
		// tracks: A in water twice, B never
		l.add(WalkLog.track(20, A, "farmer", new Pos(3, 62, 3), "ROUTE", new Pos(20, 64, 0), "deposit", true, WalkLog.ROUTE_OUT));
		l.add(WalkLog.track(40, A, "farmer", new Pos(4, 62, 3), "ROUTE", new Pos(20, 64, 0), "deposit", true, WalkLog.ROUTE_WET));
		l.add(WalkLog.track(40, B, "miner", new Pos(0, 64, 0), "IDLE", null, null, false));
		// a night check
		l.add(WalkLog.night(13000, 1, 13000, B, "miner", new Pos(2, 64, 0), new Pos(10, 64, 0), new Pos(10, 64, 0), "home"));
		l.add("not json at all");
		return l;
	}

	@Test
	void countsAndTimesPerPurpose() {
		WalkSummary s = WalkSummary.of(log());
		PurposeStats dep = s.byPurpose().get("deposit");
		assertEquals(3, dep.walks());
		assertEquals(2, dep.arrived());
		assertEquals(1, dep.unreachable());
		assertEquals(0, dep.open());
		assertEquals(2.0 / 3, dep.arrivalRate(), 1e-9);
		assertEquals(200.0, dep.medianTicks(), 1e-9);
		assertEquals(900L, dep.worstTicks());
		// detour only for walks of a straight line of at least WalkSummary.DETOUR_MIN_STRAIGHT blocks that arrived
		assertEquals(1.5, dep.medianDetour(), 1e-9);
		assertEquals(1.5, dep.worstDetour(), 1e-9);
		assertEquals(1, dep.stalls());
		assertEquals(1, dep.hopFails());
		assertEquals(0, dep.farEnds());

		PurposeStats home = s.byPurpose().get("home");
		assertEquals(2, home.walks());
		assertEquals(1, home.arrived());
		assertEquals(1, home.open(), "a start with no end line is still open");
		assertEquals(1, home.farEnds(), "the route ended 6 blocks short of the bed");
		assertEquals(300.0, home.medianTicks(), 1e-9);

		PurposeStats all = s.total();
		assertEquals(5, all.walks());
		assertEquals(3, all.arrived());
		assertEquals(1, s.badLines());
	}

	@Test
	void stuckSpotsAreRankedByCount() {
		List<WalkSummary.Spot> spots = WalkSummary.of(log()).stuckSpots();
		assertEquals(STUCK, spots.get(0).pos());
		assertEquals(3, spots.get(0).count(), "the failed hop, the stall and the give-up");
		assertEquals(new Pos(1, 64, 1), spots.get(1).pos());
		assertEquals(1, spots.get(1).count());
	}

	@Test
	void waterAndNight() {
		WalkSummary s = WalkSummary.of(log());
		assertEquals(1, s.inWater().size());
		assertEquals(A, s.inWater().get(0).villager());
		assertEquals(2, s.inWater().get(0).samples());
		assertEquals(new Pos(3, 62, 3), s.inWater().get(0).first());
		assertEquals(1, s.inWater().get(0).swimmingOut(), "swimming out of the water it started in");
		assertEquals(1, s.inWater().get(0).noDryWay(), "on a route with no dry way");
		assertEquals(0, s.inWater().get(0).onDryRoute());
		assertEquals(0, s.inWater().get(0).noRoute());
		assertEquals(1, s.nights().size());
		assertEquals(3, s.tracked(), "track lines");
	}

	@Test
	void markdownHasEverySection() {
		String md = WalkSummary.of(log()).markdown();
		assertTrue(md.contains("## Walks"), md);
		assertTrue(md.contains("| deposit | 3 | 2 | 67% | 1 | 0 | 0 | 0 | 200 | 900 | 1.50 | 1.50 | 1 | 1 | 0 |"), md);
		assertTrue(md.contains("| all | 5 | 3 | 60% |"), md);
		assertTrue(md.contains("### Stuck spots"), md);
		assertTrue(md.contains("| 5 64 5 | 3 |"), md);
		assertTrue(md.contains("### In water"), md);
		assertTrue(md.contains("| aaaaaaaa | farmer | 2 | 0 | 1 | 1 | 0 | 20 | 3 62 3 |"), md);
		assertTrue(md.contains("Water samples during walks on a dry route: 0."), md);
		assertTrue(md.contains("### Night check"), md);
		assertTrue(md.contains("| 1 | 13000 | bbbbbbbb | miner | 2 64 0 | 10 64 0 | 8.0 | home | 10 64 0 |"), md);
		assertTrue(md.contains("1 unreadable line"), md);
	}

	@Test
	void everyNightCheckIsListedEvenWithNobodyOut() {
		List<String> l = new ArrayList<>(log());
		l.add(WalkLog.nightCheck(13000, 1, 13000, 2, 2, 1));
		l.add(WalkLog.nightCheck(18000, 1, 18000, 2, 2, 2));
		WalkSummary s = WalkSummary.of(l);
		assertEquals(2, s.nightChecks().size());
		String md = s.markdown();
		assertTrue(md.contains("| 1 | 13000 | 2 | 2 | 1 | 1 |"), md);
		assertTrue(md.contains("| 1 | 18000 | 2 | 2 | 2 | 0 |"), md);
	}

	@Test
	void aNewSessionStartsTheWalkIdsAgain() {
		// a --reload-at run: the second process counts walk ids from 1 again after its session line
		List<String> l = new ArrayList<>();
		l.add(WalkLog.session("process start"));
		l.add(WalkLog.start(0, 1, A, "farmer", "deposit", O, new Pos(20, 64, 0), 1.5, true, false, false));
		l.add(WalkLog.end(100, 1, A, End.ARRIVED, "", 100, 30, 22, 20, new Pos(20, 64, 0), 0.5, 1, 0, 0, 100));
		l.add(WalkLog.note(150, "run starts"));
		l.add(WalkLog.session("process start"));
		l.add(WalkLog.start(200, 1, B, "miner", "home", O, new Pos(10, 64, 0), 1.0, true, false, false));
		l.add(WalkLog.end(300, 1, B, End.UNREACHABLE, "", 100, 3, 0, 10, O, 10, 0, 0, 1, 100));
		WalkSummary s = WalkSummary.of(l);
		assertEquals(1, s.byPurpose().get("deposit").arrived());
		assertEquals(1, s.byPurpose().get("home").unreachable());
		assertEquals(2, s.total().walks());
		assertEquals(0, s.badLines());
	}

	@Test
	void emptyLogSaysSo() {
		String md = WalkSummary.of(List.of()).markdown();
		assertTrue(md.contains("## Walks"));
		assertTrue(md.contains("No walks were logged"), md);
	}

	@Test
	void median() {
		assertEquals(2.5, WalkSummary.median(List.of(4.0, 1.0, 3.0, 2.0)), 1e-9);
		assertEquals(3.0, WalkSummary.median(List.of(5.0, 3.0, 1.0)), 1e-9);
		assertNull(WalkSummary.median(List.of()));
	}
}
