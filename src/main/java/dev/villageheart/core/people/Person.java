package dev.villageheart.core.people;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One villager in the village's book (#132): the name it was last seen with, its two saved traits, how it came (and on which day), its
 * parents and children (recorded from the update on), its life story, and the day it was last seen (the book drops the longest unseen first
 * when it is full).
 */
public record Person(UUID id, String name, Traits traits, Origin origin, long firstDay, List<UUID> parents, List<UUID> children,
		LifeStory story, long lastSeen) {
	public static final int MAX_NAME = 32;
	public static final int MAX_CHILDREN = 16;

	public Person {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(traits, "traits");
		Objects.requireNonNull(origin, "origin");
		Objects.requireNonNull(story, "story");
		name = name == null ? "" : name.length() <= MAX_NAME ? name : name.substring(0, MAX_NAME);
		parents = List.copyOf(parents.size() <= 2 ? parents : parents.subList(0, 2));
		children = List.copyOf(children.size() <= MAX_CHILDREN ? children : children.subList(children.size() - MAX_CHILDREN, children.size()));
	}

	public Person withName(String n) { return n.equals(name) ? this : new Person(id, n, traits, origin, firstDay, parents, children, story, lastSeen); }

	public Person withLastSeen(long day) { return day == lastSeen ? this : new Person(id, name, traits, origin, firstDay, parents, children, story, day); }

	public Person withStory(LifeStory s) { return new Person(id, name, traits, origin, firstDay, parents, children, s, lastSeen); }

	public Person tell(StoryEntry e) { return withStory(story.add(e)); }

	public Person withChild(UUID child) {
		if (children.contains(child)) return this;
		List<UUID> next = new java.util.ArrayList<>(children);
		next.add(child);
		return new Person(id, name, traits, origin, firstDay, parents, next, story, lastSeen);
	}

	public boolean familyOf(UUID other) { return parents.contains(other) || children.contains(other); }
}
