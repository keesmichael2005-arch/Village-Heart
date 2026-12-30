package dev.villageheart.worker.job;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.BlockedSpots;
import dev.villageheart.core.walk.Passing;
import dev.villageheart.core.walk.RoutePlanner;
import dev.villageheart.core.walk.StepAside;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkClock;
import dev.villageheart.core.walk.WalkCosts;
import dev.villageheart.core.walk.WalkMap;
import dev.villageheart.core.worker.LivelyRules;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.worker.walk.WalkLogger;
import dev.villageheart.worker.walk.WalkMaps;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Walking to a spot that may be far, behind walls, up a ladder or on a deck. A hired walk plans one route all the way to the target over
 * the live 3D walk map ({@link WalkMaps}, {@link RoutePlanner}): every spot a villager can stand in, inside rooms, on decks and under them,
 * through doors and gates, up ladders, over bridges. It stays on roads and bridges whenever a road connects and keeps out of water when
 * there is a dry way. The route is walked in hops of about {@link Balance#WALK_HOP_BLOCKS} cells: each hop is handed to Minecraft's own
 * walker as a path of the route's own cells, so the walker only moves from cell to cell (and climbs), and the path is published in the
 * PATH memory so {@code InteractWithDoor} still opens the doors on the way. When the route ends beside the target (a bed, a workstation),
 * Minecraft's own walker does the last block or two.
 *
 * <p>A hop that does not get on (something the map has not seen yet) marks that stretch of cells blocked for
 * {@link Balance#WALK_BLOCKED_TICKS} and the route is planned again from where the walker stands. With no route forward, or off the map,
 * the walker backs up along the trail it came by (its last {@link Balance#WALK_TRAIL_BLOCKS} blocks) to the last spot on the map and plans
 * again.
 *
 * <p>There is no total walk time cap. A walk whose villager has not moved a block in {@link Balance#WALK_STALL_TICKS} is stalled (no chat
 * line since #100). A walk to a job target then returns {@link State#UNREACHABLE}, so the job tries another target or tries again later. A walk
 * with no other place to go ({@link #keepTrying}: home, Storage, the bell, the tool chest) keeps walking. Not saved. WALK_TARGET is never
 * set, so it does not collide with {@code DepositTrip}.
 *
 * <p>Livelier walkers (#94): a hired villager walks at its own speed ({@link LivelyRules#speedFactor}), turns its head to a villager or
 * player within {@link Balance#WALK_LOOK_RANGE} when nothing else asks it to look somewhere, and two hired walkers passing within
 * {@link Balance#GREET_RANGE} now and then stop, face each other and greet ({@link LivelyRules#mayGreet}). The greeting stop does not count
 * for the stall, hop or jam clocks.
 */
public final class WalkTo {
	public enum State { WALKING, ARRIVED, UNREACHABLE }

	/** How the walk is going: not decided yet, Minecraft's own walker to the target, along a planned route, or back along the trail. */
	private enum Mode { NONE, DIRECT, ROUTE, BACK }

	private static final int RANGE = Balance.WALK_RANGE;
	private static final float NODES = 4.0F;
	private static final float SPEED = 0.5F;
	private static final int REPATH_TICKS = 10;
	/** A hop is done when the villager is this close (flat) to its point. */
	private static final double HOP_REACH = 3.0;
	/** A hop walks the route's own cells from the one nearest the villager when it is within this distance of it; farther off, the route is planned again. */
	private static final double ROUTE_BESIDE = 2.5;
	/** Vanilla's path cost of a water cell. */
	private static final float VANILLA_WATER_MALUS = 8.0F;
	/** Two villagers squeezing through one door push each other off the doorway and both stop: after this long without a step, one waits. */
	private static final int JAM_TICKS = 30;
	/** The walker that gives way in a jam moves at least this far (flat), or it stays in the way it is meant to clear. */
	private static final double YIELD_MIN = 1.5;
	/** The trail each villager came by (kept across walks; lost when the entity unloads). */
	private static final Map<Villager, Trail> TRAILS = new WeakHashMap<>();

	private BlockPos target;
	private double reach;
	private double closest;
	private long start;
	/** The stall clock: when the walker last moved a block. */
	private final WalkClock clock = new WalkClock();
	private long nextPathAt;
	/** Where the pathfinder could get no nearer: while the villager stays there it counts as arrived. */
	private Vec3 settled;
	/** The path this class handed to the navigation: when the navigation holds another one, vanilla replaced it. */
	private Path mine;
	/** The last path planned here (kept when the navigation drops it: the jam rule reads where the walker was heading). */
	private Path lastPath;
	/**
	 * The idler this walk last asked to step aside, and where it stood then: asked again while it has not moved a block, the walker no longer
	 * waits for it (the hop clock runs, so the walker goes round or waits as for any blocked stretch).
	 */
	private int askedId = -1;
	private Vec3 askedFrom;
	/** Jam breaker: where the villager was {@link #JAM_TICKS} ago. */
	private Vec3 jamAnchor;
	private long jamAt;
	/**
	 * Giving way in a jam: until when this walker stays out of the way (at most {@link #GIVE_WAY_MIN} + {@link #GIVE_WAY_SPREAD} ticks from
	 * when it stepped back) and where it stepped back to. A new target or a path planned anew does not end it early, nor make it longer; the
	 * end of the walk does (#154).
	 */
	private long giveWayUntil = Long.MIN_VALUE;
	private Vec3 giveWayTo;
	private static final int GIVE_WAY_MIN = 30;
	private static final int GIVE_WAY_SPREAD = 30;
	/** The last tick this walk was ticked, kept across {@link #begin}: a walk begun again while it is under way is the same walk to a new spot. */
	private long tickedAt = Long.MIN_VALUE;
	/** False for a guard on patrol / alarm: the shortest dry way (ground costs the same as road), water still dear. */
	private boolean preferPath = true;
	private Mode mode = Mode.NONE;
	/** The planned route (ROUTE mode: its cells) and the indices of its hop points; {@link #hopIdx} is the hop being walked. */
	private List<RoutePlanner.Step> route;
	private int[] hops;
	private int hopIdx;
	/**
	 * The farthest route cell the walker has come to (ROUTE mode). It is looked for only a few cells ahead along the route
	 * ({@link #PROGRESS_AHEAD}), so a later stretch of the route that passes close by on the far side of a wall or a floor never counts as
	 * reached.
	 */
	private int progress;
	/** How many cells ahead of {@link #progress} along the route the walker is looked for. */
	private static final int PROGRESS_AHEAD = 6;
	/** A route cell is come to within this distance across and a block up or down. */
	private static final double PROGRESS_NEAR = 1.5;
	/** A hop point counts as reached this many cells before it along the route (the next hop is planned at once). */
	private static final int HOP_AHEAD = 3;
	/** When the current hop (or trail hop) started, or the walker last moved a block on it. */
	private long hopAt;
	/** Hops failed in a row since the last one reached. */
	private int failsInRow;
	/** The walker already backed up along its trail since it last reached a hop: it does not do so again. */
	private boolean backedUp;
	/** BACK mode: how many trail records back the last spot on the map is. */
	private int backLeft;
	/** A walk with no other place to go: a stall does not end it. */
	private boolean keepTrying;
	/** The usual search box round the two ends found no route: this walk plans in the widest box ({@link RoutePlanner#planWide}). */
	private boolean wide;
	/** True from a stall of a walk that keeps trying until it moves a block or arrives. */
	private boolean stalled;
	/** Whether {@link #showStall} put the status on the Villagers tab (kept across {@link #begin}: it still has to be taken down). */
	private boolean stallShown;
	/** The walk log's record of this walk (#77): null unless the simulation turned the log on ({@link WalkLogger#ON}). */
	private WalkLogger.Session log;
	/**
	 * The last route planned, kept across walks: a walk begun again to the same place soon after (the bell meeting starts a walk each time
	 * the villager is jostled off its spot) walks it again from the cell beside the villager instead of planning a new one.
	 */
	private List<RoutePlanner.Step> lastRoute;
	private BlockPos lastRouteTarget;
	private boolean lastRoutePreferPath;
	private long lastRouteAt;
	private String lastRouteKind;
	/** A route is reused for this long after it was planned (a minute); then a walk plans afresh. */
	private static final int REUSE_TICKS = 1200;
	/** The walker's own small preference among roads it planned {@link #lastRoute} with ({@link WalkCosts#forWalker}). */
	private long lastRouteSeed;

	/**
	 * Every walker on a route this tick (#79 phase 3): which way it is heading along its route, so walkers coming the other way can pass it
	 * ({@link Passing}). Entries older than a tick are stale.
	 */
	private record Heading(long t, double hx, double hz) {}

	private static final Map<Villager, Heading> HEADINGS = new WeakHashMap<>();
	/** Passing an oncoming walker: what this walker is doing about it, for which walker, since when, and where it stands meanwhile. */
	private Passing.Action passing = Passing.Action.GO;
	private int passOther = -1;
	private long passSince;
	private long passSpot = WalkMap.NONE;
	/** After a pass ran out of time, passing is left to the jam rules until then. */
	private long passOffUntil = Long.MIN_VALUE;
	/** A step aside lasts at most this long. */
	private static final int ASIDE_MAX_TICKS = 60;
	/** A wait before a narrow stretch lasts at most this long (a bridge of 40 blocks takes the other walker about that). */
	private static final int WAIT_MAX_TICKS = 240;
	/** Villagers standing about are looked for this far (flat) round the walker: they take up the cells beside the way. */
	private static final double PASS_AROUND = 4.0;
	/** Walkers on a route are looked for this far (flat): the far end of a narrow stretch ({@link Passing#NARROW_MAX}) and a bit. */
	private static final double PASS_FAR = Passing.NARROW_MAX + 6.0;

	public boolean active() { return target != null; }

	public BlockPos target() { return target; }

	/** Same, with no relaxed arrival: only {@code reach} counts. */
	public WalkTo begin(BlockPos target, double reach, long now) { return begin(target, reach, reach, now); }

	/**
	 * @param reach   arrived when the villager is this close (3D, to the bottom centre of {@code target})
	 * @param closest also arrived when the pathfinder can get no nearer (a partial path of one node: the target is behind leaves, a
	 *                fence or water) and the villager is within this distance
	 */
	public WalkTo begin(BlockPos target, double reach, double closest, long now) {
		// A walk under way that gets a new target (the alarm spot follows the hostile) is still held up at the same place: its jam clock and
		// its wait go on. Starting them again at every new spot kept two guards jammed in a doorway (#154).
		if (this.target == null || tickedAt == Long.MIN_VALUE || now - tickedAt > 5) forgetJam();
		this.target = target;
		this.reach = reach;
		this.closest = closest;
		this.start = now;
		this.clock.start(now);
		this.nextPathAt = now;
		this.lastTickAt = Long.MIN_VALUE;
		this.settled = null;
		this.lastPath = null;
		this.askedId = -1;
		this.askedFrom = null;
		this.reason = "";
		this.preferPath = true;
		this.keepTrying = false;
		this.stalled = false;
		forgetRoute();
		this.failsInRow = 0;
		this.backedUp = false;
		this.wide = false;
		this.waitLogged = "";
		if (WalkLogger.ON) log = WalkLogger.begin(log, target, reach, now);
		return this;
	}

	/**
	 * What the walk is for in the walk log (deposit, home, bell, ...). Without it the log names the class and method that began the walk.
	 * Nothing else reads it.
	 */
	public WalkTo purpose(String purpose) {
		if (log != null) log.setPurpose(purpose);
		return this;
	}

	/** Patrol / on-duty: the shortest dry way over the map, not the roads. */
	public WalkTo fastest() {
		this.preferPath = false;
		return this;
	}

	/** Home, Storage, the bell, the tool chest: after a stall go on walking instead of giving the target up. */
	public WalkTo keepTrying() {
		keepTrying = true;
		return this;
	}

	/** True while a walk that keeps trying is stalled. */
	public boolean stalled() { return stalled; }

	/** For a walk that keeps trying: the Villagers tab says the place cannot be reached while it is stalled. */
	public void showStall(Villager v) {
		if (stalled) {
			WorkerStatuses.set(v.getUUID(), WorkerStatus.SITE_UNREACHABLE);
			stallShown = true;
		} else if (stallShown) {
			if (WorkerStatuses.get(v.getUUID()) == WorkerStatus.SITE_UNREACHABLE) WorkerStatuses.set(v.getUUID(), null);
			stallShown = false;
		}
	}

	/** Keeps the stall statistics but points at a new spot (an item that rolled). */
	public void retarget(BlockPos newTarget) {
		if (target == null || newTarget.distSqr(target) < 4) return;
		target = newTarget;
		if (WalkLogger.ON) WalkLogger.retarget(log, lastTickAt == Long.MIN_VALUE ? -1 : lastTickAt, newTarget);
		settled = null;
		nextPathAt = 0;
		lastPath = null; // a path to the old spot: the jam rule must not read the cells ahead from it
		forgetRoute();
		failsInRow = 0;
		backedUp = false;
		wide = false;
	}

	/** The walk is over, or was not ticked for a while: nobody is held up any more, and nobody waits. */
	private void forgetJam() {
		jamAnchor = null;
		giveWayUntil = Long.MIN_VALUE;
		giveWayTo = null;
	}

	/** True while this walker stays out of the way of the one it was jammed with. */
	private boolean givingWay(long now) { return now < giveWayUntil; }

	private void forgetRoute() {
		passing = Passing.Action.GO;
		passOther = -1;
		passSpot = WalkMap.NONE;
		mode = Mode.NONE;
		route = null;
		hops = null;
		hopIdx = 0;
		progress = 0;
		straightTo = -1;
		backLeft = 0;
		directRecheckAt = Long.MAX_VALUE;
	}

	/**
	 * Moves {@link #progress} on to the farthest route cell within {@link #PROGRESS_AHEAD} cells of it that the walker is at. On a hop
	 * walked in a straight line ({@link #straightTo}) the line may run up to a couple of blocks from the route's own cells, over ground
	 * checked open and level: there any cell of the hop within {@link #ROUTE_BESIDE} counts.
	 */
	private void trackProgress(Villager v) {
		boolean straight = straightTo > progress;
		int last = straight ? Math.min(route.size() - 1, straightTo) : Math.min(route.size() - 1, progress + PROGRESS_AHEAD);
		double near = straight ? ROUTE_BESIDE : PROGRESS_NEAR;
		for (int i = last; i > progress; i--) {
			RoutePlanner.Step s = route.get(i);
			double dx = v.getX() - (s.x() + 0.5), dz = v.getZ() - (s.z() + 0.5);
			if (dx * dx + dz * dz <= near * near && Math.abs(v.getY() - s.y()) <= 1.0) {
				progress = i;
				return;
			}
		}
	}

	/** The last route cell of the hop being walked in a straight line, or -1 (the hop walks the route's own cells). */
	private int straightTo = -1;

	/** Called with each idler (villager, golem, trader) a walker asks to step aside (tests observe it; null in play). */
	private static java.util.function.Consumer<Mob> nudgeSeam;

	public static void setNudgeListenerForTest(java.util.function.Consumer<Mob> listener) { nudgeSeam = listener; }

	/** Tests walk a plain villager as a hired one (map route, dear water): a hired villager's brain would walk by itself. */
	private static boolean routeAllForTest;

	public static void setRouteAllForTest(boolean on) { routeAllForTest = on; }

	/** The trail the villager came by (for tests). */
	public static Trail trail(Villager v) {
		return TRAILS.computeIfAbsent(v, k -> new Trail(Balance.WALK_TRAIL_BLOCKS));
	}

	/**
	 * An idler that stands in this walker's way: on one of the next cells of its path (the node it is heading for, the one before and the
	 * two after, each a 1 x 2 x 1 box) or within a block of it, standing still (navigation idle or no horizontal motion). It is asked to
	 * step aside, because no other rule moves it and it can idle there longer than {@link Balance#WALK_STALL_TICKS} (an idler on the
	 * grass in front of a door, two cells from a walker that stopped inside). Who may be asked: {@link #mayAsk}.
	 */
	private static PathfinderMob idleBlocker(Villager v, Path path, boolean live) {
		java.util.List<net.minecraft.world.phys.AABB> cells = new java.util.ArrayList<>();
		// with a live path also the cell just passed and a block around the walker (it pushes against the idler); once the navigation
		// gave up only the cells ahead on the last planned path count, so a villager that merely stands nearby is left alone
		if (live) cells.add(v.getBoundingBox().inflate(1.0));
		if (path != null && path.getNodeCount() > 0) {
			int next = Math.min(path.getNextNodeIndex(), path.getNodeCount() - 1);
			int i0 = live ? Math.max(0, next - 1) : next;
			for (int i = i0; i < Math.min(path.getNodeCount(), i0 + 4); i++) {
				BlockPos n = path.getNode(i).asBlockPos();
				cells.add(new net.minecraft.world.phys.AABB(n.getX(), n.getY(), n.getZ(), n.getX() + 1, n.getY() + 2, n.getZ() + 1));
			}
		}
		PathfinderMob best = null;
		for (PathfinderMob o : v.level().getEntitiesOfClass(PathfinderMob.class, v.getBoundingBox().inflate(4.0), x -> x != v && mayAsk(x))) {
			if (!o.getNavigation().isDone() && o.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4) continue; // walking through
			boolean inTheWay = false;
			for (var c : cells) if (c.intersects(o.getBoundingBox())) inTheWay = true;
			if (inTheWay && (best == null || o.distanceToSqr(v) < best.distanceToSqr(v))) best = o;
		}
		return best;
	}

	/**
	 * Who may be asked to step aside (#26): a plain villager, an iron golem or a wandering trader. Never one of our workers (two walkers
	 * settle it by the id rule; a worker standing at its work keeps working), a trading or sleeping one, a golem that is fighting, nor one
	 * with no AI, on a lead or riding something (it cannot walk off: the walker goes round or waits as for any blocked stretch).
	 */
	private static boolean mayAsk(PathfinderMob o) {
		if (!o.isAlive() || o.isNoAi() || o.isLeashed() || o.isPassenger() || o.isSleeping()) return false;
		if (o instanceof Villager vi && dev.villageheart.worker.WorkerAttachments.isWorker(vi)) return false;
		if (o instanceof AbstractVillager av && av.isTrading()) return false;
		// #118: a villager sheltering (or celebrating after it) stays where its shelter keeps it: asked aside it could be walked out of the room
		if (o instanceof Villager vi && dev.villageheart.worker.shelter.ShelterHold.holds(vi.getBrain())) return false;
		if (o instanceof IronGolem g && g.getTarget() != null) return false;
		return o instanceof Villager || o instanceof IronGolem || o instanceof WanderingTrader;
	}

	/** At most this many step-aside spots are checked with the idler's own pathfinder. */
	private static final int ASIDE_TRIES = 6;
	/** The walker's way ahead counts this many cells of its route (or nodes of its path) for where an idler may not step. */
	private static final int WAY_AHEAD = 10;

	/**
	 * Asks {@code o} to step aside to a spot it can walk to, off this walker's way ({@link StepAside}). A villager gets a vanilla WALK_TARGET
	 * there (vanilla's MoveToTargetSink walks it): the map is made for a villager's body, so the map's own moves are its reach. A golem
	 * (another size, opens no doors) or a trader gets a path of its own navigation, to the first spot its own pathfinder reaches. False when
	 * there is no such spot: it is not asked.
	 */
	private boolean stepAside(PathfinderMob o, Villager from, Path path, long now) {
		Aside aside = asideSpot(o, from, path, now);
		if (aside == null) return false;
		if (o instanceof Villager vi) {
			vi.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new net.minecraft.world.entity.ai.memory.WalkTarget(aside.to(), SPEED, 0));
		} else if (aside.path() == null || !o.getNavigation().moveTo(aside.path(), o instanceof IronGolem ? GOLEM_ASIDE_SPEED : SPEED)) {
			return false;
		}
		if (nudgeSeam != null) nudgeSeam.accept(o);
		return true;
	}

	/** An iron golem steps aside at about a villager's walking pace (its own stroll is 0.6 of its slower base speed). */
	private static final double GOLEM_ASIDE_SPEED = 1.0;

	/** Where an idler steps aside to, and (for one walked by its navigation, or a spot off the map) its own path there. */
	private record Aside(BlockPos to, Path path) {}

	/** The first step-aside spot the idler can reach, or null. */
	private Aside asideSpot(PathfinderMob o, Villager from, Path path, long now) {
		if (o.level() instanceof ServerLevel level) {
			WalkMap map = WalkMaps.map(level);
			long at = map.standCell(o.getBlockX(), o.getBlockY(), o.getBlockZ());
			if (at != WalkMap.NONE) {
				BlockedSpots blocked = WalkMaps.blocked(level);
				int tries = 0;
				for (long c : StepAside.spots(map, at, from.getX(), from.getZ(), wayAhead(from, path), x -> blocked.blockedCell(x, now))) {
					BlockPos to = new BlockPos(Trail.unpackX(c), Trail.unpackY(c), Trail.unpackZ(c));
					if (o instanceof Villager) return new Aside(to, null); // reached over the map's moves: a villager's own
					if (tries++ >= ASIDE_TRIES) break;
					Path p = o.getNavigation().createPath(to, 0);
					if (p != null && p.canReach()) return new Aside(to, p);
				}
				return null;
			}
		}
		// the idler is off the map (up on leaves, a spot the map has not built yet): a random spot away from the walker, checked with its
		// own pathfinder
		for (int i = 0; i < 3; i++) {
			Vec3 away = net.minecraft.world.entity.ai.util.LandRandomPos.getPosAway(o, 4, 2, from.position());
			if (away == null) away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(o, 4, 2, from.position());
			if (away == null) continue;
			Path p = o.getNavigation().createPath(BlockPos.containing(away), 0);
			if (p != null && p.canReach()) return new Aside(p.getTarget(), p);
		}
		return null;
	}

	/** The cells of this walker's way: where it stands, its route ahead (ROUTE mode) and the nodes ahead on its path. */
	private List<Long> wayAhead(Villager v, Path path) {
		List<Long> way = new java.util.ArrayList<>();
		way.add(WalkMap.cell(v.getBlockX(), v.getBlockY(), v.getBlockZ()));
		if (mode == Mode.ROUTE && route != null) {
			for (int i = Math.max(0, progress - 1); i < Math.min(route.size(), progress + WAY_AHEAD); i++) {
				RoutePlanner.Step s = route.get(i);
				way.add(WalkMap.cell(s.x(), s.y(), s.z()));
			}
		}
		if (path != null) {
			for (int i = Math.max(0, path.getNextNodeIndex() - 1); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + WAY_AHEAD); i++) {
				BlockPos n = path.getNode(i).asBlockPos();
				way.add(WalkMap.cell(n.getX(), n.getY(), n.getZ()));
			}
		}
		return way;
	}

	/**
	 * Where the walker that gives way in a jam goes: back along its path, up to 4 nodes. Two walkers that leave one room side by side
	 * (guards called out by the alarm) are both on the first node of a path planned from the cell in front of the door, so "back" is the
	 * cell the walker stands in: it stepped into the middle of the doorway it was meant to clear, and the two stayed jammed (#58). When the
	 * other one is walking too, it steps a few blocks away from where its path was heading instead. A neighbour that stands still (NoAI, or
	 * done walking) gains nothing from the room, so the walker stays and the stall rule decides, as before.
	 */
	private static Vec3 yieldSpot(Villager v, Path path, boolean otherWalks) {
		Vec3 back = Vec3.atBottomCenterOf(path.getNode(Math.max(0, path.getNextNodeIndex() - 4)).asBlockPos());
		double dx = back.x - v.getX(), dz = back.z - v.getZ();
		if (!otherWalks || dx * dx + dz * dz >= YIELD_MIN * YIELD_MIN) return back;
		Vec3 ahead = Vec3.atBottomCenterOf(path.getNextNode().asBlockPos());
		Vec3 away = net.minecraft.world.entity.ai.util.LandRandomPos.getPosAway(v, 4, 2, ahead);
		if (away == null) away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(v, 4, 2, ahead);
		return away != null ? away : back;
	}

	/** Horizontal distance. */
	private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }

	/** True when a villager with the lower id within a block is walking itself (it can use the room this one makes). */
	private static boolean walkingNeighbour(Villager v) {
		for (Villager o : v.level().getEntitiesOfClass(Villager.class, v.getBoundingBox().inflate(1.0), x -> x != v && x.isAlive())) {
			if (o.getId() < v.getId() && !o.isNoAi() && !o.getNavigation().isDone()) return true;
		}
		return false;
	}

	/** True when another villager stands within a block and has the lower id: this one gives way. */
	private static boolean jamNeighbour(Villager v) {
		for (Villager o : v.level().getEntitiesOfClass(Villager.class, v.getBoundingBox().inflate(1.0), x -> x != v && x.isAlive())) {
			if (o.getId() < v.getId()) return true;
		}
		return false;
	}

	public void clear() {
		if (WalkLogger.ON) WalkLogger.released(log, -1, "cleared");
		target = null;
		forgetJam();
	}

	/**
	 * Ends a walk for good: forgets the target, stops the navigation and erases the PATH memory. The vanilla {@code MoveToTargetSink} only
	 * starts while PATH is absent, so a path left behind by a walk that was cut short (the work day ended on the way) would keep a worker
	 * from ever walking to its bed again.
	 */
	public void release(Villager v) {
		if (WalkLogger.ON) WalkLogger.released(log, v.level().getGameTime(), "released");
		stalled = false;
		showStall(v); // nobody is walking there any more, so the tab stops saying they cannot get there
		target = null;
		forgetJam();
		forgetRoute();
		lastPath = null;
		if (mine != null || v.getBrain().hasMemoryValue(MemoryModuleType.PATH)) {
			v.getNavigation().stop();
			v.getBrain().eraseMemory(MemoryModuleType.PATH);
		}
		mine = null;
	}

	/** The 3D distance from the villager to the bottom centre of the target block. */
	public static double distance(Villager v, BlockPos target) { return v.position().distanceTo(Vec3.atBottomCenterOf(target)); }

	/** Why the last {@link State#UNREACHABLE} was reported (for logs). */
	public String reason() { return reason; }

	private String reason = "";
	private long lastTickAt = Long.MIN_VALUE;

	/** How many ticks this walker has returned {@link State#WALKING}, over all its walks (a job's log tells a step-in from standing still). */
	public long walkingTicks() { return walkingTicks; }

	private long walkingTicks;

	public State tick(Villager v, long now) {
		State st;
		if (!WalkLogger.ON || target == null) st = walk(v, now);
		else {
			WalkLogger.beforeTick(log, v, now, keepTrying, !preferPath);
			st = walk(v, now);
			if (target != null) log = WalkLogger.afterTick(log, v, target, st.name(), mode.name(), keepTrying, !preferPath, reason, now);
		}
		if (st == State.WALKING) {
			walkingTicks++;
			walkedAt = now;
			WALKERS.put(v, this);
			if (!GREETING.containsKey(v)) lookAtPassersBy(v, now);
		}
		return st;
	}

	// ---- livelier walkers (#94) -------------------------------------------------------------------------------------------------------

	/** The last tick this walk returned {@link State#WALKING}. */
	private long walkedAt = Long.MIN_VALUE;
	/** The walk each villager walked last (greetings look for walkers passing each other). */
	private static final Map<Villager, WalkTo> WALKERS = new WeakHashMap<>();
	/** A greeting under way: with whom, until when. Kept by villager, whichever of its walks is ticked. Runtime only. */
	private record Greeting(Villager other, long until) {}

	private static final Map<Villager, Greeting> GREETING = new WeakHashMap<>();
	/** When each villager last greeted (the cooldown is the villager's, over all its walks). Runtime only. */
	private static final Map<Villager, Long> LAST_GREET = new WeakHashMap<>();
	private static final LivelyRules.Encounters ENCOUNTERS = new LivelyRules.Encounters();
	private static long encountersPrunedAt;
	/** Tests: a villager walked as a lively hired one with this speed factor and greeting chance, in place of the rules. */
	private record LivelyForTest(double speed, double greet) {}

	private static final Map<Villager, LivelyForTest> LIVELY_FOR_TEST = new WeakHashMap<>();
	/** The passer-by this walker looks at, looked for again every {@link #LOOK_SCAN_TICKS}. */
	private net.minecraft.world.entity.LivingEntity lookAt;
	private long lookScanAt = Long.MIN_VALUE;
	private static final int LOOK_SCAN_TICKS = 10;

	/**
	 * Tests: walks {@code v} (hired or a plain test walker) as a lively hired villager: at {@code speedFactor} times the base speed (1 for a
	 * timing test), looking at passers-by, and greeting a passing walker with {@code greetChance} (1 always, 0 never) per encounter.
	 */
	public static void setLivelyForTest(Villager v, double speedFactor, double greetChance) {
		LIVELY_FOR_TEST.put(v, new LivelyForTest(speedFactor, greetChance));
	}

	/** True while {@code v} stands greeting another walker (tests read it). */
	public static boolean greeting(Villager v) { return GREETING.containsKey(v); }

	/** A hired villager that is not a guard (or a test's walker): it walks at its own speed, looks at passers-by and may greet. */
	private static boolean lively(Villager v) {
		return LIVELY_FOR_TEST.containsKey(v)
				|| dev.villageheart.worker.WorkerAttachments.isWorker(v) && !dev.villageheart.worker.guard.Guards.isGuard(v);
	}

	/**
	 * The villager's walk pace factor (its pace over the base pace): the test's, else its own for a hired non-guard
	 * ({@link LivelyRules#speedFactor}), else 1. The speed setting is {@link #speedFor}.
	 */
	public static double speedFactor(Villager v) {
		LivelyForTest t = LIVELY_FOR_TEST.get(v);
		if (t != null) return t.speed();
		double f = lively(v) ? LivelyRules.speedFactor(WalkCosts.seedOf(v.getUUID())) : 1.0;
		// #132: a Timid villager hurries to shelter
		if (v.getBrain().isActive(dev.villageheart.worker.WorkerBrain.SHELTER)) {
			f *= dev.villageheart.core.people.TraitEffects.shelterSpeed(dev.villageheart.people.PeopleBook.traits(v));
		}
		return f;
	}

	private static float speed(Villager v) { return speedFor(v, SPEED); }

	/** The speed setting that walks {@code v} at its own pace ({@link #speedFactor}) where {@code base} walks the base pace. */
	public static float speedFor(Villager v, float base) { return (float) (base * LivelyRules.speedSetting(speedFactor(v))); }

	/**
	 * On a walk the head turns to the nearest villager or player within {@link Balance#WALK_LOOK_RANGE} (the body keeps following the
	 * path). A look target the job or the brain set (a chest, a crop, the workstation) wins.
	 */
	private void lookAtPassersBy(Villager v, long now) {
		if (!lively(v)) return;
		if (v.getBrain().hasMemoryValue(MemoryModuleType.LOOK_TARGET)) return;
		double r = Balance.WALK_LOOK_RANGE;
		if (lookScanAt == Long.MIN_VALUE || now - lookScanAt >= LOOK_SCAN_TICKS || now < lookScanAt) {
			lookScanAt = now;
			lookAt = null;
			double best = r * r;
			for (net.minecraft.world.entity.LivingEntity e : v.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
					v.getBoundingBox().inflate(r, 2, r), e -> e != v && e.isAlive() && !e.isSpectator()
							&& (e instanceof Villager || e instanceof net.minecraft.world.entity.player.Player))) {
				double d = e.distanceToSqr(v);
				if (d <= best) {
					best = d;
					lookAt = e;
				}
			}
		}
		if (lookAt != null && lookAt.isAlive() && lookAt.level() == v.level() && lookAt.distanceToSqr(v) <= (r + 0.5) * (r + 0.5)) {
			v.getLookControl().setLookAt(lookAt);
		}
	}

	/** The chance that these two walkers greet (#132): {@link Balance#GREET_CHANCE} times both villagers' Chatty/Shy factor, at most 1. */
	private static double greetChance(Villager v, Villager o) {
		double f = dev.villageheart.core.people.TraitEffects.greet(dev.villageheart.people.PeopleBook.traits(v))
				* dev.villageheart.core.people.TraitEffects.greet(dev.villageheart.people.PeopleBook.traits(o));
		var server = v.level().getServer();
		if (server != null) {
			// friends greet twice as often; villagers who dislike each other never greet
			if (dev.villageheart.people.PeopleBook.dislike(server, v.getUUID(), o.getUUID())) return 0.0;
			if (dev.villageheart.people.PeopleBook.friends(server, v.getUUID(), o.getUUID())) f *= 2.0;
		}
		return Math.min(1.0, Balance.GREET_CHANCE * f);
	}

	/** The greeting as the rules see this walker ({@link LivelyRules.Greeter}). */
	private static LivelyRules.Greeter greeter(Villager v, WalkTo w, long now) {
		var brain = v.getBrain();
		boolean alarmed = brain.isActive(dev.villageheart.worker.WorkerBrain.SHELTER) || brain.isActive(net.minecraft.world.entity.schedule.Activity.PANIC)
				|| brain.isActive(net.minecraft.world.entity.schedule.Activity.RAID) || brain.isActive(net.minecraft.world.entity.schedule.Activity.PRE_RAID)
				|| brain.isActive(net.minecraft.world.entity.schedule.Activity.HIDE);
		boolean onWalk = w != null && w.target != null && w.walkedAt >= now - 1;
		boolean stalled = w != null && (w.stalled || w.clock.sinceMoved(now) >= JAM_TICKS || w.givingWay(now));
		Long last = LAST_GREET.get(v);
		return new LivelyRules.Greeter(lively(v), dev.villageheart.worker.guard.Guards.isGuard(v), alarmed, onWalk,
				w != null && w.passing != Passing.Action.GO, w != null && w.mode == Mode.BACK, stalled, last == null ? Long.MIN_VALUE : last);
	}

	/**
	 * Starts a greeting with a hired walker passing within {@link Balance#GREET_RANGE}: once per encounter, with
	 * {@link Balance#GREET_CHANCE} (or a test's chance), both stop for {@link LivelyRules#greetTicks}, face each other and say something.
	 * True when it started one (this walker stands from this tick).
	 */
	private boolean maybeGreet(Villager v, long now) {
		if (now - encountersPrunedAt > 200 || now < encountersPrunedAt) {
			// forget old encounters, walks no longer ticked and greetings never ended (they would keep their villagers in these maps)
			encountersPrunedAt = now;
			ENCOUNTERS.prune(now);
			WALKERS.values().removeIf(w -> {
				boolean old = w.walkedAt < now - 200 || w.walkedAt > now;
				if (old) w.lookAt = null;
				return old;
			});
			GREETING.values().removeIf(g -> g.until() < now - 200 || g.until() > now + Math.max(Balance.GREET_TICKS_MAX, Balance.TALK_CHAT_MAX));
		}
		LivelyRules.Greeter me = greeter(v, this, now);
		if (!me.free(now)) return false;
		double range = Balance.GREET_RANGE;
		for (Map.Entry<Villager, WalkTo> e : WALKERS.entrySet()) {
			Villager o = e.getKey();
			WalkTo ow = e.getValue();
			if (o == v || !o.isAlive() || o.level() != v.level() || ow.walkedAt < now - 1 || GREETING.containsKey(o)) continue;
			double d = Math.sqrt(o.distanceToSqr(v));
			if (d > range || Math.abs(o.getY() - v.getY()) > 1.5) continue;
			if (!ENCOUNTERS.close(v.getId(), o.getId(), now)) continue; // the same encounter: rolled already
			if (!LivelyRules.mayGreet(me, greeter(o, ow, now), d, now)) continue;
			LivelyForTest tv = LIVELY_FOR_TEST.get(v), to = LIVELY_FOR_TEST.get(o);
			double chance = tv != null && to != null ? Math.min(tv.greet(), to.greet()) : tv != null ? tv.greet() : to != null ? to.greet()
					: greetChance(v, o); // #132: Chatty and Shy

			if (!LivelyRules.greets(v.getRandom().nextDouble(), chance)) continue;
			int ticks = LivelyRules.greetTicks(v.getRandom().nextDouble());
			// #162: with a player near enough to hear it the two may have a conversation, and stand until it is over
			int talk = dev.villageheart.talk.Talks.converse(v, o, now);
			long until = now + Math.max(ticks, talk);
			GREETING.put(v, new Greeting(o, until));
			GREETING.put(o, new Greeting(v, until));
			LAST_GREET.put(v, now);
			LAST_GREET.put(o, now);
			if (talk == 0) v.playAmbientSound();
			if (v.level().getServer() != null) {
				dev.villageheart.people.PeopleBook.event(v.level().getServer(), v.getUUID(), o.getUUID(), dev.villageheart.core.people.RelationEvent.GREETING);
			}
			return greet(v, now);
		}
		return false;
	}

	/**
	 * While a greeting lasts: stands, faces the other walker, and the stall, hop and jam clocks stand still. When it is over the route goes on
	 * from the cell nearest the walker. True while it lasts.
	 */
	private boolean greet(Villager v, long now) {
		Greeting g = GREETING.get(v);
		if (g == null) return false;
		PathNavigation nav = v.getNavigation();
		// a conversation (#162) lasts longer than a greeting: an alarm ends it for both at once
		boolean alarmed = dev.villageheart.talk.Talks.conversing(v) && (greeter(v, this, now).alarmed() || greeter(g.other(), null, now).alarmed());
		if (now >= g.until() || !g.other().isAlive() || g.other().level() != v.level() || alarmed) {
			GREETING.remove(v);
			if (alarmed) {
				GREETING.remove(g.other());
				dev.villageheart.talk.Talks.stopConversing(v);
			}
			if (!nav.isDone()) nav.stop();
			mine = null;
			nextPathAt = now;
			return false;
		}
		if (!nav.isDone()) {
			nav.stop();
			mine = null;
		}
		v.getLookControl().setLookAt(g.other());
		clock.restart(now);
		hopAt = now;
		jamAnchor = null;
		nextPathAt = now;
		return true;
	}

	private State walk(Villager v, long now) {
		if (target == null) return State.ARRIVED;
		// A walk that was not ticked for a while (the worker yielded to a deposit trip, or WORK was interrupted) must not count that
		// time as standing still or as walking: the clocks start again.
		if (lastTickAt != Long.MIN_VALUE && now - lastTickAt > 5) {
			long gap = now - lastTickAt;
			start += gap;
			clock.start(now);
			forgetJam();
			nextPathAt = now;
			hopAt = now;
		}
		lastTickAt = now;
		tickedAt = now;
		PathNavigation nav = v.getNavigation();
		double d = distance(v, target);
		if (mode != Mode.BACK) trail(v).record(v.getBlockX(), v.getBlockY(), v.getBlockZ());
		// While the worker stands at its spot (chopping a 40-log tree takes 1600 ticks) the give-up clocks must not run: they measure
		// the walk that comes after the worker was pushed away or came back from a trip, not the work done here.
		if (settled != null && v.position().distanceTo(settled) <= 1.5) {
			start = now;
			clock.restart(now);
			stalled = false;
			forgetJam();
			forgetRoute();
			lastPath = null;
			return State.ARRIVED;
		}
		settled = null;
		// A reach under one block means "stand in this cell". A chest or workstation pushes a 0.6-wide body off the
		// cell centre, so the distance stays above the reach even though the feet are already in the cell. One cell
		// short is a different block, and that still does not count.
		boolean inTargetCell = reach < 1.0 && v.blockPosition().equals(target);
		if (d <= reach || inTargetCell) { // never beyond: callers test "d <= reach" themselves before they work, a tolerance outside it left workers frozen
			start = now;
			clock.start(now);
			stalled = false;
			nav.stop();
			v.getBrain().eraseMemory(MemoryModuleType.PATH);
			// the route is walked: a walk that goes on later (pushed off the spot, or back from a deposit trip far away) plans again or
			// reuses the route from beside it, never the "last few blocks" to a target that is far off by then
			forgetJam();
			forgetRoute();
			lastPath = null; // and the jam rule never reads the cells ahead from the path that brought it here
			return State.ARRIVED;
		}
		// The walk owns the navigation (#60, #80): a path this walk did not start is stopped, and the walk plans its own at once. A walk
		// waited for such a path to end before it planned, and while it waited the walker went wherever that path led:
		// - a vanilla walk target left from before the walk (a stroll, the bell an unhired villager was heading for when its shelter began)
		//   has the core MoveToTargetSink walk there, for good when it is never reached (the bell block itself);
		// - Minecraft's navigation plans again to the last spot anything asked it the way to whenever a block near the walker changes (a
		//   door shuts), even after it was stopped, and vanilla's look for a free bed asks the way to beds far off;
		// - the same re-plan on a hop of this walk, with the villager's 16-block range, can lead away from the hop.
		v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		if (givingWay(now)) return giveWay(v, now);
		if (!nav.isDone() && nav.getPath() != mine) {
			nav.stop();
			mine = null;
			nextPathAt = now;
		}
		// greeting a passing walker (#94): standing, the clocks stand still
		if (greet(v, now)) return State.WALKING;
		if (clock.observe(v.getX(), v.getY(), v.getZ(), now)) stalled = false;
		if ((mode == Mode.ROUTE || mode == Mode.BACK) && now - Math.max(clock.movedAt(), hopAt) > Balance.WALK_STALL_TICKS / 2) {
			// the hop does not get on (a wall the map could not see): go round that stretch, or stop backing up
			hopFailed(v, now);
			return State.WALKING;
		}
		if (clock.stalled(now)) {
			reason = "no movement for " + clock.sinceMoved(now) + " ticks, " + Math.round(d * 10) / 10.0 + " blocks from " + target
					+ ", at " + v.blockPosition();
			if (WalkLogger.ON) WalkLogger.stall(log, now, v.blockPosition(), d);
			nav.stop();
			if (!keepTrying) {
				forgetJam();
				return State.UNREACHABLE;
			}
			stalled = true;
			clock.restart(now);
			nextPathAt = now;
			// start over: a fresh plan, and the trail may be walked back again
			forgetRoute();
			lastRoute = null;
			failsInRow = 0;
			backedUp = false;
			return State.WALKING;
		}
		// flat: a walker that hops at a step in front of a doorway (pushed back by the one beside it) moves a block up and down without
		// getting anywhere; counting the hop as a step reset the jam clock on every jump and the two stayed jammed for good
		if (jamAnchor == null || flat(v.position(), jamAnchor) >= 0.6) {
			jamAnchor = v.position();
			jamAt = now;
		} else if (now - jamAt >= JAM_TICKS) {
			// Stopped on the way (another villager, a golem or a trader in the doorway). One that just stands there is asked to step aside
			// (otherwise an idle villager outside a door makes a worker give up a tree in the open: backlog-2; #26). Of two walkers, the one
			// with the higher id steps back along its own path and waits, so the other one gets through; the one with the lower id just goes
			// on. Moving back counts as moving for the stall rule.
			Path cur = nav.getPath();
			// also once the navigation gave up next to a standing idler: then the last path planned here shows the way
			Path way = cur != null ? cur : lastPath;
			PathfinderMob idle = idleBlocker(v, way, cur != null);
			// asked before and not a block further on: ask again, but the hop clock runs (the walker goes round it, as for any blocked stretch)
			boolean again = idle != null && idle.getId() == askedId && askedFrom != null && idle.position().distanceTo(askedFrom) < 1.0;
			if (idle != null && stepAside(idle, v, way, now)) {
				jamAnchor = null;
				jamAt = now;
				if (!again) {
					askedId = idle.getId();
					askedFrom = idle.position();
					hopAt = now; // waiting for somebody to step aside is not a failed hop
				}
			} else if (nav.isDone()) {
				// nobody to ask and no live path: the jam clock keeps running, so the two-walker rule below acts as soon as a path is
				// planned again (as before backlog-2: two miners or lumberjacks at one spot must not lose up to a jam period per attempt)
			} else if (cur != null && cur.getNextNodeIndex() > 0 && jamNeighbour(v)) {
				jamAnchor = null;
				Vec3 back = yieldSpot(v, cur, walkingNeighbour(v));
				nav.moveTo(back.x, back.y, back.z, speed(v));
				mine = nav.getPath();
				giveWayTo = back;
				giveWayUntil = now + GIVE_WAY_MIN + v.getRandom().nextInt(GIVE_WAY_SPREAD);
				nextPathAt = giveWayUntil;
				hopAt = now;
			} else {
				jamAnchor = null;
				jamAt = now;
			}
		}
		if (mode == Mode.DIRECT && now >= directRecheckAt && v.level() instanceof ServerLevel level) {
			directRecheckAt = now + DIRECT_RECHECK_TICKS;
			if (WalkMaps.map(level).standCell(v.getBlockX(), v.getBlockY(), v.getBlockZ()) != WalkMap.NONE) {
				// back on the map: a route again, not Minecraft's walker for the rest of the walk
				if (WalkLogger.ON) WalkLogger.direct(log, now, v.blockPosition(), "back on the map: plan again");
				forgetRoute();
				nav.stop();
				mine = null;
				nextPathAt = now;
			}
		}
		// a hop ends a few blocks short of its point: the next one is planned at once, not after the repath timer
		if (advance(v, now) && !nav.isDone()) {
			nav.stop();
			mine = null;
		}
		// a walker coming the other way on the next cells: step aside, or wait before a narrow stretch (#79 phase 3)
		if (mode == Mode.ROUTE && route != null && v.level() instanceof ServerLevel level && pass(v, level, now)) return State.WALKING;
		// a hired walker passing close by: now and then both stop and greet (#94)
		if (mode != Mode.BACK && mode != Mode.NONE && maybeGreet(v, now)) return State.WALKING;
		if (nav.isDone() && now >= nextPathAt) {
			nextPathAt = now + REPATH_TICKS;
			boolean hired = routeAllForTest || dev.villageheart.worker.WorkerAttachments.isWorker(v) || dev.villageheart.worker.CleanOut.pending(v);
			// water is dear for a hired walk on every hop too, so it does not swim a short way to save a few blocks
			v.setPathfindingMalus(PathType.WATER, hired ? Balance.WORKER_WATER_MALUS : VANILLA_WATER_MALUS);
			if (mode == Mode.NONE && !choose(v, now, hired)) {
				// waiting for the map or for this tick's plan budget: that is not standing still
				nextPathAt = now + 1;
				clock.restart(now);
				return State.WALKING;
			}
			return walkHop(v, now, d);
		} else if (!nav.isDone() && nav.getPath() != null) {
			v.getBrain().setMemory(MemoryModuleType.PATH, nav.getPath());
		}
		return State.WALKING;
	}

	/**
	 * One tick of giving way in a jam: on to the spot it steps back to, then standing there. A path this walk did not start (Minecraft's
	 * navigation plans again when a block near the walker changes, such as the door) is dropped and the step back goes on; before, the walk
	 * planned its own way again at once and went straight back into the doorway (#154).
	 */
	private State giveWay(Villager v, long now) {
		PathNavigation nav = v.getNavigation();
		if (clock.observe(v.getX(), v.getY(), v.getZ(), now)) stalled = false;
		if (jamAnchor == null || flat(v.position(), jamAnchor) >= 0.6) {
			jamAnchor = v.position();
			jamAt = now;
		}
		if (!nav.isDone() && nav.getPath() != mine) {
			nav.stop();
			nav.moveTo(giveWayTo.x, giveWayTo.y, giveWayTo.z, speed(v));
			mine = nav.getPath();
		}
		if (!nav.isDone() && nav.getPath() != null) v.getBrain().setMemory(MemoryModuleType.PATH, nav.getPath());
		return State.WALKING;
	}

	/**
	 * Passing walkers that come the other way ({@link Passing}): publishes this walker's heading, then steps aside or waits when the rules say
	 * so. True while it does (the walk stands, or steps to its spot, this tick: the stall, hop and jam clocks do not run).
	 */
	private boolean pass(Villager v, ServerLevel level, long now) {
		double[] h = Passing.heading(route, Math.min(progress, route.size() - 1));
		if (h != null) HEADINGS.put(v, new Heading(now, h[0], h[1]));
		else HEADINGS.remove(v);
		if (h == null || now < passOffUntil) return endPass(v, now);
		List<Passing.Other> others = others(v, now);
		if (passing == Passing.Action.ASIDE) {
			Passing.Other o = null;
			for (Passing.Other x : others) if (x.id() == passOther) o = x;
			boolean timeUp = now - passSince > ASIDE_MAX_TICKS;
			if (o != null && !timeUp && !Passing.passed(v.getX(), v.getZ(), h[0], h[1], o)) return hold(v, now);
			if (timeUp) passOffUntil = now + 40;
			return endPass(v, now);
		}
		if (others.isEmpty()) return endPass(v, now);
		BlockedSpots blocked = WalkMaps.blocked(level);
		Passing.Decision d = Passing.decide(WalkMaps.map(level), route, progress, v.getId(), v.getX(), v.getY(), v.getZ(), others,
				c -> blocked.blockedCell(c, now));
		switch (d.action()) {
			case ASIDE -> {
				passing = Passing.Action.ASIDE;
				passOther = d.other();
				passSince = now;
				passSpot = d.spot();
				if (WalkLogger.ON) WalkLogger.pass(log, now, v.blockPosition(), "aside", d.other());
				return hold(v, now);
			}
			case WAIT -> {
				if (passing != Passing.Action.WAIT) {
					passing = Passing.Action.WAIT;
					passSince = now;
					if (WalkLogger.ON) WalkLogger.pass(log, now, v.blockPosition(), "wait", d.other());
				} else if (now - passSince > WAIT_MAX_TICKS) {
					passOffUntil = now + 100;
					return endPass(v, now);
				}
				passOther = d.other();
				passSpot = d.spot();
				return hold(v, now);
			}
			default -> {
				return endPass(v, now);
			}
		}
	}

	/** Stands at the pass spot (steps to it first), or where the walker is when there is none; the clocks stand still meanwhile. */
	private boolean hold(Villager v, long now) {
		PathNavigation nav = v.getNavigation();
		if (passSpot != WalkMap.NONE) {
			double x = Trail.unpackX(passSpot) + 0.5, y = Trail.unpackY(passSpot), z = Trail.unpackZ(passSpot) + 0.5;
			double dx = v.getX() - x, dz = v.getZ() - z;
			if (!nav.isDone()) nav.stop();
			mine = null;
			// the spot is the cell next to the way: steered straight to its centre (Minecraft's walker stops short of a path's end, in the way)
			if (dx * dx + dz * dz >= 0.1 * 0.1 || Math.abs(v.getY() - y) >= 1) v.getMoveControl().setWantedPosition(x, y, z, speed(v));
		} else if (!nav.isDone()) {
			nav.stop();
			mine = null;
		}
		clock.restart(now);
		hopAt = now;
		jamAnchor = null;
		nextPathAt = now;
		return true;
	}

	/** The pass is over (or there is none): the route goes on from the cell nearest the walker. Always false. */
	private boolean endPass(Villager v, long now) {
		if (passing == Passing.Action.GO) return false;
		passing = Passing.Action.GO;
		passOther = -1;
		passSpot = WalkMap.NONE;
		v.getNavigation().stop();
		mine = null;
		nextPathAt = now;
		return false;
	}

	/**
	 * The walkers on a route within {@link #PASS_FAR} of the walker (with their heading: a bridge's far end is that far), and the other
	 * villagers within {@link #PASS_AROUND} (they only take up room); none when no walker is near.
	 */
	private static List<Passing.Other> others(Villager v, long now) {
		List<Passing.Other> out = new java.util.ArrayList<>();
		java.util.Set<Villager> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (Map.Entry<Villager, Heading> e : HEADINGS.entrySet()) {
			Villager o = e.getKey();
			Heading hd = e.getValue();
			if (o == v || hd.t() < now - 1 || o.level() != v.level() || !o.isAlive()) continue;
			double dx = o.getX() - v.getX(), dz = o.getZ() - v.getZ();
			if (dx * dx + dz * dz > PASS_FAR * PASS_FAR) continue;
			out.add(new Passing.Other(o.getId(), o.getX(), o.getY(), o.getZ(), hd.hx(), hd.hz()));
			seen.add(o);
		}
		if (out.isEmpty()) return out;
		for (Villager o : v.level().getEntitiesOfClass(Villager.class, v.getBoundingBox().inflate(PASS_AROUND, 2, PASS_AROUND), x -> x != v && x.isAlive())) {
			if (!seen.contains(o)) out.add(new Passing.Other(o.getId(), o.getX(), o.getY(), o.getZ(), 0, 0));
		}
		return out;
	}

	/** ROUTE: past the next hop points (they may be skipped). BACK: the trail point reached. True when the walker moved on to a new hop. */
	private boolean advance(Villager v, long now) {
		if (mode == Mode.ROUTE && hops != null) {
			trackProgress(v);
			int reached = -1;
			for (int k = hopIdx; k < Math.min(hops.length, hopIdx + 3); k++) {
				RoutePlanner.Step s = route.get(hops[k]);
				// reached along the route only: never a hop point close by on the far side of a wall or a floor
				if (k == hops.length - 1 ? progress >= hops[k] - 1 && atEnd(v, s) : progress >= hops[k] - HOP_AHEAD) reached = k;
			}
			if (reached < 0) return false;
			hopIdx = reached + 1;
			hopAt = now;
			failsInRow = 0;
			backedUp = false;
			nextPathAt = now;
			return true;
		}
		if (mode == Mode.BACK) {
			Trail t = trail(v);
			int j = Math.min(backLeft, Math.min(Balance.WALK_HOP_BLOCKS, t.size() - 1));
			if (j <= 0) {
				forgetRoute();
				nextPathAt = now;
				return true;
			}
			long p = t.back(j);
			if (!near(v, Trail.unpackX(p), Trail.unpackY(p), Trail.unpackZ(p))) return false;
			t.dropNewest(j);
			backLeft -= j;
			hopAt = now;
			nextPathAt = now;
			if (backLeft <= 0) forgetRoute(); // on the map again: plan from here
			return true;
		}
		return false;
	}

	/**
	 * Decides how this walk goes ({@link Mode#NONE} to another mode). False while the walker has to wait (the map pieces of the walk are
	 * being built, or this tick's plans are used up).
	 */
	private boolean choose(Villager v, long now, boolean hired) {
		if (!hired || !(v.level() instanceof ServerLevel level)) {
			mode = Mode.DIRECT;
			if (WalkLogger.ON) WalkLogger.plan(log, now, "DIRECT", "-", 0, null, target, wide, "not hired");
			return true;
		}
		if (reuse(v, level, now)) return true;
		BlockPos at = v.blockPosition();
		if (RoutePlanner.tooFar(at.getX(), at.getZ(), target.getX(), target.getZ())) {
			// farther than any route is planned (a Storage of another village, a stale target): no map pieces are built for a box that
			// size; Minecraft's own walker heads that way
			mode = Mode.DIRECT;
			if (WalkLogger.ON) WalkLogger.plan(log, now, "DIRECT", "-", 0, null, target, wide, "too far to plan");
			return true;
		}
		long fdx = target.getX() - at.getX(), fdz = target.getZ() - at.getZ();
		long flat2 = fdx * fdx + fdz * fdz;
		// the map pieces of the box the route is searched in (the route may end up to WALK_END_RADIUS from the target)
		int r = Balance.WALK_END_RADIUS;
		int mx = RoutePlanner.margin((int) Math.abs(fdx) + 2 * r, wide) + r, mz = RoutePlanner.margin((int) Math.abs(fdz) + 2 * r, wide) + r;
		if (!WalkMaps.ensure(level, Math.min(at.getX(), target.getX()) - mx, Math.min(at.getZ(), target.getZ()) - mz,
				Math.max(at.getX(), target.getX()) + mx, Math.max(at.getZ(), target.getZ()) + mz)) {
			if (WalkLogger.ON) logWait(now, "map pieces");
			return false;
		}
		WalkMap map = WalkMaps.map(level);
		// both ends off the map and near each other (a miner deep in its tunnels): Minecraft's own walker
		if (map.standCell(at.getX(), at.getY(), at.getZ()) == WalkMap.NONE && map.standCell(target.getX(), target.getY(), target.getZ()) == WalkMap.NONE
				&& flat2 <= (long) (RANGE - 8) * (RANGE - 8)) {
			mode = Mode.DIRECT;
			if (WalkLogger.ON) WalkLogger.plan(log, now, "DIRECT", "-", 0, null, target, wide, "off the map");
			return true;
		}
		// a short walk (both ends within a hop) is a small search: it does not wait for the per-tick plan budget, which the long ones share
		boolean shortWalk = Math.max(Math.abs(fdx), Math.abs(fdz)) <= Balance.WALK_HOP_BLOCKS && Math.abs(target.getY() - at.getY()) <= 4;
		if (!shortWalk && !WalkMaps.takePlan(now)) {
			if (WalkLogger.ON) logWait(now, "plan budget");
			return false;
		}
		BlockedSpots blocked = WalkMaps.blocked(level);
		// a hired walk keeps to its own line across a road two or more wide, and has the villager's own small preference among roads of about the same length
		long seed = WalkCosts.seedOf(v.getUUID());
		WalkCosts costs = preferPath ? WalkCosts.hired().forWalker(seed) : WalkCosts.guard();
		RoutePlanner planner = RoutePlanner.shared();
		RoutePlanner.Plan plan = wide
				? planner.planWide(map, at.getX(), at.getY(), at.getZ(), target.getX(), target.getY(), target.getZ(), costs, c -> blocked.blockedCell(c, now))
				: planner.plan(map, at.getX(), at.getY(), at.getZ(), target.getX(), target.getY(), target.getZ(), costs, c -> blocked.blockedCell(c, now));
		String how = planner.lastExpanded() + " cells" + (planner.lastCapped() ? ", node limit" : "");
		if (!plan.found() && plan.status() == RoutePlanner.Status.NO_ROUTE && wide && blocked.size() > 0) {
			// the spots blocked by failed hops leave no way at all: plan once more without them, rather than leave the walk to
			// Minecraft's own walker (it walks to the nearest spot it can reach: under a floor, into the water)
			RoutePlanner.Plan free = planner.planWide(map, at.getX(), at.getY(), at.getZ(), target.getX(), target.getY(), target.getZ(), costs, c -> false);
			how += "; without the blocked spots " + planner.lastExpanded() + " cells" + (planner.lastCapped() ? ", node limit" : "");
			if (free.found()) plan = free;
		}
		if (!plan.found() && plan.status() == RoutePlanner.Status.NO_ROUTE && !wide) {
			// no way in the usual box round the two ends: the next plan searches the widest box (its map pieces are built first)
			if (WalkLogger.ON) WalkLogger.plan(log, now, "NONE", plan.status().name(), 0, null, target, false, "wide next; " + how);
			wide = true;
			return false;
		}
		if (plan.found() && !plan.surface() && !wide) {
			// the route swims or goes through a cave: there may be a dry way on the surface beyond the usual box, so the widest box first
			if (WalkLogger.ON) WalkLogger.plan(log, now, "NONE", "NO_DRY_WAY", 0, null, target, false, "wide next; " + how);
			wide = true;
			return false;
		}
		if (plan.found()) {
			RoutePlanner.Step first = plan.steps().get(0);
			String kind = !plan.surface() ? dev.villageheart.core.sim.WalkLog.ROUTE_WET
					: map.kind(first.x(), first.y(), first.z()) == dev.villageheart.core.walk.Ground.WATER ? dev.villageheart.core.sim.WalkLog.ROUTE_OUT
					: dev.villageheart.core.sim.WalkLog.ROUTE_DRY;
			if (WalkLogger.ON) {
				RoutePlanner.Step e = plan.steps().get(plan.steps().size() - 1);
				WalkLogger.plan(log, now, "ROUTE", plan.status().name(), plan.steps().size(), new BlockPos(e.x(), e.y(), e.z()), target, wide, "plan; " + how, kind);
			}
			lastRoute = plan.steps();
			lastRouteTarget = target;
			lastRoutePreferPath = preferPath;
			lastRouteSeed = seed;
			lastRouteAt = now;
			lastRouteKind = kind;
			route = plan.steps();
			hops = RoutePlanner.hopIndices(route.size(), Balance.WALK_HOP_BLOCKS);
			hopIdx = 0;
			progress = 0;
			straightTo = -1;
			hopAt = now;
			mode = Mode.ROUTE;
			return true;
		}
		// no route forward, or underground: back up along the trail to the last spot on the map, once; else Minecraft's own walker
		if (!backedUp && startBackUp(v, map, blocked, now)) {
			if (WalkLogger.ON) WalkLogger.plan(log, now, "BACK", plan.status().name(), 0, null, target, wide, "no route: back up; " + how);
			return true;
		}
		fallBack(v, now);
		if (WalkLogger.ON) WalkLogger.plan(log, now, "DIRECT", plan.status().name(), 0, null, target, wide, (backedUp ? "no route, backed up already" : "no route, no trail") + "; " + how);
		return true;
	}

	/**
	 * Walks the last route planned again when this walk goes to the same place with the same prices, it was planned less than
	 * {@link #REUSE_TICKS} ago, the villager's own map cell is on it or one move of the map from one of its cells (never a cell on the far
	 * side of a wall), and every cell from there on is still on the map and not blocked. True when it does.
	 */
	private boolean reuse(Villager v, ServerLevel level, long now) {
		// the route is this villager's own (its preference among roads): never one planned for another villager
		if (lastRoute == null || !target.equals(lastRouteTarget) || preferPath != lastRoutePreferPath || lastRouteSeed != WalkCosts.seedOf(v.getUUID())
				|| now - lastRouteAt > REUSE_TICKS) return false;
		WalkMap map = WalkMaps.map(level);
		BlockPos at = v.blockPosition();
		long here = map.standCell(at.getX(), at.getY(), at.getZ());
		if (here == WalkMap.NONE) return false;
		java.util.Set<Long> near = new java.util.HashSet<>();
		near.add(here);
		map.moves(Trail.unpackX(here), Trail.unpackY(here), Trail.unpackZ(here), near::add);
		int best = -1;
		for (int i = lastRoute.size() - 1; i >= 0 && best < 0; i--) {
			RoutePlanner.Step s = lastRoute.get(i);
			if (near.contains(WalkMap.cell(s.x(), s.y(), s.z()))) best = i;
		}
		if (best < 0) return false;
		BlockedSpots blocked = WalkMaps.blocked(level);
		for (int i = best; i < lastRoute.size(); i++) {
			RoutePlanner.Step s = lastRoute.get(i);
			if (!map.isCell(s.x(), s.y(), s.z()) || blocked.blockedCell(WalkMap.cell(s.x(), s.y(), s.z()), now)) {
				lastRoute = null;
				return false;
			}
		}
		route = new java.util.ArrayList<>(lastRoute.subList(best, lastRoute.size()));
		hops = RoutePlanner.hopIndices(route.size(), Balance.WALK_HOP_BLOCKS);
		hopIdx = 0;
		progress = 0;
		straightTo = -1;
		hopAt = now;
		mode = Mode.ROUTE;
		if (WalkLogger.ON) {
			RoutePlanner.Step e = route.get(route.size() - 1);
			WalkLogger.plan(log, now, "ROUTE", "REUSED", route.size(), new BlockPos(e.x(), e.y(), e.z()), target, wide, "reused", lastRouteKind);
		}
		return true;
	}

	/** The walk log: the first tick a walk waits for map pieces or the plan budget, and for which (once per walk and reason). */
	private String waitLogged = "";

	private void logWait(long now, String why) {
		if (waitLogged.contains(why)) return;
		waitLogged += why;
		WalkLogger.plan(log, now, "NONE", "WAIT", 0, null, target, wide, "waits for the " + why);
	}

	/** A walk left to Minecraft's walker from off the map plans again this often, once the walker stands on the map. */
	private static final int DIRECT_RECHECK_TICKS = 40;
	/** When a walk left to Minecraft's walker from off the map next looks whether the walker is back on it; never when it was on it. */
	private long directRecheckAt = Long.MAX_VALUE;

	/**
	 * Leaves the walk to Minecraft's own walker. When the walker is off the map (up on leaves, in a hole), the walk plans again as soon as
	 * it stands on the map: Minecraft's walker alone heads straight for the target, into a lake or under a floor, for the rest of the walk.
	 */
	private void fallBack(Villager v, long now) {
		mode = Mode.DIRECT;
		boolean off = v.level() instanceof ServerLevel level
				&& WalkMaps.map(level).standCell(v.getBlockX(), v.getBlockY(), v.getBlockZ()) == WalkMap.NONE;
		directRecheckAt = off ? now + DIRECT_RECHECK_TICKS : Long.MAX_VALUE;
	}

	private boolean startBackUp(Villager v, WalkMap map, BlockedSpots blocked, long now) {
		Trail t = trail(v);
		if (t.size() < 2) return false;
		int found = t.size() - 1; // no spot on the map in the trail: back up as far as it goes
		for (int i = 1; i < t.size(); i++) {
			long p = t.back(i);
			int x = Trail.unpackX(p), y = Trail.unpackY(p), z = Trail.unpackZ(p);
			long cell = map.standCell(x, y, z);
			if (cell != WalkMap.NONE && !blocked.blockedCell(cell, now)) {
				found = i;
				break;
			}
		}
		backLeft = found;
		backedUp = true;
		hopAt = now;
		mode = Mode.BACK;
		if (WalkLogger.ON) WalkLogger.backUp(log, now, v.blockPosition(), found);
		return true;
	}

	/** A hop that cannot be walked: the stretch of route it covers is gone round for a while and the route planned again. */
	private void hopFailed(Villager v, long now) {
		v.getNavigation().stop();
		mine = null;
		nextPathAt = now;
		hopAt = now;
		if (mode == Mode.BACK) {
			fallBack(v, now); // the way back is shut too: Minecraft's own walker, and the stall rule decides
			if (WalkLogger.ON) WalkLogger.direct(log, now, v.blockPosition(), "back-up shut");
			return;
		}
		List<int[]> logged = WalkLogger.ON ? new java.util.ArrayList<>() : null;
		if (mode == Mode.ROUTE && route != null && hops != null && v.level() instanceof ServerLevel level) {
			int to = hopIdx < hops.length ? hops[hopIdx] : route.size() - 1;
			BlockedSpots blocked = WalkMaps.blocked(level);
			BlockPos at = v.blockPosition();
			// the stretch ahead of the walker: from the route column just past the one it is nearest (what stops it may be right in front
			// of it, on the last hop point: a door the map reads as open)
			for (int i = Math.min(nearestRouteIndex(v, to) + 1, to); i <= to; i++) {
				RoutePlanner.Step s = route.get(i);
				if (s.x() == at.getX() && s.z() == at.getZ() && Math.abs(s.y() - at.getY()) <= 1) continue; // never the spot it stands on
				blocked.block(s.x(), s.y(), s.z(), now, Balance.WALK_BLOCKED_TICKS);
				if (logged != null) logged.add(new int[] {s.x(), s.z()});
			}
		}
		failsInRow++;
		lastRoute = null; // it did not get on: never walked again
		if (WalkLogger.ON) WalkLogger.hopFailed(log, now, v.blockPosition(), logged, failsInRow);
		route = null;
		hops = null;
		hopIdx = 0;
		mode = Mode.NONE;
		if (failsInRow >= Balance.WALK_REPLANS) {
			// planning round it keeps failing: back up along the trail once, else Minecraft's own walker
			failsInRow = 0;
			if (!backedUp && v.level() instanceof ServerLevel level) {
				if (startBackUp(v, WalkMaps.map(level), WalkMaps.blocked(level), now)) return;
			}
			fallBack(v, now);
			if (WalkLogger.ON) WalkLogger.direct(log, now, v.blockPosition(), Balance.WALK_REPLANS + " failed hops in a row");
		}
	}

	/** Plans and starts the path of the current hop (or of the walk itself in DIRECT mode). */
	private State walkHop(Villager v, long now, double d) {
		PathNavigation nav = v.getNavigation();
		// A reach under one block means the villager has to stand in the target cell (beside a workstation or a chest).
		// Accuracy 1 ends the path a block early, and the walk then never arrives.
		int accuracy = reach < 1.0 ? 0 : 1;
		BlockPos goal;
		boolean last = true;
		if (mode == Mode.ROUTE && hops != null && hopIdx < hops.length) {
			RoutePlanner.Step s = route.get(hops[hopIdx]);
			goal = new BlockPos(s.x(), s.y(), s.z());
			accuracy = 2;
			last = false;
		} else if (mode == Mode.BACK) {
			Trail t = trail(v);
			int j = Math.min(backLeft, Math.min(Balance.WALK_HOP_BLOCKS, t.size() - 1));
			if (j <= 0) {
				forgetRoute();
				return State.WALKING;
			}
			long p = t.back(j);
			goal = new BlockPos(Trail.unpackX(p), Trail.unpackY(p), Trail.unpackZ(p));
			accuracy = 1;
			last = false;
		} else if (mode == Mode.ROUTE) {
			goal = target; // the route is walked: the last few blocks to the target itself
		} else {
			goal = waypoint(v, target);
		}
		Path path;
		if (mode == Mode.ROUTE && !last) {
			// the hop is the route's own cells: Minecraft's walker only moves from one to the next (and climbs, and opens the doors)
			path = routePath(v);
			if (path == null) {
				// pushed off the route: plan again from where the walker stands
				if (WalkLogger.ON) WalkLogger.plan(log, now, "NONE", "-", 0, null, target, wide, "off the route");
				forgetRoute();
				nextPathAt = now;
				return State.WALKING;
			}
		} else {
			nav.setMaxVisitedNodesMultiplier(NODES);
			path = nav.createPath(goal, accuracy, RANGE);
			nav.setMaxVisitedNodesMultiplier(1.0F);
			if (!last && (path == null || !path.canReach())) {
				hopFailed(v, now);
				return State.WALKING;
			}
		}
		if (last && path != null && !path.canReach() && path.getNodeCount() <= 1 && d <= closest) {
			nav.stop();
			v.getBrain().eraseMemory(MemoryModuleType.PATH);
			settled = v.position();
			return State.ARRIVED;
		}
		boolean moving = path != null && nav.moveTo(path, speed(v));
		if (moving) {
			v.getBrain().setMemory(MemoryModuleType.PATH, path);
			mine = nav.getPath();
			lastPath = mine;
		}
		return State.WALKING;
	}

	/**
	 * The current hop as a path along the route's own cells: from the route cell nearest the walker (from the last hop point on) to the hop
	 * point. Null when the walker is not beside the route (it was pushed off it).
	 */
	private Path routePath(Villager v) {
		int to = hops[hopIdx];
		int first = nearestRouteIndex(v, to);
		RoutePlanner.Step near = route.get(first);
		double dx = v.getX() - (near.x() + 0.5), dz = v.getZ() - (near.z() + 0.5), dy = v.getY() - near.y();
		if (dx * dx + dz * dz + dy * dy > ROUTE_BESIDE * ROUTE_BESIDE) return null;
		List<net.minecraft.world.level.pathfinder.Node> nodes = new java.util.ArrayList<>(to - first + 2);
		WalkMap map = v.level() instanceof ServerLevel level ? WalkMaps.map(level) : null;
		// a hop over open, level ground: walked straight at its last cell, as Minecraft's walker did (the line itself is checked on the
		// map, so nothing is cut and a road is never left), not zigzagging cell by cell, diagonal steps first, then straight ones
		straightTo = -1;
		if (map != null && to - first <= SHORT_STRAIGHT && straightAndLevel(map, first, to)) {
			straightTo = to;
			first = to;
		}
		// A route walked again starts at the cell ahead of the walker, which can be the door it stands in front of. A path that begins there has
		// not started for Minecraft, which then does not open the door, and the jam rule skips it too: the walker's own cell goes first, as
		// one already passed (#154).
		RoutePlanner.Step ahead = route.get(first);
		boolean started = straightTo < 0 && (v.getBlockX() != ahead.x() || v.getBlockZ() != ahead.z());
		if (started) {
			BlockPos own = BlockPos.containing(v.getX(), v.getY() + 0.5, v.getZ()); // on a chest or a slab: the cell above, as below
			net.minecraft.world.level.pathfinder.Node n = new net.minecraft.world.level.pathfinder.Node(own.getX(), own.getY(), own.getZ());
			n.type = PathType.WALKABLE;
			nodes.add(n);
		}
		for (int i = first; i <= to; i++) {
			RoutePlanner.Step s = route.get(i);
			// A cell whose floor is inside its own block (a chest, a slab, a carpet) gets its node one block up: Minecraft's walker aims at
			// the top of the block under a node, so the node in the cell itself aims at the block below and never jumps up onto a chest.
			int ny = map != null && map.floor(s.x(), s.y(), s.z()) > 0 ? s.y() + 1 : s.y();
			net.minecraft.world.level.pathfinder.Node n = new net.minecraft.world.level.pathfinder.Node(s.x(), ny, s.z());
			n.type = PathType.WALKABLE;
			nodes.add(n);
		}
		RoutePlanner.Step end = route.get(to);
		Path path = new Path(nodes, new BlockPos(end.x(), end.y(), end.z()), true);
		if (started) path.setNextNodeIndex(1);
		return path;
	}

	/** At most this many route cells ahead are walked straight at the last one when the line is level, open ground ({@link #straightAndLevel}). */
	private static final int SHORT_STRAIGHT = Balance.WALK_HOP_BLOCKS;

	/**
	 * True when a walk straight from route cell {@code first} to route cell {@code to} stays on open, level ground of the route's own
	 * kind: every column the villager's body (0.6 wide) passes over on the line is a cell at the same height with its floor at the top of
	 * the block below, and road where the route's cells are all road (so a straight line never leaves a road for the grass beside it),
	 * else road or ground (never a door, gate, ladder, water or cave).
	 */
	private boolean straightAndLevel(WalkMap map, int first, int to) {
		RoutePlanner.Step a = route.get(first), b = route.get(to);
		if (a.y() != b.y()) return false;
		boolean allRoad = true;
		for (int i = first; i <= to; i++) {
			RoutePlanner.Step s = route.get(i);
			if (s.y() != a.y()) return false;
			allRoad &= map.kind(s.x(), s.y(), s.z()) == dev.villageheart.core.walk.Ground.ROAD;
		}
		double ax = a.x() + 0.5, az = a.z() + 0.5, bx = b.x() + 0.5, bz = b.z() + 0.5;
		int n = (int) Math.ceil(Math.hypot(bx - ax, bz - az) / 0.25);
		for (int i = 0; i <= n; i++) {
			double t = n == 0 ? 0 : i / (double) n;
			double x = ax + (bx - ax) * t, z = az + (bz - az) * t;
			for (double ox : new double[] {-0.3, 0.3}) for (double oz : new double[] {-0.3, 0.3}) {
				int cx = (int) Math.floor(x + ox), cz = (int) Math.floor(z + oz);
				if (!map.isCell(cx, a.y(), cz) || map.floor(cx, a.y(), cz) != 0) return false;
				dev.villageheart.core.walk.Ground g = map.kind(cx, a.y(), cz);
				if (g != dev.villageheart.core.walk.Ground.ROAD && (allRoad || g != dev.villageheart.core.walk.Ground.GROUND)) return false;
			}
		}
		return true;
	}

	/**
	 * The index of the route cell nearest the walker, at most {@code to}, looked for only around the walker's {@link #progress} along the
	 * route (from {@link #PROGRESS_AHEAD} cells before it to as many after), never a later stretch on the far side of a wall.
	 */
	private int nearestRouteIndex(Villager v, int to) {
		int from = Math.max(0, Math.min(to, progress) - PROGRESS_AHEAD);
		int end = Math.min(to, progress + PROGRESS_AHEAD);
		int bestI = from;
		double best = Double.MAX_VALUE;
		for (int i = from; i <= end; i++) {
			RoutePlanner.Step s = route.get(i);
			double dx = v.getX() - (s.x() + 0.5), dz = v.getZ() - (s.z() + 0.5), dy = v.getY() - s.y();
			double d = dx * dx + dz * dz + dy * dy;
			if (d < best) {
				best = d;
				bestI = i;
			}
		}
		return bestI;
	}

	/** Near a hop point: within {@link #HOP_REACH} across and at its level (not on the deck above it, nor under it). */
	private static boolean near(Villager v, int x, int y, int z) {
		double dx = v.getX() - (x + 0.5), dz = v.getZ() - (z + 0.5);
		return dx * dx + dz * dz <= HOP_REACH * HOP_REACH && Math.abs(v.getY() - y) <= 1.5;
	}

	/** At the route's last cell: Minecraft's walker does the rest only from there (never from under a deck or a floor). */
	private static boolean atEnd(Villager v, RoutePlanner.Step s) {
		double dx = v.getX() - (s.x() + 0.5), dz = v.getZ() - (s.z() + 0.5);
		return dx * dx + dz * dz <= 1.5 * 1.5 && Math.abs(v.getY() - s.y()) <= 1.0;
	}

	private static BlockPos waypoint(Villager v, BlockPos target) {
		double dx = target.getX() + 0.5 - v.getX();
		double dy = target.getY() - v.getY();
		double dz = target.getZ() + 0.5 - v.getZ();
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist <= RANGE - 2) return target;
		double f = (RANGE - 8) / dist;
		return BlockPos.containing(v.getX() + dx * f, v.getY() + dy * f, v.getZ() + dz * f);
	}
}
