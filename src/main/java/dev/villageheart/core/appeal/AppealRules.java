package dev.villageheart.core.appeal;

import dev.villageheart.core.Balance;
import java.util.Optional;

/**
 * Village appeal (#134, DESIGN "Village appeal"): a House scores 0 to 100 from its light, space, decoration and windows, 25 points each;
 * the village scores 60% the Houses' average and 40% the outdoors (roads, light, flowers and trees, a third each). Pure; every number is
 * in {@link Balance}. For now it is only a number: nothing in the game reads it yet.
 */
public final class AppealRules {
	private AppealRules() {}

	public static HouseScore house(HouseFacts f) {
		double full = Balance.APPEAL_PART_POINTS;
		double light = f.floor() == 0 ? 0 : full * f.litFloor() / f.floor();
		double perBed = f.floor() / (double) Math.max(1, f.beds());
		double span = Balance.APPEAL_SPACE_FULL_PER_BED - Balance.APPEAL_SPACE_NONE_PER_BED;
		double space = full * clamp01((perBed - Balance.APPEAL_SPACE_NONE_PER_BED) / span);
		double decor = full * curve(f.decor(), Balance.APPEAL_DECOR_FALLOFF);
		double windows = full * Math.min(1.0, f.windows() / (double) windowsNeeded(f.floor()));
		return new HouseScore(light, space, decor, windows);
	}

	/** Window blocks for full points: one per {@link Balance#APPEAL_FLOOR_PER_WINDOW} floor cells (rounded up), at least {@link Balance#APPEAL_WINDOWS_MIN}. */
	public static int windowsNeeded(int floor) {
		return Math.max(Balance.APPEAL_WINDOWS_MIN, (floor + Balance.APPEAL_FLOOR_PER_WINDOW - 1) / Balance.APPEAL_FLOOR_PER_WINDOW);
	}

	/**
	 * The part missing the most points, with its numbers; a tie goes to the earlier part ({@link AppealPart} order). Empty when no part misses
	 * {@link Balance#APPEAL_HINT_MIN_MISSING} points or more (decoration never reaches its last fraction of a point).
	 */
	public static Optional<AppealHint> hint(HouseFacts f) {
		HouseScore s = house(f);
		AppealPart worst = null;
		double most = 0;
		for (AppealPart p : AppealPart.values()) {
			double missing = Balance.APPEAL_PART_POINTS - s.part(p);
			if (worst == null || missing > most + 1e-9) {
				most = missing;
				worst = p;
			}
		}
		if (most < Balance.APPEAL_HINT_MIN_MISSING - 1e-9) return Optional.empty();
		return Optional.of(switch (worst) {
			case LIGHT -> new AppealHint(worst, f.darkFloor(), 0);
			case SPACE -> new AppealHint(worst, f.beds(), f.floor());
			case DECOR -> new AppealHint(worst, f.decor(), 0);
			case WINDOWS -> new AppealHint(worst, f.windows(), windowsNeeded(f.floor()));
		});
	}

	public static OutdoorScore outdoor(OutdoorFacts f) {
		double roads = f.buildings() == 0 ? 0 : 100.0 * f.linked() / f.buildings();
		double roadLight = f.roadCells() == 0 ? 0 : (double) f.litRoadCells() / f.roadCells();
		double groundLight = f.groundCells() == 0 ? 0 : (double) f.litGroundCells() / f.groundCells();
		double light = 50.0 * roadLight + 50.0 * groundLight;
		double greenery = 100.0 * curve(f.greenery(), Balance.APPEAL_GREENERY_FALLOFF);
		return new OutdoorScore(roads, light, greenery);
	}

	/** The village's score: {@link Balance#APPEAL_HOUSES_SHARE} of the Houses' average and the rest of the outdoors, rounded. */
	public static int village(double housesAverage, double outdoor) {
		double share = Balance.APPEAL_HOUSES_SHARE;
		return (int) Math.round(share * housesAverage + (1 - share) * outdoor);
	}

	/** Less and less per item: {@code 1 - falloff^n}, 0 for none, never reaching 1. */
	static double curve(int n, double falloff) { return n <= 0 ? 0 : 1 - Math.pow(falloff, n); }

	private static double clamp01(double v) { return Math.max(0, Math.min(1, v)); }
}
