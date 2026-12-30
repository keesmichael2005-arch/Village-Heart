package dev.villageheart.core.mood;

import java.util.List;
import java.util.Objects;

/**
 * One line of "why" (#133): what it is, its points (never 0) and what the line names. The args by kind:
 * <ul>
 * <li>{@code NICE_HOUSE}, {@code POOR_HOUSE}: the House's appeal
 * <li>{@code VARIED_FOOD}: how many different foods
 * <li>{@code MISSED_DINNER}: how many in a row ("2" means two or more)
 * <li>{@code FRIENDS}, {@code DISLIKED_COWORKERS}: the names of those that count, strongest first
 * <li>{@code NEW_BABY}, {@code FRIEND_DIED}, {@code FAMILY_DIED}: the name of the baby or the dead
 * <li>the others: none
 * </ul>
 */
public record MoodReason(MoodKind kind, int points, List<String> args) {
	public MoodReason {
		Objects.requireNonNull(kind, "kind");
		args = List.copyOf(args);
	}
}
