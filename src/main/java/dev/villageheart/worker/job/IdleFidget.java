package dev.villageheart.worker.job;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import dev.villageheart.core.worker.LivelyRules;
import dev.villageheart.worker.walk.WalkMaps;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Fidgeting while standing idle at the workstation (#94): every {@link Balance#FIDGET_MIN} to {@link Balance#FIDGET_MAX} ticks a villager
 * standing at its idle stand looks at a random spot near it, or steps to a free cell within {@link Balance#FIDGET_STEP} blocks of the stand
 * and back ({@link LivelyRules#fidgetStep}). A job calls {@link #tick} first thing on each tick it stands idle (the farmer at the
 * Farmhouse, the cook, the builder, the lumberjack at its camp, the smith, the rancher, the rain wait at the workstation) and leaves the
 * tick to it while it returns true: the step owns the walker, so the job's own walk back to the stand does not fight it. A job with work
 * to do does not call it, so a fidget never delays work: a step under way is simply dropped (the job's walk takes the navigation over).
 * Runtime only.
 */
public final class IdleFidget {
	private enum Phase { STAND, OUT, PAUSE, BACK }

	private static final class State {
		Phase phase = Phase.STAND;
		long dueAt = Long.MIN_VALUE;
		long phaseAt;
		long tickedAt = Long.MIN_VALUE;
		BlockPos workstation;
		double sx, sy, sz;
		double tx, ty, tz;
	}

	private static final Map<Villager, State> STATES = new WeakHashMap<>();
	/** A step out or back gives up after this long (the job's own walk takes the villager back to its stand). */
	private static final int STEP_MAX_TICKS = 60;
	/** A step has arrived within this distance (across) of its cell centre. */
	private static final double STEP_NEAR = 0.3;
	private static final float STEP_SPEED = 0.4F;
	/** A fidget look lasts this long. */
	private static final int LOOK_TICKS = 50;

	private IdleFidget() {}

	/** True while a fidget step is under way (out, pausing or back) and was ticked within the last couple of ticks. */
	public static boolean busy(Villager v, long now) {
		State s = STATES.get(v);
		return s != null && s.phase != Phase.STAND && now - s.tickedAt <= 2 && now >= s.tickedAt;
	}

	/**
	 * One idle tick at the stand beside {@code workstation}. True while a fidget step owns the walker (the caller returns at once and does
	 * not walk); false otherwise (at the stand, waiting for the next fidget or looking about; or away from the stand: the job walks back).
	 */
	public static boolean tick(ServerLevel level, Villager v, BlockPos workstation, long now) {
		State s = STATES.computeIfAbsent(v, k -> new State());
		if (now - s.tickedAt > 2 || now < s.tickedAt || !workstation.equals(s.workstation)) {
			// not idle here a moment ago (work came, or another stand): start over, the next fidget a while after arriving
			s.phase = Phase.STAND;
			s.workstation = workstation;
			s.dueAt = Long.MIN_VALUE;
		}
		s.tickedAt = now;
		switch (s.phase) {
			case OUT -> {
				if (steer(v, s.tx, s.ty, s.tz) || now - s.phaseAt > STEP_MAX_TICKS) next(s, Phase.PAUSE, now);
				return true;
			}
			case PAUSE -> {
				if (now - s.phaseAt >= 20 + (v.getId() & 15)) next(s, Phase.BACK, now);
				return true;
			}
			case BACK -> {
				if (steer(v, s.sx, s.sy, s.sz) || now - s.phaseAt > STEP_MAX_TICKS) {
					s.phase = Phase.STAND;
					s.dueAt = now + LivelyRules.fidgetWait(v.getRandom().nextDouble());
					return false;
				}
				return true;
			}
			default -> { }
		}
		if (!WorkstationStand.at(v, workstation)) {
			s.dueAt = Long.MIN_VALUE;
			return false;
		}
		if (s.dueAt == Long.MIN_VALUE) {
			s.dueAt = now + LivelyRules.fidgetWait(v.getRandom().nextDouble());
			return false;
		}
		if (!LivelyRules.fidgetDue(now, s.dueAt)) return false;
		s.dueAt = now + LivelyRules.fidgetWait(v.getRandom().nextDouble());
		if (LivelyRules.fidgetKind(v.getRandom().nextDouble()) == LivelyRules.Fidget.LOOK) {
			look(v);
			return false;
		}
		long cell = LivelyRules.fidgetStep(WalkMaps.map(level), v.getBlockX(), v.getBlockY(), v.getBlockZ(), taken(v), v.getRandom().nextDouble());
		if (cell == WalkMap.NONE) {
			look(v);
			return false;
		}
		long here = WalkMaps.map(level).standCell(v.getBlockX(), v.getBlockY(), v.getBlockZ());
		s.sx = here == WalkMap.NONE ? v.getX() : Trail.unpackX(here) + 0.5;
		s.sy = here == WalkMap.NONE ? v.getY() : Trail.unpackY(here);
		s.sz = here == WalkMap.NONE ? v.getZ() : Trail.unpackZ(here) + 0.5;
		s.tx = Trail.unpackX(cell) + 0.5;
		s.ty = Trail.unpackY(cell);
		s.tz = Trail.unpackZ(cell) + 0.5;
		v.getNavigation().stop();
		v.getBrain().eraseMemory(MemoryModuleType.PATH);
		next(s, Phase.OUT, now);
		steer(v, s.tx, s.ty, s.tz);
		return true;
	}

	private static void next(State s, Phase p, long now) {
		s.phase = p;
		s.phaseAt = now;
	}

	/** Steers straight at (x, y, z) (a step of a block or two over open cells); true once there. */
	private static boolean steer(Villager v, double x, double y, double z) {
		double dx = v.getX() - x, dz = v.getZ() - z;
		if (dx * dx + dz * dz <= STEP_NEAR * STEP_NEAR && Math.abs(v.getY() - y) < 1.0) return true;
		if (!v.getNavigation().isDone()) v.getNavigation().stop();
		v.getMoveControl().setWantedPosition(x, y, z, STEP_SPEED * WalkTo.speedFactor(v));
		return false;
	}

	/** Looks at a random spot a few blocks round, for a couple of seconds. */
	private static void look(Villager v) {
		var r = v.getRandom();
		BlockPos at = BlockPos.containing(v.getX() + r.nextInt(9) - 4, v.getEyeY() + r.nextInt(3) - 1, v.getZ() + r.nextInt(9) - 4);
		v.getBrain().setMemoryWithExpiry(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at), LOOK_TICKS);
	}

	/** The cells other villagers stand in round {@code v}: a fidget step never goes there. */
	private static java.util.function.LongPredicate taken(Villager v) {
		Set<Long> cells = new HashSet<>();
		for (Villager o : v.level().getEntitiesOfClass(Villager.class, v.getBoundingBox().inflate(Balance.FIDGET_STEP + 1, 2, Balance.FIDGET_STEP + 1),
				o -> o != v && o.isAlive())) {
			cells.add(WalkMap.cell(o.getBlockX(), o.getBlockY(), o.getBlockZ()));
		}
		return cells::contains;
	}
}
