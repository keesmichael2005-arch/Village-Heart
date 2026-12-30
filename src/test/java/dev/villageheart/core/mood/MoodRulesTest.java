package dev.villageheart.core.mood;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.economy.Payee;
import dev.villageheart.core.economy.Payroll;
import dev.villageheart.core.growth.BreedingPair;
import dev.villageheart.core.growth.Candidate;
import dev.villageheart.core.growth.GrowthRules;
import dev.villageheart.core.growth.Kind;
import dev.villageheart.core.growth.Role;
import dev.villageheart.core.job.WorkSpeed;
import dev.villageheart.core.mood.MoodRecord.Seen;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import dev.villageheart.core.worker.Needs;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Mood (#133): every row of the approved table (docs/plans/mood.md), the traits, the dawn step, fading, bands, speed, the village and births. */
class MoodRulesTest {
	private static final long DAY = 20;
	private static final String BREAD = "minecraft:bread", BEEF = "minecraft:beef", STEAK = "minecraft:cooked_beef", COD = "minecraft:cooked_cod";
	private static final Traits SOCIAL = Traits.of(Trait.SOCIAL, Trait.STURDY), HOMEBODY = Traits.of(Trait.HOMEBODY, Trait.STURDY),
			GLUTTON = Traits.of(Trait.GLUTTON, Trait.STURDY);

	// ---- one villager's facts

	private static MoodRecord rec() { return MoodRecord.NEW.seen(new Seen(Home.WORKPLACE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN), DAY); }

	private static MoodFacts facts(Traits t, MoodRecord r) { return new MoodFacts(t, r, OptionalInt.empty(), List.of(), List.of(), false); }

	private static MoodFacts house(Traits t, int appeal) { return new MoodFacts(t, rec(), OptionalInt.of(appeal), List.of(), List.of(), false); }

	private static MoodFacts friends(String... names) { return new MoodFacts(Traits.NONE, rec(), OptionalInt.empty(), List.of(names), List.of(), false); }

	private static MoodFacts disliked(String... names) { return new MoodFacts(Traits.NONE, rec(), OptionalInt.empty(), List.of(), List.of(names), false); }

	private static MoodRecord tavern(long day) { return MoodRecord.NEW.seen(new Seen(Home.WORKPLACE, Optional.empty(), day), DAY); }

	private static void only(MoodFacts f, MoodKind kind, int points, String... args) {
		assertEquals(List.of(new MoodReason(kind, points, List.of(args))), MoodRules.reasons(f));
	}

	private static void none(MoodFacts f) { assertEquals(List.of(), MoodRules.reasons(f)); }

	// ---- the table

	@Test void nothingKnownIsNoReasonAndTheTargetIsTheStart() {
		none(facts(Traits.NONE, MoodRecord.NEW));
		none(facts(Traits.NONE, rec()));
		assertEquals(50, MoodRecord.NEW.score());
		assertEquals(50, MoodRules.target(List.of()));
	}

	@Test void aCookedDinner() {
		only(facts(Traits.NONE, rec().ate(List.of(BREAD))), MoodKind.COOKED_DINNER, 5);
		none(facts(Traits.NONE, rec().ate(List.of(BEEF))));
		none(facts(Traits.NONE, rec().ate(List.of(BREAD, BEEF))));
		none(facts(Traits.NONE, rec().ate(List.of(BREAD)).ate(List.of(BEEF))));
	}

	@Test void threeDifferentFoodsInTheLastThreeDinners() {
		MoodRecord three = rec().ate(List.of(BREAD)).ate(List.of(STEAK)).ate(List.of(BEEF, BREAD));
		only(facts(Traits.NONE, three), MoodKind.VARIED_FOOD, 10, "3");
		none(facts(Traits.NONE, rec().ate(List.of(BREAD)).ate(List.of(STEAK)).ate(List.of(BEEF, STEAK)).ate(List.of(BEEF))));
		assertTrue(MoodRules.reasons(facts(Traits.NONE, rec().ate(List.of(BREAD, STEAK, COD)))).contains(new MoodReason(MoodKind.VARIED_FOOD, 10, List.of("3"))), "in one dinner");
		none(facts(Traits.NONE, rec().ate(List.of(COD)).ate(List.of(STEAK)).ate(List.of(BEEF)).ate(List.of(BEEF))));
	}

	@Test void aHousesAppeal() {
		only(house(Traits.NONE, 100), MoodKind.NICE_HOUSE, 15, "100");
		only(house(Traits.NONE, 70), MoodKind.NICE_HOUSE, 8, "70");
		only(house(Traits.NONE, 60), MoodKind.NICE_HOUSE, 5, "60");
		none(house(Traits.NONE, 41));
		none(house(Traits.NONE, 40));
		none(house(Traits.NONE, 39));
		only(house(Traits.NONE, 20), MoodKind.POOR_HOUSE, -5, "20");
		only(house(Traits.NONE, 0), MoodKind.POOR_HOUSE, -10, "0");
	}

	@Test void theTavernLastNightOnly() {
		only(facts(Traits.NONE, tavern(DAY - 1)), MoodKind.TAVERN, 10);
		none(facts(Traits.NONE, tavern(DAY - 2)));
		none(facts(Traits.NONE, tavern(DAY)));
		none(facts(Traits.NONE, tavern(WorkSpeed.NEVER_AT_TAVERN)));
	}

	@Test void friendsCountUpToThree() {
		none(friends());
		only(friends("Ann"), MoodKind.FRIENDS, 4, "Ann");
		only(friends("Ann", "Bo", "Cy"), MoodKind.FRIENDS, 12, "Ann", "Bo", "Cy");
		only(friends("Ann", "Bo", "Cy", "Di", "Ed"), MoodKind.FRIENDS, 12, "Ann", "Bo", "Cy");
	}

	@Test void dislikedCoworkersCountUpToThree() {
		only(disliked("Ann"), MoodKind.DISLIKED_COWORKERS, -5, "Ann");
		only(disliked("Ann", "Bo", "Cy", "Di"), MoodKind.DISLIKED_COWORKERS, -15, "Ann", "Bo", "Cy");
	}

	@Test void missedDinners() {
		only(facts(Traits.NONE, rec().ate(List.of())), MoodKind.MISSED_DINNER, -15, "1");
		only(facts(Traits.NONE, rec().ate(List.of()).ate(List.of())), MoodKind.MISSED_DINNER, -30, "2");
		only(facts(Traits.NONE, rec().ate(List.of()).ate(List.of()).ate(List.of()).ate(List.of())), MoodKind.MISSED_DINNER, -30, "2");
		none(facts(Traits.NONE, rec().ate(List.of()).ate(List.of(BEEF))));
	}

	@Test void noHomeAndNoPay() {
		only(facts(Traits.NONE, rec().seen(new Seen(Home.NONE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN), DAY)), MoodKind.NO_HOME, -15);
		only(new MoodFacts(Traits.NONE, rec(), OptionalInt.empty(), List.of(), List.of(), true), MoodKind.UNPAID, -20);
	}

	/** In full at the first dawn after it, a part less at each next one, 0 after the stated days. */
	@Test void whatHappenedFades() {
		fades(MoodKind.RAID_WON, 10, 7, 3);
		fades(MoodKind.NEW_BABY, 15, 12, 9, 6, 3);
		fades(MoodKind.FRIEND_DIED, -15, -12, -9, -6, -3);
		fades(MoodKind.FAMILY_DIED, -25, -20, -15, -10, -5);
	}

	private static void fades(MoodKind kind, int... atDawns) {
		String name = kind == MoodKind.RAID_WON ? "" : "Kid";
		MoodEvent e = new MoodEvent(kind, DAY, name);
		assertEquals(atDawns[0], MoodRules.points(e, DAY), kind + " on the day itself");
		for (int i = 0; i < atDawns.length; i++) {
			long dawn = DAY + 1 + i;
			assertEquals(atDawns[i], MoodRules.points(e, dawn), kind + " at dawn " + (i + 1));
			assertFalse(MoodRules.over(e, dawn));
			MoodRecord r = rec().with(e).seen(new Seen(Home.WORKPLACE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN), dawn);
			only(facts(Traits.NONE, r), kind, atDawns[i], name.isEmpty() ? new String[0] : new String[] {name});
		}
		long gone = DAY + 1 + atDawns.length;
		assertEquals(0, MoodRules.points(e, gone), kind + " is gone");
		assertEquals(0, MoodRules.points(e, gone + 50));
		assertTrue(MoodRules.over(e, gone));
		assertEquals(List.of(), rec().with(e).seen(new Seen(Home.WORKPLACE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN), gone).events(), "and forgotten");
	}

	/** {@code /time set} can turn the day back: what "will happen" is dropped, or it would count in full until the clock caught up. */
	@Test void anEventFromTheFutureIsForgottenAtTheNextDawn() {
		assertTrue(MoodRules.over(new MoodEvent(MoodKind.FRIEND_DIED, DAY + 1, "Ann"), DAY));
		assertFalse(MoodRules.over(new MoodEvent(MoodKind.FRIEND_DIED, DAY, "Ann"), DAY));
		assertEquals(-15, MoodRules.points(new MoodEvent(MoodKind.FRIEND_DIED, DAY, "Ann"), MoodRecord.NEVER), "before a villager's first dawn");
	}

	@Test void twoDeathsAreTwoReasons() {
		MoodRecord r = rec().with(new MoodEvent(MoodKind.FRIEND_DIED, DAY, "Ann")).with(new MoodEvent(MoodKind.FAMILY_DIED, DAY, "Bo"));
		assertEquals(List.of(new MoodReason(MoodKind.FAMILY_DIED, -25, List.of("Bo")), new MoodReason(MoodKind.FRIEND_DIED, -15, List.of("Ann"))),
				MoodRules.reasons(facts(Traits.NONE, r)), "strongest first");
	}

	// ---- traits

	@Test void socialAndHomebodyAtTheTavern() {
		only(facts(SOCIAL, tavern(DAY - 1)), MoodKind.TAVERN, 15);
		only(facts(HOMEBODY, tavern(DAY - 1)), MoodKind.TAVERN, 5);
	}

	@Test void aHomebodysHouseCountsDouble() {
		only(house(HOMEBODY, 100), MoodKind.NICE_HOUSE, 30, "100");
		only(house(HOMEBODY, 0), MoodKind.POOR_HOUSE, -20, "0");
		only(facts(HOMEBODY, rec().seen(new Seen(Home.NONE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN), DAY)), MoodKind.NO_HOME, -15);
	}

	@Test void aGluttonsFoodCountsDouble() {
		assertEquals(List.of(new MoodReason(MoodKind.VARIED_FOOD, 20, List.of("3")), new MoodReason(MoodKind.COOKED_DINNER, 10, List.of())),
				MoodRules.reasons(facts(GLUTTON, rec().ate(List.of(BREAD, STEAK, COD)))));
		only(facts(GLUTTON, rec().ate(List.of())), MoodKind.MISSED_DINNER, -30, "1");
		only(facts(GLUTTON, rec().ate(List.of()).ate(List.of())), MoodKind.MISSED_DINNER, -60, "2");
	}

	// ---- target, step, bands, speed

	private static List<MoodReason> points(int... p) { return Arrays.stream(p).mapToObj(n -> new MoodReason(MoodKind.TAVERN, n, List.of())).toList(); }

	@Test void theTargetIsClamped() {
		assertEquals(65, MoodRules.target(points(10, 5)));
		assertEquals(100, MoodRules.target(points(30, 25)));
		assertEquals(0, MoodRules.target(points(-30, -25)));
		assertEquals(45, MoodRules.target(points(50, -55)), "the sum is clamped, not each step");
	}

	@Test void eachDawnMovesAThirdOfTheWayAndAtLeastOne() {
		assertEquals(60, MoodRules.step(50, 80));
		assertEquals(40, MoodRules.step(50, 20));
		assertEquals(50, MoodRules.step(50, 50));
		assertEquals(51, MoodRules.step(50, 51));
		assertEquals(49, MoodRules.step(50, 49));
		assertEquals(51, MoodRules.step(50, 52));
		assertEquals(52, MoodRules.step(50, 55), "a third of 5 is nearer 2 than 1");
		for (int target : new int[] {0, 37, 100}) {
			int s = 50, dawns = 0;
			while (s != target && dawns++ < 40) {
				int next = MoodRules.step(s, target);
				assertTrue(Math.abs(target - next) < Math.abs(target - s) && (target - s) * (target - next) >= 0, "closer, never past: " + s + " -> " + next);
				s = next;
			}
			assertEquals(target, s);
		}
	}

	@Test void bandEdgesAndTheirSpeed() {
		Object[][] edges = {{0, MoodBand.MISERABLE, 0.90}, {19, MoodBand.MISERABLE, 0.90}, {20, MoodBand.UNHAPPY, 0.95}, {39, MoodBand.UNHAPPY, 0.95},
				{40, MoodBand.CONTENT, 1.00}, {59, MoodBand.CONTENT, 1.00}, {60, MoodBand.HAPPY, 1.05}, {79, MoodBand.HAPPY, 1.05},
				{80, MoodBand.JOYFUL, 1.10}, {100, MoodBand.JOYFUL, 1.10}};
		for (Object[] e : edges) {
			assertEquals(e[1], MoodBand.of((int) e[0]), "score " + e[0]);
			assertEquals((double) e[2], MoodBand.of((int) e[0]).workSpeed(), 1e-9, "score " + e[0]);
		}
	}

	@Test void moodIsOneMoreFactorOfTheWorkSpeed() {
		assertEquals(1.10, Needs.DEFAULT.withMood(1.10).speed(), 1e-9);
		assertEquals(1.25 * 1.10, Needs.DEFAULT.withCheerful(true).withMood(1.10).speed(), 1e-9, "stacks with the cheerful morning");
		assertEquals(0.5 * 0.9 * 1.1, Needs.of(1, true, true).withPerson(1.1).withMood(0.9).speed(), 1e-9);
		assertEquals(0.9, Needs.DEFAULT.withMood(0.9).withCheerful(false).withPerson(1.0).mood(), "the others keep it");
	}

	// ---- the village

	private static Mood mood(int score, MoodReason... reasons) { return new Mood(score, List.of(reasons)); }

	private static MoodReason r(MoodKind k, int points) { return new MoodReason(k, points, List.of()); }

	@Test void theVillagesAverageAndItsMostCommonComplaint() {
		VillageMood v = MoodRules.village(List.of(mood(50, r(MoodKind.UNPAID, -20), r(MoodKind.TAVERN, 10)),
				mood(61, r(MoodKind.NO_HOME, -15), r(MoodKind.TAVERN, 10)), mood(70, r(MoodKind.NO_HOME, -15), r(MoodKind.TAVERN, 10))));
		assertEquals(OptionalInt.of(60), v.average());
		assertEquals(Optional.of(new VillageMood.Complaint(MoodKind.NO_HOME, 2)), v.complaint(), "the most villagers, and never a good reason");
	}

	@Test void aTiedComplaintGoesToTheOneThatCostsMore() {
		VillageMood v = MoodRules.village(List.of(mood(50, r(MoodKind.NO_HOME, -15)), mood(50, r(MoodKind.UNPAID, -20))));
		assertEquals(MoodKind.UNPAID, v.complaint().orElseThrow().kind());
	}

	@Test void twoDeathsOfOneVillagerAreOneComplainer() {
		VillageMood v = MoodRules.village(List.of(mood(50, r(MoodKind.FRIEND_DIED, -15), r(MoodKind.FRIEND_DIED, -15))));
		assertEquals(1, v.complaint().orElseThrow().villagers());
	}

	@Test void nobodyHasNoAverageAndTheContentDoNotComplain() {
		assertEquals(new VillageMood(OptionalInt.empty(), Optional.empty()), MoodRules.village(List.of()));
		assertEquals(Optional.empty(), MoodRules.village(List.of(mood(60, r(MoodKind.TAVERN, 10)))).complaint());
	}

	@Test void theStrongestReason() {
		assertEquals(MoodKind.UNPAID, mood(50, r(MoodKind.UNPAID, -20), r(MoodKind.TAVERN, 10)).strongest().orElseThrow().kind());
		assertTrue(mood(50).strongest().isEmpty());
	}

	// ---- a whole village: what is read where, events, the dawn

	private static UUID id(int n) { return new UUID(0, n); }

	private static final HeartLocation FARM = new HeartLocation("minecraft:overworld", 1, 64, 1), CAMP = new HeartLocation("minecraft:overworld", 9, 64, 1),
			HOUSE = new HeartLocation("minecraft:overworld", 5, 64, 5);

	/** Ann (1), Bo (2) and Cy (3) farm; Di (4) is a lumberjack; Ed (5) has no job. Ma (6) and her child Kid (7). */
	private static VillageState village() {
		People p = People.EMPTY.start(1);
		String[] names = {"Ann", "Bo", "Cy", "Di", "Ed", "Ma"};
		for (int i = 0; i < names.length; i++) p = p.see(id(i + 1), names[i], 1, true);
		p = p.born(id(7), "Kid", List.of(id(6)), 2);
		for (int i = 1; i <= 7; i++) p = p.withTraits(id(i), Traits.of(Trait.STURDY, Trait.BRAVE));
		return VillageState.founded(new HeartLocation("minecraft:overworld", 0, 64, 0), id(99), "O", 0)
				.withBuilding(new BuildingRecord("house", HOUSE))
				.withWorkers(List.of(worker(1, "farmer", FARM), worker(2, "farmer", FARM), worker(3, "farmer", FARM), worker(4, "lumberjack", CAMP)))
				.withPeople(p);
	}

	private static WorkerRecord worker(int n, String job, HeartLocation at) {
		return new WorkerRecord(id(n), job, at, new HeartLocation(at.dimension(), at.x(), at.y(), at.z() + n));
	}

	private static MoodVillage reader(VillageState v, MoodBook b, UUID... unpaid) {
		List<Payee> strikers = Arrays.stream(unpaid).map(u -> new Payee(u, 1)).toList();
		return new MoodVillage(v, b, Optional.of(new Payroll(DAY, Set.of(), strikers)), v.people()::traits);
	}

	private static final Seen AT_HOME = new Seen(Home.HOUSE, Optional.of(HOUSE), WorkSpeed.NEVER_AT_TAVERN);

	private static List<MoodKind> kinds(Mood m) { return m.reasons().stream().map(MoodReason::kind).toList(); }

	@Test void onlyDislikedCoworkersInTheSameBuildingCount() {
		VillageState v = village();
		v = v.withPeople(v.people().withScore(id(1), id(2), -30, 1).withScore(id(1), id(4), -80, 1).withScore(id(1), id(3), -29, 1).withScore(id(5), id(2), -50, 1));
		assertEquals(List.of(new MoodReason(MoodKind.DISLIKED_COWORKERS, -5, List.of("Bo"))), reader(v, MoodBook.EMPTY).mood(id(1)).reasons());
		assertEquals(List.of(), reader(v, MoodBook.EMPTY).mood(id(5)).reasons(), "no job, no coworkers");
	}

	@Test void friendsAreReadFromTheBookOfPeople() {
		VillageState v = village();
		v = v.withPeople(v.people().withScore(id(1), id(4), 30, 1).withScore(id(1), id(5), 90, 1).withScore(id(1), id(3), 29, 1));
		assertEquals(List.of(new MoodReason(MoodKind.FRIENDS, 8, List.of("Ed", "Di"))), reader(v, MoodBook.EMPTY).mood(id(1)).reasons());
	}

	@Test void unpaidIsReadFromThePayrollAndAMerchantNeverComplains() {
		VillageState v = village().withWorker(worker(5, "merchant", CAMP));
		assertEquals(List.of(MoodKind.UNPAID), kinds(reader(v, MoodBook.EMPTY, id(1), id(5)).mood(id(1))));
		assertEquals(List.of(), kinds(reader(v, MoodBook.EMPTY, id(1), id(5)).mood(id(5))), "a merchant is never on strike");
		assertEquals(List.of(), kinds(reader(v, MoodBook.EMPTY, id(1)).mood(id(2))));
		assertEquals(List.of(), kinds(new MoodVillage(v, MoodBook.EMPTY, Optional.empty(), v.people()::traits).mood(id(1))), "no payroll yet");
	}

	@Test void aHouseWithNoScoreYetGivesNothing() {
		VillageState v = village();
		MoodBook b = reader(v, MoodBook.EMPTY).dawn(DAY, Map.of(id(1), AT_HOME));
		assertEquals(List.of(), kinds(reader(v, b).mood(id(1))));
		VillageState scored = v.withAppeal(AppealBook.EMPTY.withHouse(HOUSE, new HouseFacts(0, 0, 1, 0, 0)));
		assertEquals(List.of(new MoodReason(MoodKind.POOR_HOUSE, -10, List.of("0"))), reader(scored, b).mood(id(1)).reasons());
	}

	@Test void aDeathGrievesFriendsAndFamilyOnce() {
		VillageState v = village();
		People p = v.people().withScore(id(6), id(1), 50, 1).withScore(id(6), id(2), 29, 1); // Ma: family with Kid (+40), a friend of Ann
		MoodBook b = MoodBook.EMPTY.with(id(6), MoodRecord.NEW.withScore(70)).died(p, id(6), DAY);
		assertEquals(List.of(new MoodEvent(MoodKind.FRIEND_DIED, DAY, "Ma")), b.of(id(1)).events());
		assertEquals(List.of(new MoodEvent(MoodKind.FAMILY_DIED, DAY, "Ma")), b.of(id(7)).events(), "family, not also a friend");
		assertEquals(List.of(), b.of(id(2)).events());
		assertFalse(b.villagers().containsKey(id(6)), "the dead one's record goes");
		People after = p.died(id(6), "", "x", DAY);
		assertEquals(b, b.died(after, id(6), DAY), "a death reported twice counts once");
	}

	@Test void aBirthAndAWonRaid() {
		MoodBook b = MoodBook.EMPTY.born("Kid", List.of(id(1), id(2)), DAY).raidWon(List.of(id(2), id(3)), DAY);
		assertEquals(List.of(MoodKind.NEW_BABY), b.of(id(1)).events().stream().map(MoodEvent::kind).toList());
		assertEquals(List.of(MoodKind.NEW_BABY, MoodKind.RAID_WON), b.of(id(2)).events().stream().map(MoodEvent::kind).toList());
		assertEquals(List.of(new MoodEvent(MoodKind.RAID_WON, DAY, "")), b.of(id(3)).events());
	}

	@Test void theDawnMovesEveryoneSeen() {
		VillageState v = village();
		MoodBook b = MoodBook.EMPTY.dinner(Map.of(id(1), List.of(BREAD), id(5), List.of()));
		b = reader(v, b).dawn(DAY, Map.of(id(1), new Seen(Home.WORKPLACE, Optional.empty(), DAY - 1), id(5), new Seen(Home.NONE, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN)));
		assertEquals(55, b.of(id(1)).score(), "target 65");
		assertEquals(40, b.of(id(5)).score(), "target 20");
		assertEquals(50, b.of(id(2)).score());
	}

	/** Away with the caravan, or in a chunk that is not loaded: mood and its reasons stand still, nothing is lost for not being seen. */
	@Test void aVillagerNotSeenAtDawnKeepsItsMood() {
		VillageState v = village();
		MoodBook b = MoodBook.EMPTY.dinner(Map.of(id(1), List.of(BREAD, STEAK, COD)));
		b = reader(v, b).dawn(DAY, Map.of(id(1), new Seen(Home.WORKPLACE, Optional.empty(), DAY - 1)));
		Mood before = reader(v, b).mood(id(1));
		assertEquals(List.of(MoodKind.VARIED_FOOD, MoodKind.TAVERN, MoodKind.COOKED_DINNER), kinds(before));
		for (int d = 1; d <= 5; d++) b = reader(v, b).dawn(DAY + d, Map.of());
		assertEquals(before, reader(v, b).mood(id(1)));
		b = reader(v, b).dawn(DAY + 6, Map.of(id(1), new Seen(Home.WORKPLACE, Optional.empty(), DAY - 1)));
		assertEquals(Set.of(MoodKind.VARIED_FOOD, MoodKind.COOKED_DINNER), Set.copyOf(kinds(reader(v, b).mood(id(1)))), "back: what it ate still counts, that Tavern night does not");
	}

	/** Right after a restart the Houses are not scanned yet: the home known before stays. */
	@Test void anUnknownHomeKeepsTheOneKnown() {
		VillageState v = village();
		MoodBook b = reader(v, MoodBook.EMPTY).dawn(DAY, Map.of(id(1), AT_HOME));
		b = reader(v, b).dawn(DAY + 1, Map.of(id(1), new Seen(Home.UNKNOWN, Optional.empty(), WorkSpeed.NEVER_AT_TAVERN)));
		assertEquals(Home.HOUSE, b.of(id(1)).home());
		assertEquals(Optional.of(HOUSE), b.of(id(1)).house());
	}

	@Test void aDawnForgetsVillagersTheBookOfPeopleForgot() {
		VillageState v = village();
		MoodBook b = MoodBook.EMPTY.with(id(50), MoodRecord.NEW.withScore(70)).with(id(1), MoodRecord.NEW.withScore(70));
		b = reader(v, b).dawn(DAY, Map.of());
		assertEquals(Set.of(id(1)), b.villagers().keySet());
	}

	// ---- births

	private static Candidate c(int n, double x, int mood) { return new Candidate(id(n), x, 0, 0, true, new Kind(Role.UNEMPLOYED, true), mood); }

	private static BreedingPair pick(Set<BreedingPair> skip, Candidate... cs) {
		return GrowthRules.decide(1, OptionalDouble.of(9), List.of(cs), skip).pair().orElseThrow();
	}

	private static BreedingPair pair(int a, int b) { return BreedingPair.of(id(a), id(b)); }

	@Test void theHappiestReadyPairGetsTheBirth() {
		assertEquals(pair(3, 4), pick(Set.of(), c(1, 0, 50), c(2, 1, 50), c(3, 50, 70), c(4, 90, 60)), "the average decides, not the distance");
		List<Candidate> notReady = new ArrayList<>(List.of(c(1, 0, 50), c(2, 1, 50)));
		notReady.add(new Candidate(id(3), 2, 0, 0, false, new Kind(Role.UNEMPLOYED, true), 100));
		assertEquals(pair(1, 2), pick(Set.of(), notReady.toArray(Candidate[]::new)), "only the ready ones");
	}

	@Test void aTieGoesToTheNearestPairThenTheLowerIds() {
		assertEquals(pair(2, 3), pick(Set.of(), c(1, 0, 60), c(2, 10, 60), c(3, 11, 60), c(4, 30, 60)));
		assertEquals(pair(1, 2), pick(Set.of(), c(5, 0, 60), c(6, 1, 60), c(1, 100, 60), c(2, 101, 60)));
		assertEquals(pair(2, 3), pick(Set.of(), c(1, 0, 40), c(2, 9, 80), c(3, 20, 70), c(4, 21, 50)), "no tie: 2 and 3 have the highest average");
	}

	@Test void aPairThatCouldNotMeetIsSkippedWhileAnotherExists() {
		Candidate[] cs = {c(1, 0, 90), c(2, 1, 90), c(3, 2, 20)};
		assertEquals(pair(2, 3), pick(Set.of(pair(1, 2)), cs), "the skip list comes before mood");
		assertEquals(pair(1, 2), pick(Set.of(pair(1, 2)), c(1, 0, 90), c(2, 1, 90)), "unless there is nobody else");
	}

	@Test void aLowMoodNeverBlocksABirth() {
		assertEquals(pair(1, 2), pick(Set.of(), c(1, 0, 0), c(2, 1, 0)));
	}
}
