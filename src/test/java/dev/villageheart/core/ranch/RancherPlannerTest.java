package dev.villageheart.core.ranch;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.ranch.RancherPlanner.Action;
import dev.villageheart.core.ranch.RancherPlanner.Animal;
import dev.villageheart.core.ranch.RancherPlanner.Decision;
import dev.villageheart.core.ranch.RancherPlanner.Note;
import dev.villageheart.core.ranch.RancherPlanner.Pen;
import dev.villageheart.core.ranch.RancherPlanner.Rancher;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * #61: the rancher's morning at one pen. Every pair is bred before any cull, the cull takes adults only, babies count toward the limit,
 * the pen never drops below 2, an odd adult is left unbred, no feed means no breeding but the cull still runs, and no weapon means no cull.
 */
class RancherPlannerTest {
	static final Rancher READY = new Rancher(64, 64, true, true);

	static List<Animal> adults(int n) {
		List<Animal> out = new ArrayList<>();
		for (int i = 0; i < n; i++) out.add(Animal.adult(i));
		return out;
	}

	static Pen morning(AnimalKind kind, int limit, List<Animal> animals) { return new Pen(kind, limit, animals, false, 0, false, 0); }

	static Pen afterFeeding(int limit, List<Animal> animals, long sinceFed) { return new Pen(AnimalKind.COW, limit, animals, true, sinceFed, false, 0); }

	/** Runs the morning the way the glue does: feed one animal per FEED, breed the pairs, then cull one adult per CULL. */
	static List<Decision> play(int limit, List<Animal> start, Rancher r) {
		List<Animal> pen = new ArrayList<>(start);
		List<Decision> log = new ArrayList<>();
		boolean fed = false, culled = false;
		int nextId = 100;
		for (int step = 0; step < 100; step++) {
			Decision d = RancherPlanner.decide(new Pen(AnimalKind.COW, limit, pen, fed, fed ? 0 : 0, culled, 0), r);
			log.add(d);
			switch (d.action()) {
				case FEED -> {
					int id = d.target().getAsInt();
					pen.replaceAll(a -> a.id() == id ? a.fed() : a);
					r = new Rancher(r.feedCarried() - 1, r.feedInStorage(), r.weapon(), r.shears());
				}
				case FEEDING_DONE -> fed = true;
				case WAIT_BREED -> {
					// vanilla: each fed pair breeds, a calf is born, the parents go on their cooldown
					List<Animal> lovers = pen.stream().filter(Animal::inLove).toList();
					for (int i = 0; i + 1 < lovers.size(); i += 2) pen.add(Animal.baby(nextId++, Balance.DAY_TICKS));
					pen.replaceAll(a -> a.inLove() ? Animal.parent(a.id()) : a);
				}
				case CULL -> {
					int id = d.target().getAsInt();
					assertTrue(pen.removeIf(a -> a.id() == id && !a.baby()), "culled an adult of the pen: " + id);
				}
				case CULL_DONE -> culled = true;
				case CALM -> pen.replaceAll(Animal::calmed);
				case NOTHING -> {
					return log;
				}
				default -> fail("unexpected " + d);
			}
		}
		throw new AssertionError("no end: " + log);
	}

	static long count(List<Decision> log, Action a) { return log.stream().filter(d -> d.action() == a).count(); }

	@Test
	void allPairsAreBredBeforeAnyCull() {
		List<Decision> log = play(8, adults(8), READY);
		int lastFeed = -1, firstCull = Integer.MAX_VALUE;
		for (int i = 0; i < log.size(); i++) {
			if (log.get(i).action() == Action.FEED) lastFeed = i;
			if (log.get(i).action() == Action.CULL) firstCull = Math.min(firstCull, i);
		}
		assertEquals(8, count(log, Action.FEED), "every adult fed, whatever the limit");
		assertTrue(lastFeed < firstCull, "the last feed comes before the first cull: " + log);
		// the plan's example: 8 cows, limit 8: 4 calves are born, 4 adults are culled, 4 cows and 4 calves stay
		assertEquals(4, count(log, Action.CULL));
	}

	@Test
	void thePlansExampleEndsWithFourCowsAndFourCalves() {
		List<Animal> pen = new ArrayList<>(adults(8));
		for (int i = 0; i < 4; i++) pen.add(Animal.baby(100 + i, Balance.DAY_TICKS));
		for (int i = 0; i < 8; i++) pen.set(i, Animal.parent(i));
		Pen bred = afterFeeding(8, pen, 100);
		assertEquals(4, RancherPlanner.cullCount(bred));
		assertEquals(Action.CULL, RancherPlanner.decide(bred, READY).action());
	}

	@Test
	void theCullTakesAdultsOnly() {
		List<Animal> pen = new ArrayList<>();
		pen.add(Animal.baby(1, 5000));
		pen.add(Animal.baby(2, 5000));
		pen.add(Animal.parent(3));
		pen.add(Animal.parent(4));
		pen.add(Animal.parent(5));
		pen.add(Animal.parent(6));
		Decision d = RancherPlanner.decide(afterFeeding(4, pen, 100), READY);
		assertEquals(Action.CULL, d.action());
		assertTrue(d.target().getAsInt() >= 3, "an adult: " + d);
	}

	@Test
	void babiesCountTowardTheLimit() {
		List<Animal> pen = new ArrayList<>(List.of(Animal.parent(1), Animal.parent(2), Animal.parent(3), Animal.parent(4)));
		pen.add(Animal.baby(5, 5000));
		pen.add(Animal.baby(6, 5000));
		assertEquals(2, RancherPlanner.cullCount(afterFeeding(4, pen, 100)), "4 adults + 2 babies with a limit of 4: two adults go");
		assertEquals(0, RancherPlanner.cullCount(afterFeeding(6, pen, 100)));
	}

	@Test
	void thePenNeverDropsBelowTwo() {
		// a limit of 2 with 2 adults and 2 calves: the two adults stay, the calves are never culled
		List<Animal> pen = List.of(Animal.parent(1), Animal.parent(2), Animal.baby(3, 5000), Animal.baby(4, 5000));
		assertEquals(0, RancherPlanner.cullCount(afterFeeding(2, pen, 100)));
		// three adults with a limit of 2: one goes, two stay
		assertEquals(1, RancherPlanner.cullCount(afterFeeding(2, List.of(Animal.parent(1), Animal.parent(2), Animal.parent(3)), 100)));
		for (int limit = 2; limit <= 12; limit++) {
			for (int adults = 0; adults <= 14; adults++) {
				for (int babies = 0; babies <= 8; babies++) {
					List<Animal> p = new ArrayList<>();
					for (int i = 0; i < adults; i++) p.add(Animal.parent(i));
					for (int i = 0; i < babies; i++) p.add(Animal.baby(100 + i, 5000));
					int n = RancherPlanner.cullCount(afterFeeding(limit, p, 100));
					assertTrue(n >= 0 && n <= adults, "culls only adults");
					assertTrue(adults + babies - n >= Math.min(adults + babies, Balance.PEN_MIN_ANIMALS), "never below 2");
					assertTrue(adults - n >= Math.min(adults, Balance.RANCHER_MIN_ADULTS), "a breeding pair stays");
					if (adults + babies > limit && adults - n > Balance.RANCHER_MIN_ADULTS) assertEquals(limit, adults + babies - n, "back at the limit");
				}
			}
		}
	}

	@Test
	void anOddAdultIsLeftUnbred() {
		List<Decision> log = play(12, adults(5), READY);
		assertEquals(4, count(log, Action.FEED), "two pairs, the fifth adult waits");
		assertEquals(2, RancherPlanner.stillToFeed(morning(AnimalKind.COW, 12, List.of(Animal.adult(1), Animal.adult(2), Animal.adult(3)))));
		assertEquals(1, RancherPlanner.stillToFeed(morning(AnimalKind.COW, 12,
				List.of(Animal.adult(1).fed(), Animal.adult(2), Animal.adult(3)))), "a half-fed pair is completed");
		assertEquals(0, RancherPlanner.stillToFeed(morning(AnimalKind.COW, 12, List.of(Animal.adult(1)))));
	}

	@Test
	void noFeedMeansNoBreedingButTheCullStillRuns() {
		Rancher empty = new Rancher(0, 0, true, false);
		Decision first = RancherPlanner.decide(morning(AnimalKind.COW, 4, adults(6)), empty);
		assertEquals(Action.FEEDING_DONE, first.action());
		assertEquals(Note.NEEDS_FEED, first.note(), "Needs feed");
		List<Decision> log = play(4, adults(6), empty);
		assertEquals(0, count(log, Action.FEED));
		assertEquals(2, count(log, Action.CULL), "6 adults, limit 4: two are culled anyway");
	}

	@Test
	void feedIsFetchedFromStorageFirst() {
		Rancher inStorage = new Rancher(0, 30, true, false);
		Decision d = RancherPlanner.decide(morning(AnimalKind.PIG, 12, adults(6)), inStorage);
		assertEquals(Action.FETCH_FEED, d.action());
		assertEquals(6, d.count(), "exactly the feed for the pairs (no reserve)");
		assertEquals(4, RancherPlanner.decide(morning(AnimalKind.PIG, 12, adults(6)), new Rancher(2, 30, true, false)).count(), "less what it carries");
		assertEquals(3, RancherPlanner.decide(morning(AnimalKind.PIG, 12, adults(6)), new Rancher(0, 3, true, false)).count(), "what Storage has");
	}

	@Test
	void noWeaponMeansNoCull() {
		Rancher unarmed = new Rancher(64, 64, false, false);
		List<Decision> log = play(4, adults(8), unarmed);
		assertEquals(8, count(log, Action.FEED), "it still feeds");
		assertEquals(0, count(log, Action.CULL));
		Decision after = log.get(log.size() - 1);
		assertEquals(Action.NOTHING, after.action());
		assertEquals(Note.NEEDS_WEAPON, after.note(), "Needs axe or sword");
	}

	@Test
	void theRancherWaitsForThePairsAndForBabiesAboutToGrowUp() {
		List<Animal> fed = List.of(Animal.adult(1).fed(), Animal.adult(2).fed(), Animal.adult(3), Animal.adult(4));
		assertEquals(Action.WAIT_BREED, RancherPlanner.decide(afterFeeding(2, fed, 100), READY).action());
		assertEquals(Action.CALM, RancherPlanner.decide(afterFeeding(2, fed, Balance.RANCHER_BREED_WAIT_TICKS), READY).action(),
				"pairs that never breed are not waited for all day: they are calmed, then the cull starts (#90)");
		List<Animal> lone = List.of(Animal.adult(1).fed(), Animal.parent(2), Animal.parent(3), Animal.baby(4, 20000));
		assertEquals(Action.CALM, RancherPlanner.decide(afterFeeding(2, lone, 100), READY).action(),
				"a lone animal in love is not waited for: its love is ended so the cull can start (#90)");
		List<Animal> growing = List.of(Animal.adult(1), Animal.adult(2), Animal.baby(3, Balance.RANCHER_GROW_WAIT_TICKS));
		assertEquals(Action.WAIT_GROW, RancherPlanner.decide(morning(AnimalKind.COW, 8, growing), READY).action(),
				"yesterday's calf grows up before the feeding");
		List<Animal> young = List.of(Animal.adult(1), Animal.adult(2), Animal.baby(3, Balance.RANCHER_GROW_WAIT_TICKS + 1));
		assertEquals(Action.FEED, RancherPlanner.decide(morning(AnimalKind.COW, 8, young), READY).action());
	}

	/**
	 * #90: vanilla's BreedGoal keeps running a few ticks after its animal has bred, so a parent can still breed with an animal left in love.
	 * When the wait ends with anyone still in love (a lone one, or pairs that took too long), their love is ended before the first cull,
	 * so no calf can come after the cull has started.
	 */
	@Test
	void loveIsEndedBeforeTheFirstCull() {
		List<Animal> lone = List.of(Animal.adult(1).fed(), Animal.parent(2), Animal.parent(3), Animal.parent(4), Animal.parent(5),
				Animal.baby(6, 20000), Animal.baby(7, 20000));
		Decision d = RancherPlanner.decide(afterFeeding(4, lone, 100), READY);
		assertEquals(Action.CALM, d.action(), "the lone one in love is calmed before any cull");
		List<Animal> calmed = new ArrayList<>(lone);
		calmed.replaceAll(Animal::calmed);
		assertFalse(calmed.stream().anyMatch(Animal::inLove));
		assertEquals(Action.CULL, RancherPlanner.decide(afterFeeding(4, calmed, 100), READY).action(), "then the cull");

		List<Animal> slow = List.of(Animal.adult(1).fed(), Animal.adult(2).fed(), Animal.adult(3), Animal.adult(4));
		assertEquals(Action.CALM, RancherPlanner.decide(afterFeeding(2, slow, Balance.RANCHER_BREED_WAIT_TICKS), READY).action(),
				"pairs that did not breed in time are calmed too");

		List<Animal> underLimit = List.of(Animal.adult(1).fed(), Animal.parent(2), Animal.parent(3));
		assertEquals(Action.CULL_DONE, RancherPlanner.decide(afterFeeding(9, underLimit, 100), READY).action(), "no cull, nothing to calm");
		Rancher unarmed = new Rancher(64, 64, false, true);
		assertEquals(Note.NEEDS_WEAPON, RancherPlanner.decide(afterFeeding(4, lone, 100), unarmed).note(),
				"no weapon, no cull: the lone one keeps its love (a calf then is harmless)");
	}

	@Test
	void shearingAndPickingUpHappenAnyTime() {
		List<Animal> sheep = List.of(Animal.parent(1).withWool(), Animal.parent(2));
		Pen done = new Pen(AnimalKind.SHEEP, 8, sheep, true, 5000, true, 3);
		assertEquals(new Decision(Action.SHEAR, java.util.OptionalInt.of(1), 0, Note.NONE), RancherPlanner.decide(done, READY));
		assertEquals(Action.PICK_UP, RancherPlanner.decide(done, new Rancher(0, 0, true, false)).action(), "no shears: the wool stays on");
		Pen cows = new Pen(AnimalKind.COW, 8, List.of(Animal.parent(1).withWool()), true, 5000, true, 0);
		assertEquals(Action.NOTHING, RancherPlanner.decide(cows, READY).action(), "only sheep are sheared");
		Pen eggs = new Pen(AnimalKind.CHICKEN, 8, List.of(Animal.parent(1), Animal.parent(2)), true, 5000, true, 2);
		assertEquals(Action.PICK_UP, RancherPlanner.decide(eggs, READY).action());
	}
}
