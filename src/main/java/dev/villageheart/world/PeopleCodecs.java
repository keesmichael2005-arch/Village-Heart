package dev.villageheart.world;

import static dev.villageheart.world.VillageCodecs.UUID_STRING;
import static dev.villageheart.world.VillageCodecs.lenientList;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.people.Bond;
import dev.villageheart.core.people.LifeStory;
import dev.villageheart.core.people.Origin;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.Person;
import dev.villageheart.core.people.Remembered;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The saved book of people (#132), the flat optional key {@code people} of the village. Every part is lenient: an unreadable villager, bond
 * or story line is dropped with a warning, an unknown trait is rolled again from the id, and a broken book reads as empty (the village
 * never goes). Traits, origins and story kinds are saved as ordinals (append-only enums).
 */
public final class PeopleCodecs {
	private PeopleCodecs() {}

	private record RawEntry(int kind, long day, List<String> args) {}

	private static Codec<StoryEntry> rawEntry() {
		Codec<RawEntry> raw = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("kind").forGetter(RawEntry::kind),
				Codec.LONG.optionalFieldOf("day", 0L).forGetter(RawEntry::day),
				Codec.STRING.listOf().optionalFieldOf("args", List.of()).forGetter(RawEntry::args)
		).apply(i, RawEntry::new));
		return raw.flatXmap(r -> {
			StoryKind k = StoryKind.byOrdinal(r.kind());
			return k == null ? DataResult.error(() -> "unknown story kind " + r.kind()) : DataResult.success(new StoryEntry(k, r.day(), r.args()));
		}, e -> DataResult.success(new RawEntry(e.kind().ordinal(), e.day(), e.args())));
	}

	private record RawPerson(UUID id, String name, List<Integer> traits, int origin, long firstDay, List<UUID> parents, List<UUID> children,
			List<StoryEntry> story, long lastSeen) {}

	static final Codec<Person> PERSON = RecordCodecBuilder.<RawPerson>create(i -> i.group(
			UUID_STRING.fieldOf("id").forGetter(RawPerson::id),
			Codec.STRING.optionalFieldOf("name", "").forGetter(RawPerson::name),
			Codec.INT.listOf().optionalFieldOf("traits", List.of()).forGetter(RawPerson::traits),
			Codec.INT.optionalFieldOf("origin", 0).forGetter(RawPerson::origin),
			Codec.LONG.optionalFieldOf("first_day", 0L).forGetter(RawPerson::firstDay),
			lenientList(UUID_STRING).optionalFieldOf("parents", List.of()).forGetter(RawPerson::parents),
			lenientList(UUID_STRING).optionalFieldOf("children", List.of()).forGetter(RawPerson::children),
			lenientList(rawEntry()).optionalFieldOf("story", List.of()).forGetter(RawPerson::story),
			Codec.LONG.optionalFieldOf("last_seen", 0L).forGetter(RawPerson::lastSeen)
	).apply(i, RawPerson::new)).xmap(r -> new Person(r.id(), r.name(), traits(r.id(), r.traits()), Origin.byOrdinal(r.origin()), r.firstDay(),
			r.parents(), r.children(), new LifeStory(r.story()), r.lastSeen()),
			p -> new RawPerson(p.id(), p.name(), p.traits().list().stream().map(Trait::ordinal).toList(), p.origin().ordinal(), p.firstDay(),
					p.parents(), p.children(), p.story().entries(), p.lastSeen()));

	/** Saved traits, or the roll from the id when they are missing, unknown or contradict (a hand-edited or newer save). */
	private static Traits traits(UUID id, List<Integer> saved) {
		if (saved.size() == 2) {
			Trait a = Trait.byOrdinal(saved.get(0)), b = Trait.byOrdinal(saved.get(1));
			if (a != null && b != null && a != b && !Trait.contradict(a, b)) return Traits.of(a, b);
		}
		return Traits.roll(id);
	}

	private record RawBond(UUID a, UUID b, int tenths, long lastDay) {}

	static final Codec<Bond> BOND = RecordCodecBuilder.<RawBond>create(i -> i.group(
			UUID_STRING.fieldOf("a").forGetter(RawBond::a),
			UUID_STRING.fieldOf("b").forGetter(RawBond::b),
			Codec.INT.fieldOf("score").forGetter(RawBond::tenths),
			Codec.LONG.optionalFieldOf("last_day", 0L).forGetter(RawBond::lastDay)
	).apply(i, RawBond::new)).flatXmap(r -> {
		if (r.a().equals(r.b())) return DataResult.error(() -> "a bond with itself");
		Bond.Key k = Bond.key(r.a(), r.b());
		return DataResult.success(new Bond(k.a(), k.b(), r.tenths(), r.lastDay()));
	}, b -> DataResult.success(new RawBond(b.a(), b.b(), b.tenths(), b.lastDay())));

	static final Codec<Remembered> REMEMBERED = RecordCodecBuilder.create(i -> i.group(
			PERSON.fieldOf("person").forGetter(Remembered::person),
			Codec.STRING.optionalFieldOf("job", "").forGetter(Remembered::jobId),
			Codec.LONG.optionalFieldOf("died_day", 0L).forGetter(Remembered::diedDay),
			Codec.STRING.optionalFieldOf("cause", "").forGetter(Remembered::cause)
	).apply(i, Remembered::new));

	private record RawPeople(List<Person> living, List<Bond> bonds, List<Remembered> remembered, long since) {}

	/** The book: living sorted by id and bonds by pair, so a save is stable; the remembered newest first. */
	public static final Codec<People> PEOPLE = RecordCodecBuilder.<RawPeople>create(i -> i.group(
			lenientList(PERSON).optionalFieldOf("living", List.of()).forGetter(RawPeople::living),
			lenientList(BOND).optionalFieldOf("bonds", List.of()).forGetter(RawPeople::bonds),
			lenientList(REMEMBERED).optionalFieldOf("remembered", List.of()).forGetter(RawPeople::remembered),
			Codec.LONG.optionalFieldOf("since", People.NOT_STARTED).forGetter(RawPeople::since)
	).apply(i, RawPeople::new)).xmap(r -> People.of(r.living(), r.bonds(), r.remembered(), r.since()), p -> {
		List<Person> living = new ArrayList<>(p.living().values());
		living.sort(Comparator.comparing(Person::id));
		List<Bond> bonds = new ArrayList<>(p.bonds().values());
		bonds.sort(Comparator.comparing(Bond::a).thenComparing(Bond::b));
		return new RawPeople(living, bonds, p.remembered(), p.since());
	});
}
