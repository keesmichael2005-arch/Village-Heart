package dev.villageheart.core.gear;

import dev.villageheart.core.Balance;
import dev.villageheart.core.job.ToolRequirement;

/** The hand-off between a worker's own craft and a smith (M19a plan 3.8). */
public final class SupplyRule {
	private SupplyRule() {}

	/**
	 * May this worker start a self-craft for this slot now? Without a serving smith, always. With one, only for a MISSING slot of a REQUIRED
	 * tool that has had no open order for {@code SELF_CRAFT_FALLBACK_TICKS} work ticks.
	 */
	public static boolean selfCraftMayStart(boolean smithServes, SlotState state, ToolRequirement.Mode mode, long slotOpenWorkTicks) {
		if (!smithServes) return true;
		return state == SlotState.MISSING && mode == ToolRequirement.Mode.REQUIRED && slotOpenWorkTicks >= Balance.SELF_CRAFT_FALLBACK_TICKS;
	}

	/**
	 * The fallback clock of one slot, stepped once a plan. A slot that is filled or has an order resets it. While a smith is working towards
	 * the tool the clock waits (Kees, 2026-12-13, #82): the smith gets to the order, and the worker does not start a slower self-made tool.
	 */
	public static long nextOpenTicks(long ticks, boolean slotOpen, boolean smithWorking, int step) {
		if (!slotOpen) return 0;
		return smithWorking ? ticks : ticks + step;
	}

	/**
	 * A smith works towards a tool while it is on a job (not idle), not stuck on a walk, fed enough to work, and the stockpile can make that
	 * tool. If any of those is false, the worker's fallback clock runs.
	 */
	public static boolean smithWorking(boolean onAJob, boolean stuck, boolean canWork, boolean canMake) {
		return onAJob && !stuck && canWork && canMake;
	}
}
