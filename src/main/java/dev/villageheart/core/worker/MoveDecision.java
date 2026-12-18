package dev.villageheart.core.worker;

import dev.villageheart.core.HeartLocation;

/** What {@link JobSlots#move} decided (#132). */
public sealed interface MoveDecision {
	record Moved(SiteView site, HeartLocation jobBlock) implements MoveDecision {}

	record Refused(MoveRefusal reason) implements MoveDecision {}
}
