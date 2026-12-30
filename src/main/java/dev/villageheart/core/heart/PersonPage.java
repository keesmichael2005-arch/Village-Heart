package dev.villageheart.core.heart;

import dev.villageheart.core.heart.PeopleView.MateRow;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * One villager's page on the Population tab (#132), sent when the page is opened (so the snapshot stays small). {@code kind} as
 * {@link PeopleView.PersonRow}; {@code days} in the village; {@code origin} an {@code Origin} ordinal (who has no family: lived here before
 * the Heart, arrived, was here at the founding). {@code friends} start with the best friend. {@code placesJob} and {@code places} are the
 * buildings of that job with a free slot (for hiring or moving), each with how the villager would get on there. {@code mood} (#133) is empty
 * only for the remembered.
 */
public record PersonPage(UUID id, String name, String jobId, int level, int kind, int days, int traitA, int traitB, int origin,
		List<LinkRow> family, List<LinkRow> friends, List<LinkRow> dislikes, List<StoryLine> story, String placesJob, List<PlaceRow> places,
		Optional<MoodView> mood) {
	/** Without the mood (the shape before #133). */
	public PersonPage(UUID id, String name, String jobId, int level, int kind, int days, int traitA, int traitB, int origin,
			List<LinkRow> family, List<LinkRow> friends, List<LinkRow> dislikes, List<StoryLine> story, String placesJob, List<PlaceRow> places) {
		this(id, name, jobId, level, kind, days, traitA, traitB, origin, family, friends, dislikes, story, placesJob, places, Optional.empty());
	}

	public PersonPage {
		Objects.requireNonNull(mood, "mood");
		Objects.requireNonNull(id, "id");
		name = HeartLimits.cut(Objects.requireNonNull(name, "name"), HeartLimits.MAX_NAME);
		jobId = HeartLimits.cut(Objects.requireNonNull(jobId, "jobId"), HeartLimits.MAX_ID);
		placesJob = HeartLimits.cut(Objects.requireNonNull(placesJob, "placesJob"), HeartLimits.MAX_ID);
		family = cap(family, HeartLimits.MAX_FAMILY);
		friends = cap(friends, HeartLimits.MAX_LINKS);
		dislikes = cap(dislikes, HeartLimits.MAX_LINKS);
		story = cap(story, HeartLimits.MAX_STORY);
		places = cap(places, HeartLimits.MAX_PLACES);
	}

	/** With this mood. The dead have none. */
	public PersonPage withMood(MoodView m) {
		return kind == PeopleView.PersonRow.DEAD ? this : new PersonPage(id, name, jobId, level, kind, days, traitA, traitB, origin, family, friends,
				dislikes, story, placesJob, places, Optional.of(m));
	}

	private static <T> List<T> cap(List<T> in, int max) {
		Objects.requireNonNull(in);
		return List.copyOf(in.size() <= max ? in : in.subList(0, max));
	}

	/** A family member, friend or dislike. {@code relation}: {@link #PARENT}, {@link #CHILD}, {@link #BEST}, {@link #FRIEND}, {@link #DISLIKE}. */
	public record LinkRow(UUID id, String name, int relation, int score, boolean dead) {
		public static final int PARENT = 0, CHILD = 1, BEST = 2, FRIEND = 3, DISLIKE = 4;

		public LinkRow {
			Objects.requireNonNull(id, "id");
			name = HeartLimits.cut(Objects.requireNonNull(name, "name"), HeartLimits.MAX_NAME);
		}
	}

	/** One life-story line: a {@code StoryKind} ordinal, the day, its args. */
	public record StoryLine(int kind, int day, List<String> args) {
		public StoryLine {
			Objects.requireNonNull(args, "args");
			List<String> cut = new java.util.ArrayList<>();
			for (String a : args) if (cut.size() < HeartLimits.MAX_TEXT_ARGS) cut.add(HeartLimits.cut(a, HeartLimits.MAX_NAME));
			args = List.copyOf(cut);
		}
	}

	/** A building the villager could work in: its marker, type, free slots and the team effect there. */
	public record PlaceRow(int x, int y, int z, String typeId, int free, int team, List<MateRow> mates) {
		public PlaceRow {
			typeId = HeartLimits.cut(Objects.requireNonNull(typeId, "typeId"), HeartLimits.MAX_ID);
			Objects.requireNonNull(mates, "mates");
			mates = List.copyOf(mates.size() <= HeartLimits.MAX_MATES ? mates : mates.subList(0, HeartLimits.MAX_MATES));
		}
	}
}
