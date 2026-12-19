package dev.villageheart.core.appeal;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.jetbrains.annotations.Nullable;

/**
 * The village's appeal as last measured (#134), saved on the village (key {@code appeal}): the facts of each valid House by its marker,
 * and the outdoor facts of the last dawn survey. The scores are worked out from the facts ({@link AppealRules}) whenever they are shown,
 * so a change of a number in {@link dev.villageheart.core.Balance} applies at once. A House with no entry is not scored yet (an old save,
 * or a House not checked since); an invalid House has none.
 *
 * @param outdoor null until the first dawn survey
 */
public record AppealBook(Map<HeartLocation, HouseFacts> houses, @Nullable OutdoorFacts outdoor) {
	public static final AppealBook EMPTY = new AppealBook(Map.of(), null);

	public AppealBook {
		Objects.requireNonNull(houses, "houses");
		houses = Map.copyOf(houses);
	}

	public Optional<HouseFacts> house(HeartLocation marker) { return Optional.ofNullable(houses.get(marker)); }

	public Optional<HouseScore> houseScore(HeartLocation marker) { return house(marker).map(AppealRules::house); }

	public Optional<OutdoorScore> outdoorScore() { return Optional.ofNullable(outdoor).map(AppealRules::outdoor); }

	public AppealBook withHouse(HeartLocation marker, HouseFacts facts) {
		Objects.requireNonNull(marker, "marker");
		Objects.requireNonNull(facts, "facts");
		if (facts.equals(houses.get(marker))) return this;
		Map<HeartLocation, HouseFacts> next = new HashMap<>(houses);
		next.put(marker, facts);
		return new AppealBook(next, outdoor);
	}

	public AppealBook withoutHouse(HeartLocation marker) {
		if (!houses.containsKey(marker)) return this;
		Map<HeartLocation, HouseFacts> next = new HashMap<>(houses);
		next.remove(marker);
		return new AppealBook(next, outdoor);
	}

	public AppealBook withOutdoor(OutdoorFacts facts) {
		Objects.requireNonNull(facts, "facts");
		return facts.equals(outdoor) ? this : new AppealBook(houses, facts);
	}

	/** The scored Houses' average score (their totals), or 0 when none is scored: no valid House gives the Houses part 0. */
	public double housesAverage() {
		if (houses.isEmpty()) return 0;
		double sum = 0;
		for (HouseFacts f : houses.values()) sum += AppealRules.house(f).total();
		return sum / houses.size();
	}

	/** The village's score, or empty until the outdoors has been surveyed once (at a dawn). */
	public OptionalInt village() {
		if (outdoor == null) return OptionalInt.empty();
		return OptionalInt.of(AppealRules.village(housesAverage(), AppealRules.outdoor(outdoor).value()));
	}

	/** The scored Houses' markers in the village's location order (the saved order). */
	public List<HeartLocation> sortedHouses() {
		List<HeartLocation> out = new ArrayList<>(houses.keySet());
		out.sort(VillageState.locationOrder());
		return out;
	}
}
