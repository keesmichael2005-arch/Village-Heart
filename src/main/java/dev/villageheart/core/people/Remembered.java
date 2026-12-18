package dev.villageheart.core.people;

import java.util.Objects;

/** A villager who died (#132): its book entry with the life story, its last job ("" for none), the day and the cause id. */
public record Remembered(Person person, String jobId, long diedDay, String cause) {
	public Remembered {
		Objects.requireNonNull(person, "person");
		jobId = jobId == null ? "" : jobId;
		cause = cause == null ? "" : cause;
	}
}
