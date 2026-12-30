package dev.villageheart.core.mood;

import dev.villageheart.core.people.People;
import dev.villageheart.core.people.RelationRules;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Everyone's mood as saved (#133), the claim's flat optional key {@code mood}: a record per villager. One without a record starts in the
 * middle ({@link MoodRecord#NEW}). To read a mood with its reasons, use {@link MoodVillage}. Immutable.
 */
public record MoodBook(Map<UUID, MoodRecord> villagers) {
	public static final MoodBook EMPTY = new MoodBook(Map.of());

	public MoodBook {
		Objects.requireNonNull(villagers, "villagers");
		villagers = Map.copyOf(villagers);
	}

	public boolean isEmpty() { return villagers.isEmpty(); }

	public MoodRecord of(UUID id) { return villagers.getOrDefault(id, MoodRecord.NEW); }

	public MoodBook with(UUID id, MoodRecord r) { return changed(List.of(id), x -> r); }

	private MoodBook changed(Collection<UUID> ids, UnaryOperator<MoodRecord> f) {
		if (ids.isEmpty()) return this;
		Map<UUID, MoodRecord> next = new HashMap<>(villagers);
		for (UUID id : ids) next.put(id, f.apply(of(id)));
		return new MoodBook(next);
	}

	/** A dinner was served: the food ids each villager ate, none for one that went without. */
	public MoodBook dinner(Map<UUID, List<String>> eaten) {
		Map<UUID, MoodRecord> next = new HashMap<>(villagers);
		eaten.forEach((id, foods) -> next.put(id, of(id).ate(foods)));
		return new MoodBook(next);
	}

	/** The village won a raid on day index {@code day}; {@code here} are the villagers that lived through it. */
	public MoodBook raidWon(Collection<UUID> here, long day) { return changed(here, r -> r.with(new MoodEvent(MoodKind.RAID_WON, day, ""))); }

	public MoodBook born(String baby, Collection<UUID> parents, long day) {
		return changed(parents, r -> r.with(new MoodEvent(MoodKind.NEW_BABY, day, baby)));
	}

	/**
	 * A villager died: its family grieves, and so do its friends that are not family. {@code before} is the book of people while it still lived
	 * (its bonds go with it); a death reported twice changes nothing the second time.
	 */
	public MoodBook died(People before, UUID dead, long day) {
		if (before.person(dead).isEmpty()) return this;
		String name = before.nameOf(dead);
		Map<UUID, MoodRecord> next = new HashMap<>(villagers);
		next.remove(dead);
		for (UUID other : before.living().keySet()) {
			if (other.equals(dead)) continue;
			boolean family = before.family(dead, other);
			if (!family && !RelationRules.friend(before.score(dead, other))) continue;
			next.put(other, of(other).with(new MoodEvent(family ? MoodKind.FAMILY_DIED : MoodKind.FRIEND_DIED, day, name)));
		}
		return new MoodBook(next);
	}
}
