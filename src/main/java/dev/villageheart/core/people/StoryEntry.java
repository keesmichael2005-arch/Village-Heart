package dev.villageheart.core.people;

import java.util.List;
import java.util.Objects;

/** One line of a life story (#132): what, on which day (day 1 is the first day), and up to two short args (names, a job id, a count). */
public record StoryEntry(StoryKind kind, long day, List<String> args) {
	public static final int MAX_ARGS = 2;
	public static final int MAX_ARG = 32;

	public StoryEntry {
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(args, "args");
		List<String> cut = new java.util.ArrayList<>();
		for (String a : args) {
			if (cut.size() == MAX_ARGS) break;
			String s = a == null ? "" : a;
			cut.add(s.length() <= MAX_ARG ? s : s.substring(0, MAX_ARG));
		}
		args = List.copyOf(cut);
	}

	public static StoryEntry of(StoryKind kind, long day, String... args) { return new StoryEntry(kind, day, List.of(args)); }
}
