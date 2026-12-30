package dev.villageheart.core.heart;

import dev.villageheart.core.Balance;
import dev.villageheart.core.heart.CaravanLines.Text;
import dev.villageheart.core.mood.MoodBand;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.mood.VillageMood;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * What the Heart book writes about mood (#133): the score and its reasons on a villager's page, and the average with the most common complaint
 * on the Village page. The numbers come from the server ({@link MoodView}, {@link VillageMood}); here they only get their words. Every village
 * line fits the page whole (MoodLinesTest, with the default font's widths); a reason that names villagers may wrap.
 */
public final class MoodLines {
	private MoodLines() {}

	/** A reason's points stand right-aligned in a column this wide; its words start at {@code TEXT_X}. */
	public static final int POINTS_W = 18, TEXT_X = POINTS_W + 4;
	/** A villager's page lists this many reasons; the rest are in the tooltip of one more line. */
	public static final int SHOWN = 6;

	// ---- a villager's page ---------------------------------------------------------------------------

	/** "Mood 72 (Happy)". */
	public static Text score(int score) { return new Text("mood.score", Integer.toString(score), MoodBand.of(score).displayName()); }

	/** "+10" or "-15". */
	public static String points(int points) { return points > 0 ? "+" + points : Integer.toString(points); }

	/** Why, without its points: "Tavern last night". */
	public static Text reason(MoodReason r) {
		List<String> a = r.args();
		String key = "mood.why." + r.kind().id();
		return switch (r.kind()) {
			case FRIENDS, DISLIKED_COWORKERS -> new Text(HeartTexts.countSuffix(key, a.size()), String.join(", ", a));
			case MISSED_DINNER -> new Text(HeartTexts.countSuffix(key, a.equals(List.of("1")) ? 1 : 2));
			case NEW_BABY, FRIEND_DIED, FAMILY_DIED -> a.isEmpty() ? new Text(key + ".no_name") : new Text(key, a.get(0));
			case VARIED_FOOD, NICE_HOUSE, POOR_HOUSE -> new Text(key, a);
			case COOKED_DINNER, TAVERN, RAID_WON, NO_HOME, UNPAID -> new Text(key);
		};
	}

	/** How many reasons the page lists: all of them, or {@link #SHOWN} when at least two would follow (one takes no more room than saying so). */
	public static int shown(MoodView m) { return m.reasons().size() + m.more() <= SHOWN + 1 ? m.reasons().size() : SHOWN; }

	/** The tooltip of the score: how the reasons move it. */
	public static Text personTip() { return new Text("mood.tip", Integer.toString(Balance.MOOD_START)); }

	// ---- the Village page ----------------------------------------------------------------------------

	/** The average with its band; empty with nobody in the village. */
	public static Optional<Text> village(VillageMood m) { return m.average().isPresent() ? Optional.of(score(m.average().getAsInt())) : Optional.empty(); }

	/** The most common complaint and how many have it: "3 complain: no home". Empty when nobody complains. */
	public static Optional<Text> complaint(VillageMood m) {
		return m.complaint().filter(c -> HeartTexts.EN.containsKey(HeartTexts.PREFIX + "mood.all." + c.kind().id()))
				.map(c -> new Text(HeartTexts.countSuffix("mood.all." + c.kind().id(), c.villagers()), Integer.toString(c.villagers())));
	}

	/** The tooltip, a text a line: the average, the complaint, and what they are. */
	public static List<Text> villageTip(VillageMood m) {
		return village(m).map(score -> List.of(score, complaint(m).orElse(new Text("mood.no_complaint")), new Text("mood.village_tip"))).orElse(List.of());
	}

	/** Both scores at the right of the word Today, when the alerts need the rest of the page. */
	public record Shared(Text appeal, Text mood) {}

	/** The short forms that fit {@code room} together, {@link AppealLines#GAP} apart: "Appeal 56" and "Mood 62", else the mood's word alone. */
	public static Shared shared(AppealView appeal, VillageMood mood, ToIntFunction<Text> width, int room) {
		List<Text> forms = AppealLines.villageShort(appeal);
		Text a = forms.get(forms.size() - 1);
		int score = mood.average().orElse(Balance.MOOD_START);
		return new Shared(a, CaravanLines.choose(List.of(new Text("mood.short", Integer.toString(score)), new Text("mood.band", MoodBand.of(score).displayName())),
				width, room - AppealLines.GAP - width.applyAsInt(a)));
	}
}
