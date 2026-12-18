package dev.villageheart.core.tavern;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.DaySchedule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The evening with a tavern (#116, DESIGN section 4). Without a tavern the day is as before ({@link DaySchedule}). With one the bell meeting
 * ends at {@link Balance#TAVERN_MEET_END}; each hired worker rolls once a day ({@link #goes}, a pure function of its id and the day, so a
 * reload does not re-roll): a tavern-goer spends the evening at the tavern and goes home to bed at {@link Balance#TAVERN_LEAVE}, a home-goer
 * goes home from the bell and sleeps at {@link Balance#SLEEP_START} as before.
 */
public final class TavernEvening {
	private TavernEvening() {}

	/** What a worker does this evening. */
	public enum Plan { NO_TAVERN, TAVERN, HOME }

	/** The day index of a day time. */
	public static long day(long dayTime) { return Math.floorDiv(dayTime, (long) Balance.DAY_TICKS); }

	/** The worker's roll for the day, in [0, 1). */
	public static double roll(UUID worker, long day) {
		long h = mix(worker.getMostSignificantBits() ^ mix(worker.getLeastSignificantBits() ^ mix(day + 0x7A7E_4E00L)));
		return (h >>> 11) * 0x1.0p-53;
	}

	/** True when the worker spends this day's evening at the tavern (about {@link Balance#TAVERN_GO_CHANCE} of the days). */
	public static boolean goes(UUID worker, long day) { return goes(worker, day, Balance.TAVERN_GO_CHANCE); }

	/** The same with this worker's own chance (#132: Social every night, Homebody 1 night in 4). */
	public static boolean goes(UUID worker, long day, double chance) { return roll(worker, day) < chance; }

	public static Plan plan(boolean hasTavern, UUID worker, long day) {
		if (!hasTavern) return Plan.NO_TAVERN;
		return goes(worker, day) ? Plan.TAVERN : Plan.HOME;
	}

	/** The part of the day for a worker with this evening plan. */
	public static DayPhase phaseAt(long dayTime, Plan plan) { return phaseAt(dayTime, plan, Balance.WORK_START, Balance.TAVERN_LEAVE); }

	/** The same for a worker whose work starts at {@code workStart} and who leaves the tavern at {@code leave} (#132: traits). */
	public static DayPhase phaseAt(long dayTime, Plan plan, int workStart, int leave) {
		if (plan == Plan.NO_TAVERN) return DaySchedule.phaseAt(dayTime, workStart);
		long t = Math.floorMod(dayTime, (long) Balance.DAY_TICKS);
		if (t < Balance.WORK_END) return DaySchedule.phaseAt(t, workStart);
		if (t < Balance.TAVERN_MEET_END) return DayPhase.MEET;
		if (plan == Plan.TAVERN) return t < leave ? DayPhase.TAVERN : DayPhase.SLEEP;
		return t < Balance.SLEEP_START ? DayPhase.GO_HOME : DayPhase.SLEEP;
	}

	/**
	 * The spots round the tables (given by their fence), at the fence's height: north, east, south and west of each, in table order. A cell
	 * that is another table, or already a spot of an earlier table, is left out. The glue drops the spots nobody can stand on.
	 */
	public static List<Pos> spots(List<Pos> tables) {
		Set<Long> fences = new HashSet<>();
		for (Pos t : tables) fences.add(t.pack());
		LinkedHashSet<Pos> out = new LinkedHashSet<>();
		Dir[] sides = {Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST};
		for (Pos t : tables) {
			for (int i = 0; i < Balance.TAVERN_SPOTS_PER_TABLE && i < sides.length; i++) {
				Pos s = t.offset(sides[i]);
				if (!fences.contains(s.pack())) out.add(s);
			}
		}
		return new ArrayList<>(out);
	}

	/** The spot of the goer at {@code index} in the order of the tavern's goers, or empty: no spot left, it mills about in the room. */
	public static <T> Optional<T> spotFor(int index, List<T> spots) {
		return index >= 0 && index < spots.size() ? Optional.of(spots.get(index)) : Optional.empty();
	}

	/** The index of the tavern nearest to {@code from} (squared distance; ties to the first), or empty when there is none. */
	public static Optional<Integer> nearest(List<Pos> taverns, Pos from) {
		int best = -1;
		long bestD = Long.MAX_VALUE;
		for (int i = 0; i < taverns.size(); i++) {
			Pos p = taverns.get(i);
			long dx = p.x() - from.x(), dy = p.y() - from.y(), dz = p.z() - from.z();
			long d = dx * dx + dy * dy + dz * dz;
			if (d < bestD) {
				bestD = d;
				best = i;
			}
		}
		return best < 0 ? Optional.empty() : Optional.of(best);
	}

	/** SplitMix64's finaliser. */
	static long mix(long z) {
		z = (z ^ (z >>> 30)) * 0xBF58_476D_1CE4_E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D0_49BB_1331_11EBL;
		return z ^ (z >>> 31);
	}
}
