package dev.villageheart.worker.guard;

import dev.villageheart.core.Balance;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.guard.GuardShift;
import dev.villageheart.core.guard.GearItem;
import dev.villageheart.core.guard.GearPlanner;
import dev.villageheart.core.guard.GuardPlanner;
import dev.villageheart.core.guard.PatrolRoute;
import net.minecraft.world.item.ItemStack;
import dev.villageheart.core.worker.WeatherShelter;
import dev.villageheart.core.worker.WorkGate;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.WorkXp;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.core.room.Pos;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageTicker;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The per-tick work of the two guard behaviours (M18 3.2 #3). The behaviour classes stay thin, as M9's do; the state that must survive a
 * behaviour restart lives here, per guard, not in the behaviour. Server thread only.
 */
public final class GuardRuntime {
	/** What the guard does now on duty (for tests and the Villagers tab). */
	public enum Mode { PATROL, FIGHT, EQUIP, SPAR, FOOD }

	/** One guard's runtime state. */
	static final class State {
		final WalkTo walk = new WalkTo();
		final PatrolRoute route = new PatrolRoute();
		BlockPos point;
		long dwellUntil;
		Mode mode = Mode.PATROL;
		int arrivals;
		BlockPos lastArrival;
		long nextGearCheck;
		java.util.ArrayDeque<GuardGear.Candidate> trip;
		boolean returning;
		/** #52: the role the gear was last planned for; a change plans again at once. */
		dev.villageheart.core.guard.GuardRole plannedRole;
		/** #113: set by {@link GuardSystem} every 20 ticks: the guard walks to Storage for its ration. */
		boolean wantsFood;
		BlockPos foodChest;
		final dev.villageheart.core.job.WorkClock clock = new dev.villageheart.core.job.WorkClock(Balance.SPAR_TICKS_PER_XP);
	}

	private static final Map<UUID, State> STATES = new HashMap<>();

	private GuardRuntime() {}

	static State state(Villager g) { return STATES.computeIfAbsent(g.getUUID(), k -> new State()); }

	public static void resetForTests() { STATES.clear(); }

	/** Test hook: pretend this guard already has runtime state from a previous server. */
	public static void rememberForTests(UUID id) { STATES.computeIfAbsent(id, k -> new State()); }

	public static int heldForTests() { return STATES.size(); }

	/** #113: the guard system's verdict: this guard should walk to a Storage chest for food now. */
	static void setWantsFood(Villager g, boolean wants) {
		if (wants) state(g).wantsFood = true;
		else {
			State s = STATES.get(g.getUUID());
			if (s != null) s.wantsFood = false;
		}
	}

	public static boolean wantsFood(Villager g) {
		State s = STATES.get(g.getUUID());
		return s != null && s.wantsFood;
	}

	public static Mode modeOf(UUID guard) {
		State s = STATES.get(guard);
		return s == null ? Mode.PATROL : s.mode;
	}

	/** How many patrol points this guard has reached (and dwelt at) so far. */
	public static int arrivals(UUID guard) {
		State s = STATES.get(guard);
		return s == null ? 0 : s.arrivals;
	}

	public static Optional<BlockPos> lastArrival(UUID guard) {
		State s = STATES.get(guard);
		return s == null ? Optional.empty() : Optional.ofNullable(s.lastArrival);
	}

	public static Optional<BlockPos> patrolTarget(UUID guard) {
		State s = STATES.get(guard);
		return s == null ? Optional.empty() : Optional.ofNullable(s.point);
	}

	/** True while the guard is dwelling at a patrol point it has reached. */
	public static boolean isDwelling(UUID guard, long now) {
		State s = STATES.get(guard);
		return s != null && s.dwellUntil != 0 && now < s.dwellUntil;
	}

	public static boolean isUnreachable(UUID guard, BlockPos point, long now) {
		State s = STATES.get(guard);
		return s != null && s.route.skipped(new Pos(point.getX(), point.getY(), point.getZ()), now);
	}

	static void tickDuty(ServerLevel level, Villager guard, long now) {
		try (var t = VillageTicker.section()) {
			if (now % 100 == guard.getId() % 100) WorkStats.add("guard", "duty_samples", 1);
			State s = state(guard);
			if (GuardCombat.engaged(guard)) {
				s.mode = Mode.FIGHT;
				return; // the combat behaviour in CORE owns the navigation
			}
			if (foodStep(level, guard, s, now)) return;
			var role = Guards.isArcher(guard) ? dev.villageheart.core.guard.GuardRole.BOW : dev.villageheart.core.guard.GuardRole.SWORD;
			if (role != s.plannedRole) {
				s.plannedRole = role;
				s.nextGearCheck = 0; // #52: a new role plans its weapon at once (a bow for an archer)
			}
			if (s.trip == null && now >= s.nextGearCheck) {
				s.nextGearCheck = now + Balance.GEAR_RECHECK_TICKS;
				s.trip = planTrip(level, guard);
			}
			var duty = GuardPlanner.duty(new GuardPlanner.DutyFacts(false, s.trip != null, true));
			if (duty == GuardPlanner.DutyMode.EQUIP) {
				s.mode = Mode.EQUIP;
				if (!equipStep(level, guard, s, now)) endTrip(level, guard, s);
				return;
			}
			s.mode = Mode.PATROL;
			patrol(level, guard, s, now);
		}
	}

	static void stopDuty(ServerLevel level, Villager guard) {
		State s = STATES.get(guard.getUUID());
		if (s == null) return;
		s.walk.release(guard);
		s.foodChest = null;
		endTrip(level, guard, s);
		s.nextGearCheck = 0; // entering duty again: look at the gear at once
	}

	static void tickOff(ServerLevel level, Villager guard, long now) {
		try (var t = VillageTicker.section()) {
			State s = state(guard);
			WorkerData data = guard.getAttached(WorkerAttachments.WORKER);
			if (data == null) return;
			if (Workers.shouldWander(level, guard)) {
				if (s.walk.active()) s.walk.release(guard); // once: a later stop would cancel the stroll every tick
				return;
			}
			if (foodStep(level, guard, s, now)) return;
			Optional<BlockPos> yard = trainingYard(level, data);
			boolean canWork = WorkGate.mayWork(data.needs());
			// a trainee keeps its starting sword and trains; nothing makes it hand gear in (M18 r3)
			boolean trainee = GuardAttachments.get(guard).training(level.getDayTime());
			var off = GuardPlanner.off(new GuardPlanner.OffFacts(false, !trainee && GuardGear.wearsAnything(guard), yard.isPresent(), canWork));
			if (off == GuardPlanner.OffMode.RETURN_GEAR) returnGear(level, guard, s, now);
			else if (WeatherShelter.guardWaits(dev.villageheart.worker.WorkWeather.precipitating(level, guard), false, false)) waitAtWorkplace(level, guard, s, data, now);
			else if (off == GuardPlanner.OffMode.SPAR) spar(level, guard, s, data, yard.get(), now);
			else {
				s.mode = Mode.PATROL;
				s.walk.release(guard);
			}
		}
	}

	/** Off duty in the rain: stand at the Barracks workstation instead of sparring. Gear is handed in first. */
	private static void waitAtWorkplace(ServerLevel level, Villager guard, State s, WorkerData data, long now) {
		s.mode = Mode.PATROL;
		var block = data.jobBlock();
		if (!block.dimension().equals(level.dimension().identifier().toString())) {
			s.walk.release(guard);
			return;
		}
		BlockPos at = new BlockPos(block.x(), block.y(), block.z());
		if (!s.walk.active() || !s.walk.target().equals(at)) s.walk.begin(at, 1.5, 2.0, now);
		if (s.walk.tick(guard, now) == WalkTo.State.UNREACHABLE) s.walk.release(guard);
	}

	/** The valid Training Yard linked to the guard's Barracks (its marker), if any. */
	static Optional<BlockPos> trainingYard(ServerLevel level, WorkerData data) {
		for (var b : dev.villageheart.building.Buildings.valid(level.getServer(), dev.villageheart.core.building.BuildingType.TRAINING_YARD)) {
			if (b.link() == null) continue;
			var l = data.building();
			if (b.link().getX() == l.x() && b.link().getY() == l.y() && b.link().getZ() == l.z()) return Optional.of(b.marker());
		}
		return Optional.empty();
	}

	/** Sparring at the yard: the work clock at the guard's pace, one SPAR unit (1 XP) per SPAR_TICKS_PER_XP ticks; no damage to anything. */
	private static void spar(ServerLevel level, Villager guard, State s, WorkerData data, BlockPos yard, long now) {
		s.mode = Mode.SPAR;
		if (!s.walk.active() || !s.walk.target().equals(yard)) s.walk.begin(yard, 3.5, 6.0, now);
		WalkTo.State st = s.walk.tick(guard, now);
		if (st == WalkTo.State.WALKING) return;
		if (st == WalkTo.State.UNREACHABLE) {
			s.walk.release(guard);
			return;
		}
		int units = s.clock.tick(data.needs().speed());
		if (now % 20 == 0) {
			guard.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
			guard.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.LOOK_TARGET, new net.minecraft.world.entity.ai.behavior.BlockPosTracker(yard));
		}
		if (units > 0) {
			WorkXp.award(guard, dev.villageheart.core.job.WorkUnit.SPAR, units);
			WorkStats.add("guard", "spar_xp", units);
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, guard.getX(), guard.getY(0.7), guard.getZ(), 4, 0.3, 0.3, 0.3, 0.1);
		}
	}

	// ---- gear -------------------------------------------------------------------------------------

	/** Lists the upgrades this guard should fetch (Barracks chest first, then the stockpile) and promises them; null when there are none. */
	private static java.util.ArrayDeque<GuardGear.Candidate> planTrip(ServerLevel level, Villager guard) {
		List<GuardGear.Candidate> cands = GuardGear.available(level, guard);
		if (cands.isEmpty()) return null;
		List<GearItem> items = new ArrayList<>();
		for (var c : cands) items.add(c.item());
		var plan = GearPlanner.plan(GuardGear.worn(guard), items);
		if (plan.isEmpty()) return null;
		var trip = new java.util.ArrayDeque<GuardGear.Candidate>();
		var reservations = dev.villageheart.stock.Stockpiles.reservations(level.getServer());
		for (int pass = 0; pass < 2; pass++) {
			for (GearItem it : plan) {
				var c = cands.get(it.order());
				if ((c.key() == null) != (pass == 0)) continue;
				trip.add(c);
				if (c.key() != null) reservations.set(guard.getUUID(), c.key(), 1);
				else GuardGear.CLAIMS.put(c.chest().asLong() + "#" + c.chestSlot(), guard.getUUID());
			}
		}
		return trip;
	}

	private static void endTrip(ServerLevel level, Villager guard, State s) {
		s.trip = null;
		dev.villageheart.stock.Stockpiles.reservations(level.getServer()).release(guard.getUUID());
		GuardGear.CLAIMS.values().removeIf(guard.getUUID()::equals);
		s.walk.release(guard);
	}

	/** One tick of the equip trip; false when the trip is over. */
	private static boolean equipStep(ServerLevel level, Villager guard, State s, long now) {
		GuardGear.Candidate c = s.trip.peek();
		if (c == null) return false;
		BlockPos goal;
		if (c.key() == null) {
			GearItem there = GuardGear.read(c.container().getItem(c.chestSlot()), GearItem.Source.BARRACKS, 0, Guards.isArcher(guard));
			if (there == null || !there.id().equals(c.item().id())) {
				s.trip.poll();
				return !s.trip.isEmpty();
			}
			goal = c.chest();
		} else {
			var anchor = dev.villageheart.stock.Stockpiles.nearestHolding(level, guard.blockPosition(), c.key(), guard.getUUID());
			if (anchor.isEmpty()) {
				s.trip.poll();
				return !s.trip.isEmpty();
			}
			goal = anchor.get();
		}
		if (!s.walk.active() || !s.walk.target().equals(goal)) s.walk.begin(goal, 2.5, 4.0, now);
		WalkTo.State st = s.walk.tick(guard, now);
		if (st == WalkTo.State.UNREACHABLE) return false; // skipped until the next recheck
		if (st != WalkTo.State.ARRIVED) return true;
		ItemStack got;
		if (c.key() == null) {
			got = c.container().getItem(c.chestSlot()).copy();
			c.container().setItem(c.chestSlot(), ItemStack.EMPTY);
			c.container().setChanged();
		} else {
			got = dev.villageheart.stock.Stockpiles.withdrawAt(level, goal, c.key(), 1, guard.getUUID());
		}
		s.walk.release(guard);
		s.trip.poll();
		if (!got.isEmpty()) {
			ItemStack old = GuardGear.equip(guard, GuardGear.slotOf(c.item().slot()), got);
			if (!old.isEmpty()) GuardGear.handIn(level, guard, old);
			WorkStats.add("guard", "gear_equipped", 1);
		}
		return !s.trip.isEmpty();
	}

	/** Off shift: walk to the Barracks chest and hand in every worn piece. */
	private static void returnGear(ServerLevel level, Villager guard, State s, long now) {
		var chests = GuardGear.chests(level.getServer(), guard);
		if (!chests.isEmpty()) {
			BlockPos goal = chests.get(0).pos();
			if (!s.walk.active() || !s.walk.target().equals(goal)) s.walk.begin(goal, 2.5, 4.0, now);
			WalkTo.State st = s.walk.tick(guard, now);
			if (st == WalkTo.State.WALKING) return;
		}
		s.walk.release(guard);
		GuardGear.returnAll(level, guard);
	}

	static void stopOff(ServerLevel level, Villager guard) {
		State s = STATES.get(guard.getUUID());
		if (s == null) return;
		s.walk.release(guard);
		s.foodChest = null;
	}

	// ---- ration (#113) ---------------------------------------------------------------------------

	/**
	 * The walk to Storage for food: to the nearest Storage chest with cooked food, then the ration is topped up from that chest. True while the
	 * trip owns the guard this tick. The guard system decides when it is wanted (and calls it off: the alarm, a hostile on duty).
	 */
	private static boolean foodStep(ServerLevel level, Villager guard, State s, long now) {
		if (!s.wantsFood) {
			if (s.foodChest != null) {
				s.foodChest = null;
				s.walk.release(guard);
			}
			return false;
		}
		if (s.foodChest == null) {
			s.foodChest = dev.villageheart.stock.Stockpiles.nearestContainerHolding(level, guard.blockPosition(), GuardRations::cookedFood, guard.getUUID()).orElse(null);
			if (s.foodChest == null) {
				GuardRations.missed(guard, now);
				s.wantsFood = false;
				return false;
			}
		}
		s.mode = Mode.FOOD;
		if (!s.walk.active() || !s.walk.target().equals(s.foodChest)) s.walk.begin(s.foodChest, 2.5, 4.0, now).purpose("guard ration");
		WalkTo.State st = s.walk.tick(guard, now);
		if (st == WalkTo.State.WALKING) return true;
		BlockPos chest = s.foodChest;
		s.foodChest = null;
		s.walk.release(guard);
		s.wantsFood = false; // the guard system looks again within 20 ticks
		if (st == WalkTo.State.UNREACHABLE) {
			GuardRations.missed(guard, now);
			return false;
		}
		GuardRations.refillAt(level, guard, chest);
		return true;
	}

	// ---- patrol ----------------------------------------------------------------------------------

	private static Pos pos(BlockPos p) { return new Pos(p.getX(), p.getY(), p.getZ()); }

	private static void patrol(ServerLevel level, Villager guard, State s, long now) {
		// #52: an archer mans the Watchtowers and lamp posts first (and shoots from there, alarm or not); with none it patrols with the guards
		List<BlockPos> defences = Guards.isArcher(guard) ? PatrolPoints.defences(level.getServer()) : List.of();
		boolean manning = !defences.isEmpty();
		// the alarm: gather at the trouble together instead of patrolling the rounds
		var alarm = GuardAlarm.spot(level);
		if (!manning && alarm.isPresent() && guard.blockPosition().distSqr(alarm.get()) > 36) {
			if (!s.walk.active() || s.walk.target().distSqr(alarm.get()) > 16) s.walk.begin(alarm.get(), 4.0, 8.0, now).fastest().purpose("guard alarm");
			s.walk.tick(guard, now);
			s.point = null;
			return;
		}
		List<BlockPos> points = manning ? defences : PatrolPoints.of(level.getServer());
		if (points.isEmpty()) return;
		List<Pos> route = new ArrayList<>();
		for (BlockPos p : points) route.add(pos(p));
		if (s.point == null || !points.contains(s.point)) {
			s.walk.release(guard);
			s.point = points.get(manning ? 0 : startIndex(level, guard, points.size()));
			s.dwellUntil = 0;
		}
		if (s.dwellUntil != 0) {
			if (now < s.dwellUntil) return; // looking around
			Pos next = s.route.next(route, pos(s.point), now);
			s.point = points.get(route.indexOf(next));
			s.dwellUntil = 0;
		}
		if (!s.walk.active() || !s.walk.target().equals(s.point)) s.walk.begin(s.point, 1.5, 6.0, now).fastest().purpose("guard patrol");
		WalkTo.State st = s.walk.tick(guard, now);
		if (st == WalkTo.State.ARRIVED) {
			s.arrivals++;
			s.lastArrival = s.point;
			s.dwellUntil = now + (manning ? Balance.ARCHER_MAN_TICKS : Balance.PATROL_DWELL_TICKS);
			s.walk.release(guard);
		} else if (st == WalkTo.State.UNREACHABLE) {
			s.route.markUnreachable(pos(s.point), now);
			s.walk.release(guard);
			Pos next = s.route.next(route, pos(s.point), now);
			s.point = points.get(route.indexOf(next));
		}
	}

	/** Guard {@code i} of {@code n} on its shift starts at {@code i * points / n}. */
	private static int startIndex(ServerLevel level, Villager guard, int pointCount) {
		Optional<VillageState> village = VillageClaims.current(level.getServer());
		if (village.isEmpty()) return 0;
		Optional<GuardShift> mine = village.get().guardShift(guard.getUUID());
		if (mine.isEmpty()) return 0;
		int index = 0, count = 0;
		for (UUID id : village.get().guardIds()) {
			Optional<GuardShift> other = village.get().guardShift(id);
			if (other.isEmpty() || other.get().shift() != mine.get().shift()) continue;
			if (id.equals(guard.getUUID())) index = count;
			count++;
		}
		return PatrolRoute.start(pointCount, index, count);
	}
}
