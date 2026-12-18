package dev.villageheart.core.heart;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.heart.PeopleView.MateRow;
import dev.villageheart.core.heart.PeopleView.PersonRow;
import dev.villageheart.core.heart.PersonPage.LinkRow;
import dev.villageheart.core.heart.PersonPage.PlaceRow;
import dev.villageheart.core.heart.PersonPage.StoryLine;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.Person;
import dev.villageheart.core.people.Remembered;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.Traits;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Builds the Population tab's list, one villager's page and the team effects shown when hiring or moving (#132). Pure. */
public final class PeoplePages {
	private PeoplePages() {}

	/** A villager as the game sees it now: name, job ("" for none), level, and a {@link PersonRow} kind. */
	public record Resident(UUID id, String name, String jobId, int level, int kind) {}

	/** A building of a job: its marker, type, free slots, and the workers recorded there. */
	public record PlaceFact(HeartLocation building, String typeId, int free, List<UUID> workers) {}

	private static int trait(Traits t, int i) { return t.list().size() > i ? t.list().get(i).ordinal() : -1; }

	private static List<MateRow> mates(People.Team t) {
		List<MateRow> out = new ArrayList<>();
		for (People.Mate m : t.mates()) out.add(new MateRow(m.name(), m.score()));
		return out;
	}

	/**
	 * The list: every resident (sorted by name, then id), its saved traits and, for a worker, its team effect among its coworkers
	 * ({@code coworkers}: by worker; neutral when {@code live} is false); then the remembered, newest first.
	 */
	public static PeopleView view(People book, List<Resident> residents, Map<UUID, List<UUID>> coworkers, boolean live) {
		List<Resident> sorted = new ArrayList<>(residents);
		sorted.sort(Comparator.comparing(Resident::name).thenComparing(Resident::id));
		List<PersonRow> living = new ArrayList<>();
		for (Resident r : sorted) {
			if (living.size() == HeartLimits.MAX_PEOPLE) break;
			Traits t = book.traits(r.id());
			People.Team team = live && r.kind() == PersonRow.WORKER ? book.team(r.id(), coworkers.getOrDefault(r.id(), List.of())) : People.Team.NONE;
			living.add(new PersonRow(r.id(), r.name(), r.jobId(), r.level(), r.kind(), trait(t, 0), trait(t, 1), team.percent(), mates(team), 0));
		}
		List<PersonRow> dead = new ArrayList<>();
		for (Remembered d : book.remembered()) {
			Person p = d.person();
			dead.add(new PersonRow(p.id(), p.name(), d.jobId(), 0, PersonRow.DEAD, trait(p.traits(), 0), trait(p.traits(), 1), 0, List.of(),
					(int) Math.min(Integer.MAX_VALUE, Math.max(0, d.diedDay()))));
		}
		return new PeopleView(living, Math.max(0, sorted.size() - living.size()), dead);
	}

	/** The places a villager could work at, each with its team effect there (the villager itself never counts as its own coworker). */
	public static List<PlaceRow> places(People book, UUID villager, List<PlaceFact> places, boolean live) {
		List<PlaceRow> out = new ArrayList<>();
		for (PlaceFact f : places) {
			if (out.size() == HeartLimits.MAX_PLACES) break;
			People.Team t = live ? book.team(villager, f.workers()) : People.Team.NONE;
			out.add(new PlaceRow(f.building().x(), f.building().y(), f.building().z(), f.typeId(), f.free(), t.percent(), mates(t)));
		}
		return out;
	}

	/**
	 * One villager's page: the resident now (empty for the dead), its book entry, the day today. Empty when the book knows nobody by that
	 * id. Days in the village count from its first day in the book.
	 */
	public static Optional<PersonPage> page(People book, UUID id, Optional<Resident> now, long today, String placesJob, List<PlaceRow> places) {
		Optional<Person> living = book.person(id);
		Optional<Remembered> dead = living.isPresent() ? Optional.empty() : book.remembered(id);
		if (living.isEmpty() && dead.isEmpty()) return Optional.empty();
		Person p = living.orElseGet(() -> dead.get().person());
		String name = now.map(Resident::name).orElse(p.name());
		String job = now.map(Resident::jobId).orElse(dead.map(Remembered::jobId).orElse(""));
		int level = now.map(Resident::level).orElse(0);
		int kind = dead.isPresent() ? PersonRow.DEAD : now.map(Resident::kind).orElse(PersonRow.UNEMPLOYED);
		long until = dead.map(Remembered::diedDay).orElse(today);
		int days = (int) Math.max(0, Math.min(Integer.MAX_VALUE, until - p.firstDay() + 1));
		List<LinkRow> family = new ArrayList<>();
		for (UUID parent : p.parents()) family.add(link(book, parent, LinkRow.PARENT, 0));
		for (UUID child : p.children()) family.add(link(book, child, LinkRow.CHILD, 0));
		List<LinkRow> friends = new ArrayList<>();
		List<LinkRow> dislikes = new ArrayList<>();
		if (living.isPresent()) {
			List<People.Mate> f = book.friends(id);
			for (int i = 0; i < f.size() && friends.size() < HeartLimits.MAX_LINKS; i++) {
				friends.add(new LinkRow(f.get(i).id(), f.get(i).name(), i == 0 ? LinkRow.BEST : LinkRow.FRIEND, f.get(i).score(), false));
			}
			for (People.Mate m : book.dislikes(id)) {
				if (dislikes.size() == HeartLimits.MAX_LINKS - 1) break; // up to 3 dislikes
				dislikes.add(new LinkRow(m.id(), m.name(), LinkRow.DISLIKE, m.score(), false));
			}
		}
		List<StoryLine> story = new ArrayList<>();
		for (StoryEntry e : p.story().entries()) story.add(new StoryLine(e.kind().ordinal(), (int) Math.min(Integer.MAX_VALUE, e.day()), e.args()));
		Traits t = p.traits();
		return Optional.of(new PersonPage(id, name, job, level, kind, days, trait(t, 0), trait(t, 1), p.origin().ordinal(), family, friends,
				dislikes, story, placesJob, places));
	}

	private static LinkRow link(People book, UUID other, int relation, int score) {
		boolean dead = book.person(other).isEmpty();
		String n = book.nameOf(other);
		return new LinkRow(other, n.isEmpty() ? VillagerNames.of(other) : n, relation, score, dead);
	}

	/** The team effect as the screen says it: "Team +5%" or "Team -10%"; empty at 0. */
	public static Optional<TextLine> teamText(int percent) {
		if (percent == 0) return Optional.empty();
		String sign = percent > 0 ? "+" + percent : Integer.toString(percent);
		return Optional.of(new TextLine(HeartTexts.PREFIX + "team", "Team %s%%", List.of(sign)));
	}
}
