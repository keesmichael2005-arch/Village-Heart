package dev.villageheart.core.mood;

import dev.villageheart.core.people.Traits;
import java.util.List;
import java.util.OptionalInt;

/**
 * Everything that decides one villager's mood target (#133): its record and what the village knows about it.
 *
 * @param houseAppeal its House's appeal, empty without a House or when the House is not scored yet
 * @param friends     the names of its friends, best first
 * @param disliked    the names of the coworkers in its building it dislikes, strongest first
 * @param unpaid      it is on strike for its wage
 */
public record MoodFacts(Traits traits, MoodRecord record, OptionalInt houseAppeal, List<String> friends, List<String> disliked, boolean unpaid) {
	public MoodFacts {
		friends = List.copyOf(friends);
		disliked = List.copyOf(disliked);
	}
}
