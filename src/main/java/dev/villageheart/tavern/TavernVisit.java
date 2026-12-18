package dev.villageheart.tavern;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.tavern.TavernEvening;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.world.VillageTicker;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * The evening at the tavern (#116), the one behaviour of the TAVERN activity: walk to the tavern on the route planner, to this goer's own
 * spot at a table (or, with every spot taken, about the room), and stand there facing the table: through dinner (the eating show of
 * {@link TavernShow}) and the music ({@link TavernMusicSystem}: the performer walks to the note block and plays, the others face it and hop now
 * and then). A goer that finds no way to the tavern goes home for the evening ({@link Taverns#markNoRoute}). A deposit trip and the tool
 * errand (the tool back into the goer's own chest first) own the walk while they run, and a goer already asleep stays asleep.
 */
public final class TavernVisit extends Behavior<Villager> {
	/** At a spot: this close across (to the cell's centre) and about its height. */
	private static final double AT_SPOT = 0.6;
	/** A walk that gave up this many times in a row, with the goer still outside the room: no way to the tavern tonight. */
	private static final int FAILS_TO_GIVE_UP = 3;
	/** The look at the table is renewed this often, and at once when the look sink has let it go. */
	private static final int LOOK_TICKS = 40;

	private final WalkTo walk = new WalkTo();
	private BlockPos target;
	private boolean milling;
	private long millUntil;
	private int fails;
	private long lookAt = Long.MIN_VALUE;
	private boolean standing;

	public TavernVisit() {
		super(ImmutableMap.of(), Integer.MAX_VALUE / 4);
	}

	private static boolean mayRun(Villager v) {
		return v.getBrain().isActive(WorkerBrain.TAVERN) && !Workers.tripRunning(v) && !dev.villageheart.worker.pocket.ToolErrand.running(v)
				&& !v.isSleeping();
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager v) { return mayRun(v); }

	@Override
	protected boolean canStillUse(ServerLevel level, Villager v, long gameTime) { return mayRun(v); }

	@Override
	protected void start(ServerLevel level, Villager v, long gameTime) {
		target = null;
		milling = false;
		fails = 0;
		standing = false;
	}

	@Override
	protected void tick(ServerLevel level, Villager v, long gameTime) {
		try (var t = VillageTicker.section()) {
			Optional<Taverns.Site> found = Taverns.siteFor(level, v);
			if (found.isEmpty()) return;
			Taverns.Site site = found.get();
			long day = TavernEvening.day(level.getDayTime());
			TavernShow.tick(level, v, gameTime);
			BlockPos want = target(level, v, site, day, gameTime);
			if (want == null) return;
			if (!at(v, want)) {
				standing = false;
				if (!walk.active() || !walk.target().equals(want)) walk.begin(want, AT_SPOT, gameTime).purpose("tavern");
				WalkTo.State s = walk.tick(v, gameTime);
				if (s == WalkTo.State.ARRIVED) fails = 0;
				if (s == WalkTo.State.UNREACHABLE) {
					walk.release(v);
					if (site.inside(v)) {
						// in the room but this cell cannot be reached (someone stands in the way): somewhere else in the room for a while
						milling = true;
						target = null; // the next target is a detour cell
					} else if (++fails >= FAILS_TO_GIVE_UP) {
						Taverns.markNoRoute(v, day);
					}
				}
				return;
			}
			fails = 0;
			if (walk.active()) walk.release(v);
			if (!standing) {
				v.getNavigation().stop();
				v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
				standing = true;
			}
			face(v, site, want, gameTime);
			TavernMusicSystem.listen(level, v, site, gameTime);
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager v, long gameTime) {
		walk.release(v);
		TavernShow.stop(v);
		target = null;
		standing = false;
	}

	/** Where this goer should be now: the note block while it performs, its spot at a table, else somewhere about the room. */
	private BlockPos target(ServerLevel level, Villager v, Taverns.Site site, long day, long now) {
		BlockPos stage = TavernMusicSystem.stage(level, v, site);
		if (stage != null) return stage;
		Optional<BlockPos> spot = Taverns.spot(site, v, day);
		// a goer with a spot goes back to it once a detour (its spot could not be reached) is over; one without mills about all evening
		boolean detour = milling && (target == null || now < millUntil);
		if (spot.isPresent() && !detour) {
			milling = false;
			return target = spot.get();
		}
		if (!milling || target == null || now >= millUntil || !site.floor().contains(target)) {
			List<BlockPos> floor = site.floor();
			if (floor.isEmpty()) return null;
			milling = true;
			target = floor.get(v.getRandom().nextInt(floor.size()));
			millUntil = now + 100 + v.getRandom().nextInt(140);
		}
		return target;
	}

	private static boolean at(Villager v, BlockPos spot) {
		Vec3 c = Vec3.atBottomCenterOf(spot);
		double dx = v.getX() - c.x, dz = v.getZ() - c.z;
		return dx * dx + dz * dz <= AT_SPOT * AT_SPOT && Math.abs(v.getY() - c.y) < 0.6;
	}

	/** Faces the performer while one plays, else the nearest table. */
	private void face(Villager v, Taverns.Site site, BlockPos at, long now) {
		if (now < lookAt && v.getBrain().hasMemoryValue(MemoryModuleType.LOOK_TARGET)) return;
		lookAt = now + LOOK_TICKS;
		Villager performer = TavernMusicSystem.performer(site);
		if (performer == v && site.noteBlock() != null) {
			v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(site.noteBlock()));
			return;
		}
		if (performer != null && performer != v) {
			v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(performer, true));
			return;
		}
		BlockPos table = null;
		double best = Double.MAX_VALUE;
		for (BlockPos t : site.tables()) {
			double d = t.distSqr(at);
			if (d < best) {
				best = d;
				table = t;
			}
		}
		if (table != null) v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(table.above()));
	}
}
