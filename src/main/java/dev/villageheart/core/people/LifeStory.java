package dev.villageheart.core.people;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A villager's life story (#132), newest first. At most {@link Balance#STORY_MAX} entries: the oldest go first, but "born" and "was here
 * when the Heart was placed" always stay.
 */
public record LifeStory(List<StoryEntry> entries) {
	public static final LifeStory EMPTY = new LifeStory(List.of());

	public LifeStory {
		Objects.requireNonNull(entries, "entries");
		entries = trim(new ArrayList<>(entries));
	}

	/** The story with {@code e} as its newest entry. */
	public LifeStory add(StoryEntry e) {
		Objects.requireNonNull(e, "entry");
		List<StoryEntry> next = new ArrayList<>(entries.size() + 1);
		next.add(e);
		next.addAll(entries);
		return new LifeStory(next);
	}

	public boolean has(StoryKind kind) {
		for (StoryEntry e : entries) if (e.kind() == kind) return true;
		return false;
	}

	public int size() { return entries.size(); }

	private static List<StoryEntry> trim(List<StoryEntry> list) {
		// drop the oldest entry that is not kept until it fits; if only kept entries are left, the oldest of those goes
		for (int i = list.size() - 1; list.size() > Balance.STORY_MAX && i >= 0; i--) {
			if (!list.get(i).kind().kept()) list.remove(i);
		}
		while (list.size() > Balance.STORY_MAX) list.remove(list.size() - 1);
		return List.copyOf(list);
	}
}
