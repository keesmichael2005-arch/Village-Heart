package dev.villageheart.core.heart;

import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.OutdoorScore;
import java.util.Optional;

/**
 * The village's appeal on the Heart screen (#134), each number 0 to 100 or {@link #NOT_SCORED}.
 *
 * @param village  the village's score; not scored until the outdoors has been surveyed once, at a dawn
 * @param houses   the scored Houses' average; not scored when no House is
 * @param roads    the outdoor parts: roads that join buildings,
 * @param light    light,
 * @param greenery and flowers and trees by the roads; not scored together with {@code village}
 */
public record AppealView(int village, int houses, int roads, int light, int greenery) {
	public static final int NOT_SCORED = -1;
	public static final AppealView NONE = new AppealView(NOT_SCORED, NOT_SCORED, NOT_SCORED, NOT_SCORED, NOT_SCORED);

	public static AppealView of(AppealBook book) {
		int houses = book.houses().isEmpty() ? NOT_SCORED : (int) Math.round(book.housesAverage());
		Optional<OutdoorScore> out = book.outdoorScore();
		if (out.isEmpty()) return new AppealView(NOT_SCORED, houses, NOT_SCORED, NOT_SCORED, NOT_SCORED);
		OutdoorScore o = out.get();
		return new AppealView(book.village().orElse(NOT_SCORED), houses, (int) Math.round(o.roads()), (int) Math.round(o.light()),
				(int) Math.round(o.greenery()));
	}

	/** Whether the village has a score yet. */
	public boolean scored() { return village != NOT_SCORED; }
}
