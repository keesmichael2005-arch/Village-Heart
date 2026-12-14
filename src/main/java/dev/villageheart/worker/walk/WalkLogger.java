package dev.villageheart.worker.walk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.sim.WalkLog;
import dev.villageheart.core.sim.WalkLog.End;
import dev.villageheart.core.sim.WalkLog.Pos;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The walk log's writer (#77, {@link WalkLog}). Off unless the JVM was started with {@code -Dvillageheart.walklog=<file>} (the layer 3
 * simulation sets it): in play {@link #ON} is false and the walker writes nothing, as DESIGN says. Server thread only.
 *
 * <p>A {@link Session} is one walk of one {@code WalkTo}: it starts on its first tick that walks (a walk that is already there on its first
 * tick is not logged) and ends when the walk arrives, gives up, is released, is begun again elsewhere (cut short) or is not ticked for
 * {@link #ABANDON_TICKS} (cut short: the job stopped ticking it).
 */
public final class WalkLogger {
	private WalkLogger() {}

	/** A walk not ticked for this long was dropped by its job (a day ended, a trip took over and the job started another walk). */
	public static final long ABANDON_TICKS = 1200;

	public static final boolean ON;
	private static BufferedWriter out;
	private static long nextId = 1;
	private static final Map<UUID, Session> CURRENT = new HashMap<>();
	private static final Set<Session> OPEN = new LinkedHashSet<>();

	static {
		String file = System.getProperty(WalkLog.PROPERTY);
		boolean on = false;
		if (file != null && !file.isBlank()) {
			try {
				Path p = Path.of(file);
				if (p.getParent() != null) Files.createDirectories(p.getParent());
				out = Files.newBufferedWriter(p, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
				on = true;
				out.write(WalkLog.session("opened by " + ProcessHandle.current().pid()));
				out.write('\n');
				VillageHeart.LOG.info("[walklog] writing walk events to {}", p.toAbsolutePath());
			} catch (IOException e) {
				VillageHeart.LOG.error("[walklog] cannot open {}", file, e);
			}
		}
		ON = on;
	}

	/** One walk being logged. */
	public static final class Session {
		final long id;
		String v = "?";
		String job = "-";
		String purpose;
		BlockPos goal;
		final double reach;
		long startTick, lastTick;
		double x, y, z;
		boolean hasPos, started, open, resumed, keepTrying, fastest;
		double straight, walked;
		long ticked;
		int plans, hopFails, stalls, routeLen;
		String mode = "NONE";
		/** The route being walked ({@link WalkLog#ROUTE_DRY}, {@link WalkLog#ROUTE_OUT}, {@link WalkLog#ROUTE_WET}), null without one. */
		String route;

		Session(String purpose, BlockPos goal, double reach, long now) {
			this.id = nextId++;
			this.purpose = purpose;
			this.goal = goal;
			this.reach = reach;
			this.startTick = now;
			this.lastTick = now;
			this.open = true;
		}

		public String purpose() { return purpose; }

		public BlockPos goal() { return goal; }

		public String mode() { return mode; }

		/** The route being walked, while the walk is on one (ROUTE mode); else null. */
		public String route() { return "ROUTE".equals(mode) ? route : null; }

		public void setPurpose(String p) { purpose = p; }

		Pos at() { return new Pos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); }

		double distLeft() {
			double dx = x - (goal.getX() + 0.5), dy = y - goal.getY(), dz = z - (goal.getZ() + 0.5);
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
	}

	private static Pos pos(BlockPos p) { return p == null ? null : new Pos(p.getX(), p.getY(), p.getZ()); }

	public static void write(String line) {
		if (out == null) return;
		try {
			out.write(line);
			out.write('\n');
		} catch (IOException e) {
			VillageHeart.LOG.error("[walklog] write failed", e);
		}
	}

	public static void flush() {
		if (out == null) return;
		try {
			out.flush();
		} catch (IOException e) {
			VillageHeart.LOG.error("[walklog] flush failed", e);
		}
	}

	/** A remark in the log (the run starts). */
	public static void note(long now, String text) {
		write(WalkLog.note(now, text));
		flush();
	}

	/** The walk of {@code walk}'s owner that began it: the class and method that called {@code WalkTo.begin}. */
	private static String caller() {
		return StackWalker.getInstance().walk(s -> s
				.filter(f -> !f.getClassName().equals(WalkLogger.class.getName()) && !f.getClassName().startsWith("dev.villageheart.worker.job.WalkTo"))
				.findFirst()
				.map(f -> WalkLog.purposeOf(f.getClassName(), f.getMethodName()))
				.orElse("?"));
	}

	/** A walk begins (not logged until its first tick that walks). The walk it replaces, if still open, was cut short. */
	public static Session begin(Session prev, BlockPos target, double reach, long now) {
		if (prev != null && prev.open) end(prev, End.CUT_SHORT, "begun again to " + target.toShortString(), now);
		return new Session(caller(), target, reach, now);
	}

	/** Before the walk's tick: where the villager is now (the distance walked counts every step). */
	public static void beforeTick(Session s, Villager v, long now, boolean keepTrying, boolean fastest) {
		if (s == null || !s.open) return;
		s.keepTrying = keepTrying;
		s.fastest = fastest;
		double nx = v.getX(), ny = v.getY(), nz = v.getZ();
		if (s.hasPos) {
			double dx = nx - s.x, dy = ny - s.y, dz = nz - s.z;
			double step = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (step < 8) s.walked += step; // a teleport is no walk
		} else {
			s.v = v.getUUID().toString();
			s.job = dev.villageheart.worker.WorkerAttachments.get(v).map(dev.villageheart.core.worker.WorkerData::jobId).orElse("-");
			s.startTick = now;
			s.straight = Math.sqrt(v.distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(s.goal)));
		}
		s.x = nx;
		s.y = ny;
		s.z = nz;
		s.hasPos = true;
		s.ticked++;
		s.lastTick = now;
		CURRENT.put(v.getUUID(), s);
	}

	/**
	 * After the walk's tick. Returns the session to keep: a walk that walks again after it had arrived (pushed off its spot) is a new,
	 * resumed one.
	 */
	public static Session afterTick(Session s, Villager v, BlockPos target, String state, String mode, boolean keepTrying, boolean fastest,
			String reason, long now) {
		if (s != null && !s.open && state.equals("WALKING")) {
			Session n = new Session(s.purpose, target, s.reach, now);
			n.resumed = true;
			beforeTick(n, v, now, keepTrying, fastest);
			s = n;
		}
		if (s == null || !s.open) return s;
		s.mode = mode;
		if (!s.started) {
			if (state.equals("ARRIVED")) { // already there: not a walk
				s.open = false;
				return s;
			}
			ensureStarted(s);
		}
		if (state.equals("ARRIVED")) end(s, End.ARRIVED, "", now);
		else if (state.equals("UNREACHABLE")) end(s, End.UNREACHABLE, reason, now);
		return s;
	}

	/** @param end the route's last column (null without a route), {@code len} its columns */
	public static void plan(Session s, long now, String mode, String status, int len, BlockPos end, BlockPos goal, boolean wide, String note) {
		plan(s, now, mode, status, len, end, goal, wide, note, null);
	}

	/** @param route what kind of route was planned ({@link WalkLog#ROUTE_DRY} ...), null for none */
	public static void plan(Session s, long now, String mode, String status, int len, BlockPos end, BlockPos goal, boolean wide, String note, String route) {
		if (s == null || !s.open) return;
		s.plans++;
		if (end != null) {
			s.routeLen = len;
			s.route = route;
		}
		ensureStarted(s);
		write(WalkLog.plan(now, s.id, s.v, mode, status, len, pos(end), pos(goal), wide, note));
	}

	public static void hopFailed(Session s, long now, BlockPos at, List<int[]> blocked, int failsInRow) {
		if (s == null || !s.open) return;
		s.hopFails++;
		ensureStarted(s);
		write(WalkLog.hopFailed(now, s.id, s.v, pos(at), blocked, failsInRow));
	}

	public static void backUp(Session s, long now, BlockPos at, int steps) {
		if (s == null || !s.open) return;
		ensureStarted(s);
		write(WalkLog.backUp(now, s.id, s.v, pos(at), steps));
	}

	public static void direct(Session s, long now, BlockPos at, String reason) {
		if (s == null || !s.open) return;
		ensureStarted(s);
		write(WalkLog.direct(now, s.id, s.v, pos(at), reason));
	}

	public static void pass(Session s, long now, BlockPos at, String how, int other) {
		if (s == null || !s.open) return;
		ensureStarted(s);
		write(WalkLog.pass(now, s.id, s.v, pos(at), how, other));
	}

	public static void stall(Session s, long now, BlockPos at, double dist) {
		if (s == null || !s.open) return;
		s.stalls++;
		ensureStarted(s);
		write(WalkLog.stall(now, s.id, s.v, pos(at), dist));
	}

	public static void retarget(Session s, long now, BlockPos goal) {
		if (s == null || !s.open) return;
		if (now < 0) now = s.lastTick;
		s.goal = goal;
		if (s.started) write(WalkLog.retarget(now, s.id, s.v, pos(goal)));
	}

	/** The walk was released or cleared by its job. */
	public static void released(Session s, long now, String reason) {
		if (s == null || !s.open) return;
		if (now < 0) now = s.lastTick;
		if (!s.started) {
			s.open = false;
			return;
		}
		end(s, End.RELEASED, reason, now);
	}

	/** Events before the first walking tick (a plan made on the first tick) need the start line first. */
	private static void ensureStarted(Session s) {
		if (s.started || !s.hasPos) return;
		s.started = true;
		OPEN.add(s);
		write(WalkLog.start(s.startTick, s.id, s.v, s.job, s.purpose, pos(BlockPos.containing(s.x, s.y, s.z)), pos(s.goal), s.reach, s.keepTrying,
				s.fastest, s.resumed));
	}

	private static void end(Session s, End how, String reason, long now) {
		s.open = false;
		OPEN.remove(s);
		if (!s.started) return;
		write(WalkLog.end(now, s.id, s.v, how, reason, now - s.startTick, s.walked, s.routeLen, s.straight, s.at(), s.distLeft(), s.plans, s.hopFails,
				s.stalls, s.ticked));
		flush(); // a GameTest run with the log on has no sweep to flush it
	}

	/** The walk the villager ticked within the last {@code within} ticks, or null. */
	public static Session current(UUID villager, long now, long within) {
		Session s = CURRENT.get(villager);
		return s != null && s.open && now - s.lastTick <= within ? s : null;
	}

	/** Ends the walks nobody ticks any more as cut short, and flushes the file. */
	public static void sweep(long now) {
		for (Session s : new ArrayList<>(OPEN)) {
			if (now - s.lastTick > ABANDON_TICKS) end(s, End.CUT_SHORT, "not ticked for " + (now - s.lastTick) + " ticks", s.lastTick);
		}
		flush();
	}

	/** The run ends: every walk still going is written as open. */
	public static void finish(long now) {
		for (Session s : new ArrayList<>(OPEN)) end(s, End.OPEN, "run ended", now);
		CURRENT.clear();
		flush();
	}
}
