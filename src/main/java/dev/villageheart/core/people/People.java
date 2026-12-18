package dev.villageheart.core.people;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The village's book of people (#132, DESIGN "People"): every villager the mod has seen in the claim with its traits, family and life
 * story; how each pair gets on (sparse: pairs at 0 are not stored, family always is); and the last {@link Balance#REMEMBERED_MAX} dead.
 * {@code since} is the day the book was started ({@link #NOT_STARTED} on an old save until the first census): villagers seen on that day
 * lived here before, later ones arrived. Saved under the flat optional key {@code people}.
 */
public record People(Map<UUID, Person> living, Map<Bond.Key, Bond> bonds, List<Remembered> remembered, long since) {
	public static final long NOT_STARTED = Long.MIN_VALUE;
	public static final People EMPTY = new People(Map.of(), Map.of(), List.of(), NOT_STARTED);

	public People {
		Objects.requireNonNull(living, "living");
		Objects.requireNonNull(bonds, "bonds");
		Objects.requireNonNull(remembered, "remembered");
		living = Map.copyOf(living);
		bonds = Map.copyOf(bonds);
		remembered = List.copyOf(remembered.size() <= Balance.REMEMBERED_MAX ? remembered
				: remembered.subList(0, Balance.REMEMBERED_MAX));
	}

	/** One coworker as the team effect sees it: liked ({@code score >= 30}) or disliked ({@code <= -30}). */
	public record Mate(UUID id, String name, int score) {}

	/** A worker's team effect in one building: the percent change of its work speed and the coworkers it likes or dislikes (strongest first). */
	public record Team(int percent, double factor, List<Mate> mates) {
		public static final Team NONE = new Team(0, 1.0, List.of());
	}

	public boolean started() { return since != NOT_STARTED; }

	public People start(long day) { return started() ? this : new People(living, bonds, remembered, day); }

	public Optional<Person> person(UUID id) { return Optional.ofNullable(living.get(id)); }

	/** The saved traits, or the roll for a villager the book has not seen yet. */
	public Traits traits(UUID id) {
		Person p = living.get(id);
		return p != null ? p.traits() : Traits.roll(id);
	}

	public Optional<Remembered> remembered(UUID id) {
		for (Remembered r : remembered) if (r.person().id().equals(id)) return Optional.of(r);
		return Optional.empty();
	}

	/** The name of a living or remembered villager, "" when the book does not know it. */
	public String nameOf(UUID id) {
		Person p = living.get(id);
		if (p != null) return p.name();
		return remembered(id).map(r -> r.person().name()).orElse("");
	}

	// ---- seeing, birth, death, story

	/**
	 * A villager seen in the claim on {@code day}: a new one is added with its rolled traits (was here when the Heart was placed when
	 * {@code founding}, lived here before when the book starts that day, else arrived); a known one gets its name and the day.
	 */
	public People see(UUID id, String name, long day, boolean founding) {
		Person p = living.get(id);
		if (p != null) {
			Person next = p.withName(name).withLastSeen(day);
			return next == p ? this : with(next);
		}
		if (remembered(id).isPresent()) return this; // the dead do not come back
		Origin origin = founding ? Origin.FOUNDING : !started() || day <= since ? Origin.BEFORE : Origin.ARRIVED;
		LifeStory story = switch (origin) {
			case FOUNDING -> LifeStory.EMPTY.add(StoryEntry.of(StoryKind.FOUNDING, day));
			case ARRIVED -> LifeStory.EMPTY.add(StoryEntry.of(StoryKind.ARRIVED, day));
			default -> LifeStory.EMPTY;
		};
		return with(new Person(id, name, Traits.roll(id), origin, day, List.of(), List.of(), story, day));
	}

	/** A baby born on {@code day} to these parents: it starts at +{@link Balance#RELATION_FAMILY_START} with each, and each parent's story gets the child. */
	public People born(UUID baby, String name, List<UUID> parents, long day) {
		Objects.requireNonNull(parents, "parents");
		if (living.containsKey(baby) && living.get(baby).origin() == Origin.BORN) return this;
		List<String> names = new ArrayList<>();
		for (UUID p : parents) names.add(nameOf(p));
		StoryEntry born = new StoryEntry(StoryKind.BORN, day, names);
		Person child = new Person(baby, name, Traits.roll(baby), Origin.BORN, day, parents, List.of(), LifeStory.EMPTY.add(born), day);
		People out = with(child);
		for (UUID p : parents) {
			Person parent = out.living.get(p);
			if (parent != null) out = out.with(parent.withChild(baby).tell(StoryEntry.of(StoryKind.CHILD_BORN, day, name)));
			if (!p.equals(baby)) out = out.withBond(new Bond(Bond.key(p, baby).a(), Bond.key(p, baby).b(), Balance.RELATION_FAMILY_START * 10, day));
		}
		return out;
	}

	/** The same book with these traits for a villager (added when the book does not know it yet). Tests and repairs only. */
	public People withTraits(UUID id, Traits t) {
		Person p = living.get(id);
		if (p == null) p = new Person(id, "", t, started() ? Origin.ARRIVED : Origin.BEFORE, 0, List.of(), List.of(), LifeStory.EMPTY, 0);
		return with(new Person(id, p.name(), t, p.origin(), p.firstDay(), p.parents(), p.children(), p.story(), p.lastSeen()));
	}

	/** The same book with this score for the pair, as of {@code day}. Tests and repairs only: no story entries. */
	public People withScore(UUID a, UUID b, int score, long day) {
		Bond.Key k = Bond.key(a, b);
		return withBond(new Bond(k.a(), k.b(), score * 10, day));
	}

	/** Adds a story entry to a living villager (a no-op for one the book does not know). */
	public People tell(UUID id, StoryEntry e) {
		Person p = living.get(id);
		return p == null ? this : with(p.tell(e));
	}

	/**
	 * A villager died: its story ends with the cause, it moves to the remembered (newest first, at most {@link Balance#REMEMBERED_MAX}),
	 * its friends and family get "a friend died" or "a family member died", and its bonds go.
	 */
	public People died(UUID id, String jobId, String cause, long day) {
		Person p = living.get(id);
		if (p == null) return this;
		Person dead = p.tell(StoryEntry.of(StoryKind.DIED, day, cause));
		Map<UUID, Person> nextLiving = new HashMap<>(living);
		nextLiving.remove(id);
		for (Person other : living.values()) {
			if (other.id().equals(id)) continue;
			boolean family = family(id, other.id());
			boolean friend = RelationRules.friend(score(id, other.id()));
			if (family) nextLiving.put(other.id(), nextLiving.get(other.id()).tell(StoryEntry.of(StoryKind.FAMILY_DIED, day, p.name())));
			else if (friend) nextLiving.put(other.id(), nextLiving.get(other.id()).tell(StoryEntry.of(StoryKind.FRIEND_DIED, day, p.name())));
		}
		Map<Bond.Key, Bond> nextBonds = new HashMap<>(bonds);
		nextBonds.keySet().removeIf(k -> k.has(id));
		List<Remembered> nextDead = new ArrayList<>();
		nextDead.add(new Remembered(dead, jobId, day, cause));
		for (Remembered r : remembered) if (!r.person().id().equals(id)) nextDead.add(r);
		return new People(nextLiving, nextBonds, nextDead, since);
	}

	// ---- relationships

	public boolean family(UUID a, UUID b) {
		Person pa = living.get(a), pb = living.get(b);
		return pa != null && pa.familyOf(b) || pb != null && pb.familyOf(a);
	}

	/** True when the pair just doesn't get on. Family never clashes. */
	public boolean clash(UUID a, UUID b) { return !family(a, b) && RelationRules.clash(a, b); }

	public int tenths(UUID a, UUID b) {
		if (a.equals(b)) return 0;
		Bond bd = bonds.get(Bond.key(a, b));
		return bd == null ? 0 : bd.tenths();
	}

	/** How the two get on, -100 to +100. */
	public int score(UUID a, UUID b) { return RelationRules.points(tenths(a, b)); }

	/**
	 * Something the two did together on {@code day}: the score moves by the event's points, scaled by both Chatty/Shy factors and turned
	 * round for a clash. Crossing a threshold writes "new friend", "best friend" or "new dislike" in both stories.
	 */
	public People event(UUID a, UUID b, RelationEvent e, long day) {
		if (a.equals(b)) return this;
		int delta = RelationRules.change(e, traits(a), traits(b), clash(a, b));
		Bond.Key k = Bond.key(a, b);
		int before = tenths(a, b);
		Optional<UUID> bestA = bestFriend(a), bestB = bestFriend(b);
		People out = withBond(new Bond(k.a(), k.b(), before + delta, day));
		return out.crossings(a, b, RelationRules.points(before), out.score(a, b), bestA, bestB, day);
	}

	private People crossings(UUID a, UUID b, int before, int after, Optional<UUID> bestA, Optional<UUID> bestB, long day) {
		People out = this;
		String na = nameOf(a), nb = nameOf(b);
		if (!RelationRules.friend(before) && RelationRules.friend(after)) {
			out = out.tell(a, StoryEntry.of(StoryKind.NEW_FRIEND, day, nb)).tell(b, StoryEntry.of(StoryKind.NEW_FRIEND, day, na));
		}
		if (!RelationRules.dislike(before) && RelationRules.dislike(after)) {
			out = out.tell(a, StoryEntry.of(StoryKind.NEW_DISLIKE, day, nb)).tell(b, StoryEntry.of(StoryKind.NEW_DISLIKE, day, na));
		}
		if (RelationRules.friend(after)) {
			if (!bestA.equals(Optional.of(b)) && out.bestFriend(a).equals(Optional.of(b))) out = out.tell(a, StoryEntry.of(StoryKind.BEST_FRIEND, day, nb));
			if (!bestB.equals(Optional.of(a)) && out.bestFriend(b).equals(Optional.of(a))) out = out.tell(b, StoryEntry.of(StoryKind.BEST_FRIEND, day, na));
		}
		return out;
	}

	/**
	 * The day pass of {@code day}: every pair in each team (the workers of one building) worked together; then every other bond fades a
	 * point toward 0 (family toward its start) when its last event was a multiple of {@link Balance#RELATION_FADE_DAYS} days ago.
	 */
	public People dayPass(long day, Collection<? extends Collection<UUID>> teams) {
		People out = this;
		for (Collection<UUID> team : teams) {
			List<UUID> list = new ArrayList<>(team);
			for (int i = 0; i < list.size(); i++) for (int j = i + 1; j < list.size(); j++) {
				out = out.event(list.get(i), list.get(j), RelationEvent.WORKED_TOGETHER, day);
			}
		}
		Map<Bond.Key, Bond> next = new HashMap<>();
		for (Bond b : out.bonds.values()) {
			boolean fam = out.family(b.a(), b.b());
			int target = fam ? Balance.RELATION_FAMILY_START * 10 : 0;
			int t = RelationRules.fade(b.tenths(), target, b.lastDay(), day);
			if (t != 0 || fam) next.put(b.key(), t == b.tenths() ? b : new Bond(b.a(), b.b(), t, b.lastDay()));
		}
		return new People(out.living, next, out.remembered, out.since);
	}

	/** The bonds of one villager. */
	public List<Bond> bondsOf(UUID id) {
		List<Bond> out = new ArrayList<>();
		for (Bond b : bonds.values()) if (b.key().has(id)) out.add(b);
		return out;
	}

	/** Friends (score at least {@link Balance#RELATION_FRIEND}), best first; ties by id. */
	public List<Mate> friends(UUID id) { return ranked(id, true); }

	/** Dislikes (score at most {@link Balance#RELATION_DISLIKE}), strongest first. */
	public List<Mate> dislikes(UUID id) { return ranked(id, false); }

	private List<Mate> ranked(UUID id, boolean friends) {
		List<Mate> out = new ArrayList<>();
		for (Bond b : bonds.values()) {
			if (!b.key().has(id)) continue;
			int s = b.score();
			if (friends ? RelationRules.friend(s) : RelationRules.dislike(s)) {
				UUID o = b.key().other(id);
				out.add(new Mate(o, nameOf(o), s));
			}
		}
		Comparator<Mate> c = Comparator.comparingInt(Mate::score);
		if (friends) c = c.reversed();
		out.sort(c.thenComparing(Mate::id));
		return out;
	}

	/** The friend with the highest score, if any. */
	public Optional<UUID> bestFriend(UUID id) {
		List<Mate> f = friends(id);
		return f.isEmpty() ? Optional.empty() : Optional.of(f.get(0).id());
	}

	/** The team effect of {@code worker} among these coworkers (itself is skipped): the coworker factor of the liked and disliked ones. */
	public Team team(UUID worker, Collection<UUID> coworkers) {
		int liked = 0, disliked = 0;
		List<Mate> mates = new ArrayList<>();
		for (UUID c : coworkers) {
			if (c.equals(worker)) continue;
			int s = score(worker, c);
			if (RelationRules.friend(s)) liked++;
			else if (RelationRules.dislike(s)) disliked++;
			else continue;
			mates.add(new Mate(c, nameOf(c), s));
		}
		if (mates.isEmpty()) return Team.NONE;
		mates.sort(Comparator.comparingInt((Mate m) -> -Math.abs(m.score())).thenComparing(Mate::id));
		double f = RelationRules.coworkerFactor(liked, disliked);
		return new Team(RelationRules.percent(f), f, List.copyOf(mates));
	}

	// ---- plumbing

	private People with(Person p) {
		Map<UUID, Person> next = new HashMap<>(living);
		next.put(p.id(), p);
		if (next.size() > Balance.PEOPLE_MAX) {
			UUID oldest = null;
			for (Person q : next.values()) {
				if (q.id().equals(p.id())) continue;
				Person o = oldest == null ? null : next.get(oldest);
				if (o == null || q.lastSeen() < o.lastSeen() || q.lastSeen() == o.lastSeen() && q.id().compareTo(o.id()) < 0) oldest = q.id();
			}
			next.remove(oldest);
			UUID gone = oldest;
			Map<Bond.Key, Bond> nb = new HashMap<>(bonds);
			nb.keySet().removeIf(k -> k.has(gone));
			return new People(next, nb, remembered, since);
		}
		return new People(next, bonds, remembered, since);
	}

	private People withBond(Bond b) {
		Map<Bond.Key, Bond> next = new HashMap<>(bonds);
		if (b.tenths() == 0 && !family(b.a(), b.b())) next.remove(b.key());
		else next.put(b.key(), b);
		if (next.size() > Balance.BONDS_MAX) {
			Bond weakest = null;
			for (Bond x : next.values()) {
				if (x.key().equals(b.key()) || family(x.a(), x.b())) continue;
				if (weakest == null || Math.abs(x.tenths()) < Math.abs(weakest.tenths())) weakest = x;
			}
			if (weakest != null) next.remove(weakest.key());
		}
		return new People(living, next, remembered, since);
	}

	/** The living, sorted by name then id (the Population list's order). */
	public List<Person> sortedLiving() {
		List<Person> out = new ArrayList<>(living.values());
		out.sort(Comparator.comparing(Person::name).thenComparing(Person::id));
		return out;
	}

	/** For the codec: the book with these parts, as saved. */
	public static People of(List<Person> living, List<Bond> bonds, List<Remembered> remembered, long since) {
		Map<UUID, Person> l = new LinkedHashMap<>();
		for (Person p : living) l.putIfAbsent(p.id(), p);
		Map<Bond.Key, Bond> b = new LinkedHashMap<>();
		for (Bond x : bonds) b.putIfAbsent(x.key(), x);
		return new People(l, b, remembered, since);
	}
}
