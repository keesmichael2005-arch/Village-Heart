package dev.villageheart.worker.pocket;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.Balance;
import dev.villageheart.core.job.ToolDay;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.world.VillageTicker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Morning, walk to the worker's chest and take the tool. At the end of work, walk back and put it in before the cargo is dumped.
 * A full chest leaves the tool in slot 0 overnight.
 *
 * <p>"The end of work" is the worker's own evening ({@link WorkerBrain#phaseFor}, {@link ToolDay#returnsTool}): the walk home from 11000
 * without a tavern in the village; with one (#116) from 10000, for a home-goer on the walk home and for a tavern-goer before it walks to
 * the tavern. While the errand runs, the walk home and the walk to the tavern wait ({@link #running}). An evening errand waits for a
 * deposit trip already under way, and one that stalls on the way to the chest gives up for the evening: the tool stays in the pocket, as
 * with a full chest, so a chest nobody can reach never keeps the worker from its bed or its tavern.
 */
public final class ToolErrand extends Behavior<Villager> {
	private static final double ARRIVE = 2.0;
	/**
	 * Villager -> game time its errand last ticked. Runtime only. A flag older than {@link #STALE_TICKS} belongs to an errand that was dropped
	 * without its stop (a brain rebuilt mid-errand) and no longer holds the other walks back.
	 */
	private static final java.util.Map<Villager, Long> RUNNING = new java.util.WeakHashMap<>();
	private static final long STALE_TICKS = 100;
	/** Villager -> the day its evening errand gave up (stalled on the way). Runtime only. */
	private static final java.util.Map<Villager, Long> GAVE_UP = new java.util.WeakHashMap<>();

	private final WalkTo walk = new WalkTo();
	private boolean done;
	private boolean evening;

	public ToolErrand() {
		super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED), 600);
	}

	/** True while this worker's errand walks to its chest: the walk home and the walk to the tavern wait. */
	public static boolean running(Villager v) {
		Long at;
		synchronized (RUNNING) {
			at = RUNNING.get(v);
		}
		return at != null && v.level().getGameTime() - at <= STALE_TICKS;
	}

	/** True when this evening's errand stalled on the way to the chest: the tool stays in the pocket tonight. */
	public static boolean gaveUpTonight(ServerLevel level, Villager v) {
		Long day;
		synchronized (GAVE_UP) {
			day = GAVE_UP.get(v);
		}
		return day != null && day == day(level);
	}

	/** The day index: the evening phases (10000 to 13000) never cross midnight. */
	private static long day(ServerLevel level) { return Math.floorDiv(level.getDayTime(), (long) Balance.DAY_TICKS); }

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager v) {
		DayPhase phase = WorkerBrain.phaseFor(v, level);
		if (phase == DayPhase.WAKE) return ToolDay.morning(Pockets.holdingTool(v), Pockets.chestHasTool(level.getServer(), v)) == ToolDay.Morning.TAKE;
		// a deposit trip under way (the meeting's) owns the walk: the tool goes back after it
		if (ToolDay.returnsTool(phase)) return !dev.villageheart.worker.Workers.tripRunning(v) && Pockets.mustReturnTool(level, v);
		return false;
	}

	@Override
	protected void start(ServerLevel level, Villager v, long gameTime) {
		done = false;
		evening = WorkerBrain.phaseFor(v, level) != DayPhase.WAKE;
		BlockPos chest = chest(level, v);
		if (chest == null) {
			done = true;
			return;
		}
		v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		walk.begin(chest, ARRIVE, gameTime).keepTrying().purpose("tool chest");
		mark(v, gameTime);
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager v, long gameTime) { return !done; }

	@Override
	protected void tick(ServerLevel level, Villager v, long gameTime) {
		try (var t = VillageTicker.section()) {
			mark(v, gameTime);
			WalkTo.State state = walk.tick(v, gameTime);
			walk.showStall(v);
			if (state == WalkTo.State.WALKING) {
				if (evening && walk.stalled()) {
					synchronized (GAVE_UP) {
						GAVE_UP.put(v, day(level));
					}
					done = true;
				}
				return;
			}
			if (evening) Pockets.returnTool(level.getServer(), v);
			else Pockets.takeTool(level.getServer(), v);
			done = true;
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager v, long gameTime) {
		walk.release(v);
		synchronized (RUNNING) {
			RUNNING.remove(v);
		}
	}

	private static void mark(Villager v, long gameTime) {
		synchronized (RUNNING) {
			RUNNING.put(v, gameTime);
		}
	}

	private static BlockPos chest(ServerLevel level, Villager v) {
		var data = v.getAttached(dev.villageheart.worker.WorkerAttachments.WORKER);
		if (data == null || data.chest().isEmpty()) return null;
		return Pockets.pos(data.chest().get());
	}
}
