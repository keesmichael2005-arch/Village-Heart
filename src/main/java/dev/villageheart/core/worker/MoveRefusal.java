package dev.villageheart.core.worker;

import java.util.Locale;

/**
 * Why moving a worker to another building was refused (#132), first check first. Each has a {@code message.villageheart.move.<key>} lang key
 * whose English is {@link #message()}.
 */
public enum MoveRefusal {
	NOT_A_WORKER, SAME_BUILDING, OTHER_JOB, NO_FREE_SLOT, NO_FREE_CHEST;

	public String langKey() { return "message.villageheart.move." + name().toLowerCase(Locale.ROOT); }

	public String message() {
		return switch (this) {
			case NOT_A_WORKER -> "That villager is not one of your workers.";
			case SAME_BUILDING -> "That worker already works there.";
			case OTHER_JOB -> "A worker can only move to a building of the same job. Fire and hire to change the job.";
			case NO_FREE_SLOT -> "That building has no free slot.";
			case NO_FREE_CHEST -> "That building has no free chest for the worker.";
		};
	}
}
