package dev.villageheart.core.people;

import dev.villageheart.core.Balance;

/** Something two villagers did together (#132). The size is in whole points before the Chatty/Shy factors; a clashing pair takes it the other way. */
public enum RelationEvent {
	GREETING(Balance.RELATION_GREETING),
	BELL_CHAT(Balance.RELATION_BELL_CHAT),
	TAVERN_TABLE(Balance.RELATION_TAVERN_TABLE),
	WORKED_TOGETHER(Balance.RELATION_WORKED_TOGETHER),
	RAID_TOGETHER(Balance.RELATION_RAID_TOGETHER);

	private final int points;

	RelationEvent(int points) { this.points = points; }

	public int points() { return points; }
}
