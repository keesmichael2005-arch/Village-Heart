package dev.villageheart.core.mood;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.job.WorkSpeed;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/**
 * What is saved of one villager's mood (#133): the score, and the raw facts nothing else in the save knows. Never points: they are worked
 * out from the facts ({@link MoodRules}), so a new number in {@link Balance} applies at once. Friends, coworkers, pay and the House's appeal
 * are read from the village itself.
 *
 * @param dinners   the food ids of its last dinners in the village, newest first; an empty one was missed. Dinners, not days: a villager away
 *                  with the caravan keeps what it ate before it left
 * @param home      where it slept when last seen at a dawn
 * @param house     the marker of its House when {@code home} is {@link Home#HOUSE}
 * @param tavernDay the day index it last ate at the Tavern, {@link WorkSpeed#NEVER_AT_TAVERN} for never
 * @param events    what happened to it lately
 * @param day       the day index of the last dawn it was seen at, {@link #NEVER} before the first
 */
public record MoodRecord(int score, List<List<String>> dinners, Home home, Optional<HeartLocation> house, long tavernDay, List<MoodEvent> events,
		long day) {
	public static final long NEVER = Long.MIN_VALUE;
	/** A villager nothing is known about yet. */
	public static final MoodRecord NEW = new MoodRecord(Balance.MOOD_START, List.of(), Home.UNKNOWN, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN,
			List.of(), NEVER);

	public MoodRecord {
		Objects.requireNonNull(home, "home");
		Objects.requireNonNull(house, "house");
		score = Math.max(0, Math.min(Balance.MOOD_MAX, score));
		dinners = dinners.stream().limit(Balance.MOOD_FOOD_DINNERS).map(d -> List.copyOf(new TreeSet<>(d))).toList();
		events = List.copyOf(events);
	}

	public MoodRecord withScore(int s) { return new MoodRecord(s, dinners, home, house, tavernDay, events, day); }

	/** After a dinner of these food ids; none for a missed one. */
	public MoodRecord ate(List<String> foods) {
		List<List<String>> next = new ArrayList<>();
		next.add(foods);
		next.addAll(dinners);
		return new MoodRecord(score, next, home, house, tavernDay, events, day);
	}

	public MoodRecord with(MoodEvent e) {
		List<MoodEvent> next = new ArrayList<>(events);
		next.add(e);
		return new MoodRecord(score, dinners, home, house, tavernDay, next, day);
	}

	/** Seen at the dawn of {@code dawn}: where it sleeps and when it was at the Tavern; what has faded away is forgotten. */
	public MoodRecord seen(Seen s, long dawn) {
		boolean known = s.home() != Home.UNKNOWN;
		return new MoodRecord(score, dinners, known ? s.home() : home, known ? s.house() : house, s.tavernDay(),
				events.stream().filter(e -> !MoodRules.over(e, dawn)).toList(), dawn);
	}

	/** What a dawn reads from the villager itself. A {@link Home#UNKNOWN} home (its House is not scanned yet) keeps the one known before. */
	public record Seen(Home home, Optional<HeartLocation> house, long tavernDay) {}
}
