package dev.villageheart.core.heart;

/**
 * How the right side of the Village page shares its room between Needs you and Today (#133, #134). The alerts come first, then the appeal's
 * section, then the mood:
 * <ul>
 * <li>every alert shows whole above the appeal's section: the average mood stands at the right of the word Today, which takes no room, and the
 * most common complaint under it when there is a line left ({@code complaint}; else it is in the mood's tooltip)
 * <li>they do not: the appeal's score stands beside the word Today, and the mood takes the first line under it, with the complaint on the next
 * one when there is room
 * <li>there is not even one line left: the two scores share the place beside Today, everything else is in their tooltips
 * </ul>
 */
public record VillageRoom(boolean appealSection, MoodPlace mood, boolean complaint) {
	/** Where the average mood is written: nowhere (nobody lives here), beside the word Today, on a line under it, or beside it next to the appeal. */
	public enum MoodPlace { NONE, BESIDE, LINE, SHARED }

	/** The blank paper above the appeal's section and above Today. */
	public static final int GAP = 3;

	/**
	 * @param free      the height between the Needs you heading and Today with its own lines
	 * @param alerts    the height of the alerts when each shows whole
	 * @param appeal    the height of the appeal's section
	 * @param mood      the height of the mood's line, 0 with nobody in the village
	 * @param complaint the height of the complaint's line, 0 for none
	 */
	public static VillageRoom of(int free, int alerts, int appeal, int mood, int complaint) {
		int left = free - alerts - GAP;
		boolean section = left - appeal - GAP >= 0;
		if (section) left -= appeal + GAP;
		if (mood <= 0) return new VillageRoom(section, MoodPlace.NONE, false);
		MoodPlace place = section ? MoodPlace.BESIDE : mood <= left ? MoodPlace.LINE : MoodPlace.SHARED;
		if (place == MoodPlace.LINE) left -= mood;
		return new VillageRoom(section, place, place != MoodPlace.SHARED && complaint > 0 && complaint <= left);
	}

	/** How much higher Today is for the mood's lines under it, given their heights. */
	public int moodHeight(int moodLine, int complaintLine) { return (mood == MoodPlace.LINE ? moodLine : 0) + (complaint ? complaintLine : 0); }
}
