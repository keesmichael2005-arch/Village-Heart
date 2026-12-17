package dev.villageheart.core.heart;

/** What a villager is doing now. STORAGE_FULL and STORAGE_UNREACHABLE come from M7's deposit trips, NEEDS_TOOL and NO_WORK from the job (M9). */
public enum ActivityKind {
	WORKING, IDLE, GOING_HOME, SLEEPING, RESTING, MEETING, PANICKING, HIDING, AWAY, OTHER, STORAGE_FULL, STORAGE_UNREACHABLE, NEEDS_TOOL, NO_WORK,
	/** M20: a builder waits for materials / for a block to go. */
	NEEDS_MATERIALS, BLOCKED,
	/** A loaded worker inside its work site (the miner in the Mineshaft, M16), and a site it cannot reach; appended so old values keep their codec index. */
	AWAY_WORKING, SITE_UNREACHABLE,
	/** M11: missed two dinners or more. */
	TOO_HUNGRY,
	/** M12: unpaid, the worker stops working until the treasury pays it. */
	ON_STRIKE,
	/** M19a: a worker making its own tool (fetching the materials or working on it), and a required tool that cannot be made. Appended. */
	MAKING_WOODEN_TOOL, MAKING_STONE_TOOL, TOOL_NO_MATERIALS, TOOL_NO_SPACE,
	/** M13: a cook with food to cook and no fuel in the stockpile. */
	NEEDS_FUEL,
	/** M18: a guard on its rounds, in a fight, fetching gear, sparring, or wounded and resting. Appended. */
	PATROLLING, FIGHTING, EQUIPPING, TRAINING, WOUNDED,
	/** M22: the merchant sold today's limit / the treasury is full. Appended. */
	DAILY_LIMIT, TREASURY_FULL,
	/** M19: the smith at the anvil, building a golem, short of a material, or short of villagers for a golem. Appended. */
	SMITHING, BUILDING_GOLEM, NEEDS_MATERIAL, NEEDS_VILLAGERS,
	/** M25: a worker heading indoors for a raid, or with nowhere to go. Appended. */
	SHELTERING, NO_SHELTER,
	/** M25: a builder repairing a wall or a gate. Appended. */
	REPAIRING,
	/** Waiting at the workplace while it is precipitating during work time. Appended. */
	OUT_OF_THE_RAIN,
	/** A lumberjack whose workplace has no flag yet. Appended. */
	NEEDS_FLAG,
	/** The worker's own chest is missing. Appended. */
	NEEDS_CHEST,
	/** A rancher with pairs to breed and no feed in Storage (#61). Appended. */
	NEEDS_FEED,
	/** #116: a worker spending the evening at the tavern, and a worker on its cheerful morning after a night there (working faster). Appended. */
	AT_TAVERN, CHEERFUL,
	/** #52: an archer on duty with no bow (it fights with a sword). Appended. */
	NO_BOW;

	/** The row of a worker on its cheerful morning (#116) reads {@link #CHEERFUL} while it works; anything else shows as it is. */
	public ActivityKind withMood(boolean cheerful) { return cheerful && this == WORKING ? CHEERFUL : this; }
}
