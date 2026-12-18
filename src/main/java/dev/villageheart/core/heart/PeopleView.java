package dev.villageheart.core.heart;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The Population tab's lists (#132): every villager of the village (sorted by name) and the remembered dead (newest first). Each worker's
 * row also carries its team effect, which the Villagers tab shows. Only in the snapshot of a viewer who may see the details.
 */
public record PeopleView(List<PersonRow> living, int moreLiving, List<PersonRow> remembered) {
	public static final PeopleView EMPTY = new PeopleView(List.of(), 0, List.of());

	public PeopleView {
		Objects.requireNonNull(living, "living");
		Objects.requireNonNull(remembered, "remembered");
		living = List.copyOf(living.size() <= HeartLimits.MAX_PEOPLE ? living : living.subList(0, HeartLimits.MAX_PEOPLE));
		remembered = List.copyOf(remembered.size() <= HeartLimits.MAX_REMEMBERED ? remembered : remembered.subList(0, HeartLimits.MAX_REMEMBERED));
		moreLiving = Math.max(0, moreLiving);
	}

	public Optional<PersonRow> row(UUID id) {
		for (PersonRow r : living) if (r.id().equals(id)) return Optional.of(r);
		return Optional.empty();
	}

	/**
	 * One villager in a list. {@code kind}: {@link #UNEMPLOYED}, {@link #BABY}, {@link #NITWIT}, {@link #WORKER} or {@link #DEAD}.
	 * {@code traitA}/{@code traitB} are trait ordinals (-1 for none). {@code team} is the team effect in percent (workers), {@code mates} the
	 * coworkers behind it. {@code day} is the day it died (the remembered), else 0.
	 */
	public record PersonRow(UUID id, String name, String jobId, int level, int kind, int traitA, int traitB, int team, List<MateRow> mates, int day) {
		public static final int UNEMPLOYED = 0, BABY = 1, NITWIT = 2, WORKER = 3, DEAD = 4;

		public PersonRow {
			Objects.requireNonNull(id, "id");
			name = HeartLimits.cut(Objects.requireNonNull(name, "name"), HeartLimits.MAX_NAME);
			jobId = HeartLimits.cut(Objects.requireNonNull(jobId, "jobId"), HeartLimits.MAX_ID);
			Objects.requireNonNull(mates, "mates");
			mates = List.copyOf(mates.size() <= HeartLimits.MAX_MATES ? mates : mates.subList(0, HeartLimits.MAX_MATES));
		}
	}

	/** A coworker liked or disliked, with the score (+42, -35). */
	public record MateRow(String name, int score) {
		public MateRow { name = HeartLimits.cut(Objects.requireNonNull(name, "name"), HeartLimits.MAX_NAME); }
	}
}
