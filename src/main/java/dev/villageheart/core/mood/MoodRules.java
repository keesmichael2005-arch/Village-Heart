package dev.villageheart.core.mood;

import dev.villageheart.core.Balance;
import dev.villageheart.core.food.FoodRules;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Mood (#133, docs/plans/mood.md, DESIGN "Mood"): the reasons a villager's facts give, the target they add up to, and the step toward it each
 * dawn. Pure; every number is in {@link Balance}.
 */
public final class MoodRules {
	private MoodRules() {}

	/** Everything that makes this villager happier or unhappier now, the most points first (ties in {@link MoodKind} order). None has 0 points. */
	public static List<MoodReason> reasons(MoodFacts f) {
		List<MoodReason> out = new ArrayList<>();
		food(f, out);
		home(f, out);
		MoodRecord r = f.record();
		if (r.day() != MoodRecord.NEVER && r.tavernDay() == r.day() - 1) add(out, MoodKind.TAVERN, tavern(f.traits()));
		crowd(out, MoodKind.FRIENDS, Balance.MOOD_FRIEND, Balance.MOOD_FRIENDS_MAX, f.friends());
		crowd(out, MoodKind.DISLIKED_COWORKERS, Balance.MOOD_DISLIKED, Balance.MOOD_DISLIKED_MAX, f.disliked());
		if (f.unpaid()) add(out, MoodKind.UNPAID, Balance.MOOD_UNPAID);
		for (MoodEvent e : r.events()) {
			if (e.name().isEmpty()) add(out, e.kind(), points(e, r.day()));
			else add(out, e.kind(), points(e, r.day()), e.name());
		}
		out.sort(Comparator.comparingInt((MoodReason m) -> -Math.abs(m.points())).thenComparing(MoodReason::kind));
		return List.copyOf(out);
	}

	private static void add(List<MoodReason> out, MoodKind kind, int points, String... args) {
		if (points != 0) out.add(new MoodReason(kind, points, List.of(args)));
	}

	private static void food(MoodFacts f, List<MoodReason> out) {
		List<List<String>> dinners = f.record().dinners();
		if (dinners.isEmpty()) return;
		int times = f.traits().has(Trait.GLUTTON) ? Balance.MOOD_TRAIT_DOUBLE : 1;
		int missed = 0;
		while (missed < dinners.size() && dinners.get(missed).isEmpty()) missed++;
		if (missed == 1) add(out, MoodKind.MISSED_DINNER, times * Balance.MOOD_MISSED_ONE, "1");
		else if (missed > 1) add(out, MoodKind.MISSED_DINNER, times * Balance.MOOD_MISSED_MORE, "2");
		else if (dinners.get(0).stream().noneMatch(FoodRules::isRaw)) add(out, MoodKind.COOKED_DINNER, times * Balance.MOOD_COOKED_DINNER);
		Set<String> foods = new TreeSet<>();
		for (List<String> d : dinners) foods.addAll(d);
		if (foods.size() >= Balance.MOOD_VARIED_FOODS) add(out, MoodKind.VARIED_FOOD, times * Balance.MOOD_VARIED_FOOD, Integer.toString(foods.size()));
	}

	private static void home(MoodFacts f, List<MoodReason> out) {
		if (f.record().home() == Home.NONE) add(out, MoodKind.NO_HOME, Balance.MOOD_NO_HOME);
		if (f.houseAppeal().isEmpty()) return;
		int appeal = f.houseAppeal().getAsInt(), points = housePoints(appeal);
		if (f.traits().has(Trait.HOMEBODY)) points *= Balance.MOOD_TRAIT_DOUBLE;
		add(out, points > 0 ? MoodKind.NICE_HOUSE : MoodKind.POOR_HOUSE, points, Integer.toString(appeal));
	}

	/** Linear from 0 at the neutral appeal to the best at 100 and the worst at 0, in whole points. */
	private static int housePoints(int appeal) {
		int over = appeal - Balance.MOOD_HOUSE_NEUTRAL;
		return over >= 0 ? whole(Balance.MOOD_HOUSE_BEST * (double) over / (100 - Balance.MOOD_HOUSE_NEUTRAL))
				: whole(Balance.MOOD_HOUSE_WORST * (double) -over / Balance.MOOD_HOUSE_NEUTRAL);
	}

	private static int tavern(Traits t) {
		if (t.has(Trait.SOCIAL)) return Balance.MOOD_TAVERN_SOCIAL;
		return t.has(Trait.HOMEBODY) ? Balance.MOOD_TAVERN_HOMEBODY : Balance.MOOD_TAVERN;
	}

	private static void crowd(List<MoodReason> out, MoodKind kind, int each, int max, List<String> names) {
		List<String> counted = names.size() <= max ? names : names.subList(0, max);
		add(out, kind, each * counted.size(), counted.toArray(String[]::new));
	}

	/**
	 * What an event still counts at {@code day}, the last dawn: all of it until the first dawn after it, and one part in its number of days
	 * less at each dawn after that, so 0 that many dawns later.
	 */
	public static int points(MoodEvent e, long day) {
		long left = days(e.kind()) - dawnsPast(e, day);
		return left <= 0 ? 0 : whole(full(e.kind()) * (double) left / days(e.kind()));
	}

	/** True when the event has faded away, or lies in the future because the clock was turned back: a dawn forgets it. */
	public static boolean over(MoodEvent e, long day) { return e.day() > day || dawnsPast(e, day) >= days(e.kind()); }

	/** Dawns since the first one after the event. */
	private static long dawnsPast(MoodEvent e, long day) { return day <= e.day() ? 0 : day - e.day() - 1; }

	private static int full(MoodKind k) {
		return switch (k) {
			case RAID_WON -> Balance.MOOD_RAID_WON;
			case NEW_BABY -> Balance.MOOD_NEW_BABY;
			case FRIEND_DIED -> Balance.MOOD_FRIEND_DIED;
			case FAMILY_DIED -> Balance.MOOD_FAMILY_DIED;
			default -> throw new IllegalArgumentException("not an event: " + k);
		};
	}

	private static int days(MoodKind k) {
		return switch (k) {
			case RAID_WON -> Balance.MOOD_RAID_WON_DAYS;
			case NEW_BABY -> Balance.MOOD_NEW_BABY_DAYS;
			case FRIEND_DIED -> Balance.MOOD_FRIEND_DIED_DAYS;
			case FAMILY_DIED -> Balance.MOOD_FAMILY_DIED_DAYS;
			default -> throw new IllegalArgumentException("not an event: " + k);
		};
	}

	/** Rounded half away from zero, so a plus and a minus of the same size round alike. */
	private static int whole(double v) { return (int) (Math.signum(v) * Math.round(Math.abs(v))); }

	/** The mood these reasons lead to. */
	public static int target(List<MoodReason> reasons) {
		int sum = Balance.MOOD_START;
		for (MoodReason r : reasons) sum += r.points();
		return Math.max(0, Math.min(Balance.MOOD_MAX, sum));
	}

	/** One dawn: a third of the way to the target (rounded), at least a point while it is not there, never past it. */
	public static int step(int score, int target) {
		int way = Math.abs(target - score);
		if (way == 0) return score;
		int move = Math.max(1, whole(way / (double) Balance.MOOD_STEP_PART));
		return target > score ? score + move : score - move;
	}

	/**
	 * The average of these moods, rounded, and the reason with a minus that the most of these villagers have; a tie goes to the one that costs
	 * them the most points together, then to {@link MoodKind} order.
	 */
	public static VillageMood village(Collection<Mood> all) {
		if (all.isEmpty()) return new VillageMood(OptionalInt.empty(), Optional.empty());
		long sum = 0;
		Map<MoodKind, int[]> minus = new TreeMap<>(); // {villagers, points}
		for (Mood m : all) {
			sum += m.score();
			Set<MoodKind> counted = EnumSet.noneOf(MoodKind.class);
			for (MoodReason r : m.reasons()) {
				if (r.points() >= 0) continue;
				int[] n = minus.computeIfAbsent(r.kind(), k -> new int[2]);
				if (counted.add(r.kind())) n[0]++;
				n[1] += r.points();
			}
		}
		VillageMood.Complaint top = null;
		int cost = 0;
		for (Map.Entry<MoodKind, int[]> e : minus.entrySet()) {
			int[] n = e.getValue();
			if (top == null || n[0] > top.villagers() || n[0] == top.villagers() && n[1] < cost) {
				top = new VillageMood.Complaint(e.getKey(), n[0]);
				cost = n[1];
			}
		}
		return new VillageMood(OptionalInt.of((int) Math.round(sum / (double) all.size())), Optional.ofNullable(top));
	}
}
