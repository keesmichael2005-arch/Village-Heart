package dev.villageheart.core.talk;

import dev.villageheart.core.Balance;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.WorkerStatus;

/** When villagers talk (#162). Every number is in {@link Balance}. Nothing here changes what a villager does, only what it says. */
public final class TalkRules {
	private TalkRules() {}

	/** A status a villager complains about: a missing tool or full storage. */
	public static boolean problem(WorkerStatus status) { return status == WorkerStatus.NEEDS_TOOL || status == WorkerStatus.STORAGE_FULL; }

	/** The walk home, the evening at the tavern, and up at bedtime. */
	public static boolean night(DayPhase phase) { return phase == DayPhase.GO_HOME || phase == DayPhase.TAVERN || phase == DayPhase.SLEEP; }

	/**
	 * A player whose body touches a villager's walked into it: it moved (mx, mz) this tick, at walking pace, toward the villager, which is at
	 * (dx, dz) from it. Standing, sneaking, walking past and a teleport are no shove.
	 */
	public static boolean shoves(double mx, double mz, double dx, double dz) {
		double far = Math.hypot(dx, dz);
		if (Math.hypot(mx, mz) > Balance.TALK_SHOVE_SPEED_MAX) return false;
		double toward = far < 1.0E-4 ? Math.hypot(mx, mz) : (mx * dx + mz * dz) / far;
		return toward >= Balance.TALK_SHOVE_SPEED;
	}

	/** Two lines at once, their speakers this far from one player: it would hear them through each other. */
	public static boolean clash(double distanceA, double distanceB) {
		return distanceA <= Balance.TALK_ALONE_RANGE && distanceB <= Balance.TALK_ALONE_RANGE;
	}

	/**
	 * Ticks from the last line a player heard (a shove: from the last shove line) to the next one of this situation. {@code roll} in [0, 1)
	 * varies the ordinary gap by {@link Balance#TALK_PLAYER_GAP_SPREAD} either way.
	 */
	public static long gap(Situation situation, TalkLevel level, double roll) {
		if (situation == Situation.SHOVED) return Balance.TALK_SHOVED_GAP;
		if (situation == Situation.RAID || situation == Situation.WON) return scaled(Balance.TALK_RAID_GAP, level);
		return scaled(Math.round(Balance.TALK_PLAYER_GAP * (1 + Balance.TALK_PLAYER_GAP_SPREAD * (2 * roll - 1))), level);
	}

	/** Ticks from one conversation a player heard to the next. */
	public static long chatGap(TalkLevel level) { return scaled(Balance.TALK_CHAT_GAP, level); }

	/** Quiet: {@link Balance#TALK_SETTING_FACTOR} times the gap; Lots: the gap divided by it. */
	private static long scaled(long gap, TalkLevel level) {
		return switch (level) {
			case QUIET -> gap * Balance.TALK_SETTING_FACTOR;
			case LOTS -> gap / Balance.TALK_SETTING_FACTOR;
			case NORMAL, OFF -> gap;
		};
	}
}
