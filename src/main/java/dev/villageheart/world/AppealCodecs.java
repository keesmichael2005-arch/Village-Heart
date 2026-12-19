package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecs.HEART_LOCATION;
import static dev.villageheart.world.VillageCodecs.lenientList;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.appeal.OutdoorFacts;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The village's appeal (#134), the flat optional key {@code appeal} of the village: each scored House's facts by its marker and the outdoor
 * facts of the last dawn survey. The scores are not saved: they are worked out from the facts. Lenient: an unreadable House is dropped (it is
 * scored again at its next check), a broken value reads as not scored, and a village never scored writes no key.
 */
public final class AppealCodecs {
	private AppealCodecs() {}

	private record SavedHouse(HeartLocation marker, HouseFacts facts) {}

	private static final Codec<SavedHouse> HOUSE = RecordCodecBuilder.create(i -> i.group(
			HEART_LOCATION.fieldOf("marker").forGetter(SavedHouse::marker),
			Codec.INT.optionalFieldOf("floor", 0).forGetter(h -> h.facts().floor()),
			Codec.INT.optionalFieldOf("lit", 0).forGetter(h -> h.facts().litFloor()),
			Codec.INT.optionalFieldOf("beds", 0).forGetter(h -> h.facts().beds()),
			Codec.INT.optionalFieldOf("decor", 0).forGetter(h -> h.facts().decor()),
			Codec.INT.optionalFieldOf("windows", 0).forGetter(h -> h.facts().windows())
	).apply(i, (marker, floor, lit, beds, decor, windows) -> new SavedHouse(marker, new HouseFacts(floor, lit, beds, decor, windows))));

	static final Codec<OutdoorFacts> OUTDOOR = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("buildings", 0).forGetter(OutdoorFacts::buildings),
			Codec.INT.optionalFieldOf("linked", 0).forGetter(OutdoorFacts::linked),
			Codec.INT.optionalFieldOf("road", 0).forGetter(OutdoorFacts::roadCells),
			Codec.INT.optionalFieldOf("lit_road", 0).forGetter(OutdoorFacts::litRoadCells),
			Codec.INT.optionalFieldOf("ground", 0).forGetter(OutdoorFacts::groundCells),
			Codec.INT.optionalFieldOf("lit_ground", 0).forGetter(OutdoorFacts::litGroundCells),
			Codec.INT.optionalFieldOf("greenery", 0).forGetter(OutdoorFacts::greenery)
	).apply(i, OutdoorFacts::new));

	private record RawBook(List<SavedHouse> houses, Optional<OutdoorFacts> outdoor) {}

	public static final Codec<AppealBook> APPEAL = RecordCodecBuilder.<RawBook>create(i -> i.group(
			lenientList(HOUSE).optionalFieldOf("houses", List.of()).forGetter(RawBook::houses),
			OUTDOOR.lenientOptionalFieldOf("outdoor").forGetter(RawBook::outdoor)
	).apply(i, RawBook::new)).xmap(r -> {
		Map<HeartLocation, HouseFacts> houses = new LinkedHashMap<>();
		for (SavedHouse h : r.houses()) houses.putIfAbsent(h.marker(), h.facts());
		return new AppealBook(houses, r.outdoor().orElse(null));
	}, b -> new RawBook(b.sortedHouses().stream().map(m -> new SavedHouse(m, b.houses().get(m))).toList(), Optional.ofNullable(b.outdoor())));
}
