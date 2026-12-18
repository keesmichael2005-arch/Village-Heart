package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.MeetingSpots;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import dev.villageheart.core.worker.MeetingMingle;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.walk.WalkMaps;
import dev.villageheart.worker.job.WorkstationStand;
import dev.villageheart.world.VillageTicker;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The meeting: walk to this villager's own spot round the bell on the route planner (#79 phase 3: {@link MeetingSpots}, given out by the
 * order of the village's workers, so the villagers do not all head for one cell beside the bell). Once there it has arrived for this
 * meeting and mills about with Minecraft's own meeting behaviour ({@link MingleAtBell}, #92) while it stays within
 * {@link Balance#MEET_RADIUS} of the bell; a villager farther off (a deposit trip took it to Storage, it was pushed away) is walked back to its
 * spot. Without a walk map round the bell yet, the spot is the first open side of the bell, as before. A deposit trip owns the walk while it
 * runs, and a villager who is already asleep is not in this activity.
 */
public final class MeetAtBell extends Behavior<Villager> {
	private final WalkTo walk = new WalkTo();
	/** This villager's spot, worked out again every {@link #SPOT_TICKS} (the map round the bell may change). */
	private BlockPos spot;
	private BlockPos spotBell;
	private long spotAt = Long.MIN_VALUE;
	private static final int SPOT_TICKS = 200;
	/** A villager this close (3D, to the bottom centre of its spot) has arrived: the spot may be taken by a villager milling about. */
	static final double ARRIVE_REACH = 1.5;
	/** The day (day time / day length) of the meeting each villager has arrived at; it mills about from then on. Runtime only. */
	private static final Map<Villager, Long> ARRIVED = new WeakHashMap<>();

	MeetAtBell() {
		super(ImmutableMap.of(), 20 * 60 * 10);
	}

	static Optional<BlockPos> bell(ServerLevel level, Villager villager) {
		Optional<GlobalPos> mem = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
		if (mem.isEmpty() || !mem.get().dimension().equals(level.dimension())) return Optional.empty();
		return Optional.of(mem.get().pos());
	}

	private static long day(ServerLevel level) { return level.getDayTime() / Balance.DAY_TICKS; }

	/** True when the villager has arrived at today's meeting (it reached its spot once). Tests read it. */
	public static boolean arrived(ServerLevel level, Villager villager) {
		Long d = ARRIVED.get(villager);
		return d != null && d == day(level);
	}

	/** True when the villager is within {@link Balance#MEET_RADIUS} of the bell (and about its height). */
	static boolean nearBell(Villager villager, BlockPos bell) {
		return MeetingMingle.near(villager.getX() - (bell.getX() + 0.5), villager.getY() - bell.getY(), villager.getZ() - (bell.getZ() + 0.5));
	}

	/**
	 * The villager mills about now: it has arrived at today's meeting, is near the bell, and is not on a deposit trip or asleep
	 * ({@link MingleAtBell} runs only then).
	 */
	static boolean mingling(ServerLevel level, Villager villager) {
		if (Workers.tripRunning(villager) || villager.isSleeping() || !arrived(level, villager)) return false;
		Optional<BlockPos> bell = bell(level, villager);
		return bell.isPresent() && nearBell(villager, bell.get());
	}

	/** This villager's spot at the meeting: its own cell round the bell, else the first open side of the bell (or the bell itself). */
	private BlockPos spot(ServerLevel level, Villager villager, BlockPos bell, long now) {
		if (spot != null && bell.equals(spotBell) && now - spotAt < SPOT_TICKS) return spot;
		spotBell = bell;
		spotAt = now;
		spot = ownSpot(level, villager, bell);
		return spot;
	}

	/** This villager's own cell round the bell, else the first open side of the bell (or the bell itself). Also the celebration's spot (#112). */
	static BlockPos ownSpot(ServerLevel level, Villager villager, BlockPos bell) {
		long cell = MeetingSpots.spot(WalkMaps.map(level), bell.getX(), bell.getY(), bell.getZ(), index(level, villager));
		return cell == WalkMap.NONE ? WorkstationStand.spot(level, bell, villager.position())
				: new BlockPos(Trail.unpackX(cell), Trail.unpackY(cell), Trail.unpackZ(cell));
	}

	/**
	 * The villager's place in the order of the village's workers (by id): which spot round the bell is its own. A worker with no record in the
	 * village (none in play) takes a spot by its id, so two of them do not share one.
	 */
	private static int index(ServerLevel level, Villager villager) {
		int byId = Math.floorMod(villager.getUUID().hashCode(), 1 << 16);
		return dev.villageheart.world.VillageClaims.current(level.getServer()).map(v -> {
			java.util.List<java.util.UUID> ids = new java.util.ArrayList<>();
			for (var w : v.workers()) ids.add(w.villager());
			ids.sort(null);
			int i = ids.indexOf(villager.getUUID());
			return i >= 0 ? i : byId;
		}).orElse(byId);
	}

	/** At the spot: within {@link #ARRIVE_REACH} of it (beside the bell when the spot is a side of it). */
	private static boolean at(Villager villager, BlockPos spot, BlockPos bell) {
		if (spot.equals(bell)) return WorkstationStand.at(villager, bell);
		return WalkTo.distance(villager, spot) <= ARRIVE_REACH && Math.abs(villager.getY() - spot.getY()) < 1.0;
	}

	private static double reach(BlockPos spot, BlockPos bell) { return spot.equals(bell) ? 1.5 : ARRIVE_REACH; }

	/**
	 * Walked by the route planner now: not yet at its spot today, or arrived and then farther than {@link Balance#MEET_RADIUS} from the
	 * bell. Marks the arrival when it is at its spot.
	 */
	private boolean needsWalk(ServerLevel level, Villager villager, BlockPos bell, long now) {
		if (arrived(level, villager)) return !nearBell(villager, bell);
		if (at(villager, spot(level, villager, bell, now), bell)) {
			ARRIVED.put(villager, day(level));
			return false;
		}
		return true;
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		if (Workers.tripRunning(villager) || villager.isSleeping()) return false;
		Optional<BlockPos> bell = bell(level, villager);
		return bell.isPresent() && needsWalk(level, villager, bell.get(), level.getGameTime());
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			bell(level, villager).ifPresent(b -> {
				BlockPos s = spot(level, villager, b, gameTime);
				walk.begin(s, reach(s, b), gameTime).keepTrying().purpose("bell");
			});
		}
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
		// the meeting only: a bell that cannot be reached must not hold the walk home, or the next day's work
		if (!villager.getBrain().isActive(net.minecraft.world.entity.schedule.Activity.MEET)) return false;
		if (Workers.tripRunning(villager) || villager.isSleeping()) return false;
		Optional<BlockPos> bell = bell(level, villager);
		if (bell.isEmpty()) return false;
		// walked back from too far off, or still on the way: on to the spot itself, then it has arrived (again)
		if (at(villager, spot(level, villager, bell.get(), gameTime), bell.get())) {
			ARRIVED.put(villager, day(level));
			return false;
		}
		return true;
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			if (Workers.tripRunning(villager)) {
				walk.release(villager);
				return;
			}
			Optional<BlockPos> bell = bell(level, villager);
			if (bell.isEmpty()) return;
			BlockPos s = spot(level, villager, bell.get(), gameTime);
			if (!walk.active() || !walk.target().equals(s)) walk.begin(s, reach(s, bell.get()), gameTime).keepTrying().purpose("bell");
			if (walk.tick(villager, gameTime) == WalkTo.State.ARRIVED) ARRIVED.put(villager, day(level));
			walk.showStall(villager);
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long gameTime) {
		walk.release(villager);
	}
}
