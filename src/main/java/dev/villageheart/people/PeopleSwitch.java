package dev.villageheart.people;

/**
 * The test switch of villager lives (#132). Production: traits and relationships are live. The GameTest reset turns them off, so the
 * timing-sensitive tests of earlier work keep their pace (everyone has neutral traits and no relationship moves); a test of #132 turns them
 * back on with {@link #live}. The book is still kept (and traits still rolled) while off; only their effects and the events stop.
 */
public final class PeopleSwitch {
	private PeopleSwitch() {}

	/** True: traits act and relationship events count. */
	public static volatile boolean live = true;

	public static void production() { live = true; }
}
