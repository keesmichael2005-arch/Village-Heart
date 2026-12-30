package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecs.HEART_LOCATION;
import static dev.villageheart.world.VillageCodecs.UUID_STRING;
import static dev.villageheart.world.VillageCodecs.lenientList;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.job.WorkSpeed;
import dev.villageheart.core.mood.Home;
import dev.villageheart.core.mood.MoodBook;
import dev.villageheart.core.mood.MoodEvent;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodRecord;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everyone's mood (#133), the flat optional key {@code mood} of the world claim (beside {@code history}: the village's own two groups are
 * full). Raw facts only, never points. Lenient all the way down: an unreadable value reads as its default, an unreadable villager or event is
 * dropped, and a broken book reads as empty, so everyone starts in the middle again. Kinds and homes are saved by id.
 */
public final class MoodCodecs {
	private MoodCodecs() {}

	private static final Codec<MoodKind> EVENT_KIND = Codec.STRING.comapFlatMap(s -> MoodKind.byId(s).filter(MoodKind::event).map(DataResult::success)
			.orElseGet(() -> DataResult.error(() -> "not a mood event: " + s)), MoodKind::id);

	private static final Codec<Home> HOME = Codec.STRING.comapFlatMap(s -> Home.byId(s).map(DataResult::success)
			.orElseGet(() -> DataResult.error(() -> "not a home: " + s)), Home::id);

	private static final Codec<MoodEvent> EVENT = RecordCodecBuilder.create(i -> i.group(
			EVENT_KIND.fieldOf("kind").forGetter(MoodEvent::kind),
			Codec.LONG.fieldOf("day").forGetter(MoodEvent::day),
			Codec.STRING.lenientOptionalFieldOf("name", "").forGetter(MoodEvent::name)
	).apply(i, MoodEvent::new));

	private record Saved(UUID id, MoodRecord mood) {}

	private static final Codec<Saved> VILLAGER = RecordCodecBuilder.create(i -> i.group(
			UUID_STRING.fieldOf("id").forGetter(Saved::id),
			Codec.INT.lenientOptionalFieldOf("score", Balance.MOOD_START).forGetter(s -> s.mood().score()),
			Codec.STRING.listOf().listOf().lenientOptionalFieldOf("dinners", List.of()).forGetter(s -> s.mood().dinners()),
			HOME.lenientOptionalFieldOf("home", Home.UNKNOWN).forGetter(s -> s.mood().home()),
			HEART_LOCATION.lenientOptionalFieldOf("house").forGetter(s -> s.mood().house()),
			Codec.LONG.lenientOptionalFieldOf("tavern_day", WorkSpeed.NEVER_AT_TAVERN).forGetter(s -> s.mood().tavernDay()),
			lenientList(EVENT).lenientOptionalFieldOf("events", List.of()).forGetter(s -> s.mood().events()),
			Codec.LONG.lenientOptionalFieldOf("day", MoodRecord.NEVER).forGetter(s -> s.mood().day())
	).apply(i, (id, score, dinners, home, house, tavern, events, day) -> new Saved(id, new MoodRecord(score, dinners, home, house, tavern, events, day))));

	/** The villagers sorted by id, so a save is stable. */
	public static final Codec<MoodBook> MOOD = lenientList(VILLAGER).fieldOf("villagers").codec().xmap(l -> {
		Map<UUID, MoodRecord> all = new HashMap<>();
		for (Saved s : l) all.putIfAbsent(s.id(), s.mood());
		return new MoodBook(all);
	}, b -> b.villagers().entrySet().stream().sorted(Map.Entry.comparingByKey()).map(e -> new Saved(e.getKey(), e.getValue())).toList());
}
