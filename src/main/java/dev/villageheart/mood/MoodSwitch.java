package dev.villageheart.mood;

/**
 * The test switch of mood (#133), like {@link dev.villageheart.people.PeopleSwitch}. Production: live. The GameTest reset turns it off, so the
 * timing-sensitive tests of earlier work keep their pace: nothing is written and everybody counts as {@code MOOD_START}. A mood test turns it on.
 */
public final class MoodSwitch {
	private MoodSwitch() {}

	/** True: moods are kept, change work speed and choose the parents. */
	public static volatile boolean live = true;
}
