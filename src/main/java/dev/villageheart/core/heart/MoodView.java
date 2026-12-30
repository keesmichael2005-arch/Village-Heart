package dev.villageheart.core.heart;

import dev.villageheart.core.mood.Mood;
import dev.villageheart.core.mood.MoodReason;
import java.util.ArrayList;
import java.util.List;

/**
 * One villager's mood on its page (#133): the score, 0 to 100, and its reasons, strongest first. It keeps the wire caps: at most
 * {@link HeartLimits#MAX_MOOD_REASONS} reasons ({@code more} counts those left out), each with at most {@link HeartLimits#MAX_MOOD_ARGS} args,
 * cut to the length of a name.
 */
public record MoodView(int score, List<MoodReason> reasons, int more) {
	public MoodView {
		int left = Math.max(0, reasons.size() - HeartLimits.MAX_MOOD_REASONS);
		more = Math.max(0, more) + left;
		reasons = reasons.stream().limit(HeartLimits.MAX_MOOD_REASONS).map(MoodView::bounded).toList();
	}

	public static MoodView of(Mood m) { return new MoodView(m.score(), m.reasons(), 0); }

	private static MoodReason bounded(MoodReason r) {
		List<String> args = new ArrayList<>();
		for (String a : r.args()) if (args.size() < HeartLimits.MAX_MOOD_ARGS) args.add(HeartLimits.cut(a, HeartLimits.MAX_NAME));
		return new MoodReason(r.kind(), r.points(), args);
	}
}
