package dev.villageheart.core.people;

/**
 * One kind of life-story entry (#132). Ordinals are saved: append only. The args of each kind are in {@link StoryEntry}'s factories, the
 * text in the lang file ({@code gui.villageheart.heart.story.<id>}).
 */
public enum StoryKind {
	/** Was here when the Heart was placed. Always kept. */
	FOUNDING,
	/** Born; args: the parents' names. Always kept. */
	BORN,
	/** Arrived in the village. */
	ARRIVED,
	GREW_UP,
	/** Hired; arg: the job id. */
	HIRED,
	/** Fired; arg: the job id. */
	FIRED,
	/** Moved to another building; arg: the job id. */
	MOVED,
	/** Levelled up; args: the job id, the new level. */
	LEVEL_UP,
	/** A new friend; arg: the friend's name. */
	NEW_FRIEND,
	/** A new best friend; arg: the name. */
	BEST_FRIEND,
	/** A new dislike; arg: the name. */
	NEW_DISLIKE,
	/** A child was born; arg: the child's name. */
	CHILD_BORN,
	/** A friend died; arg: the name. */
	FRIEND_DIED,
	/** A family member died; arg: the name. */
	FAMILY_DIED,
	/** Survived a raid. */
	SURVIVED_RAID,
	/** Survived a siege. */
	SURVIVED_SIEGE,
	/** A guard's raid kills; arg: the count. */
	RAID_KILLS,
	/** Went on a caravan trip. */
	CARAVAN_TRIP,
	/** Went on strike. */
	STRIKE,
	/** Played at the Tavern for the first time. */
	TAVERN_PLAY,
	/** Died; arg: the cause id. */
	DIED;

	public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

	/** Entries that never drop out of a full story. */
	public boolean kept() { return this == FOUNDING || this == BORN; }

	public static StoryKind byOrdinal(int i) {
		StoryKind[] all = values();
		return i >= 0 && i < all.length ? all[i] : null;
	}
}
