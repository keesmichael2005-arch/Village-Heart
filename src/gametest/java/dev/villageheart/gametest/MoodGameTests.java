package dev.villageheart.gametest;

import static dev.villageheart.gametest.GrowthTestSupport.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Rank;
import dev.villageheart.core.growth.Reason;
import dev.villageheart.core.heart.HeartSnapshotBuilder;
import dev.villageheart.core.heart.MoodView;
import dev.villageheart.core.heart.PersonPage;
import dev.villageheart.core.history.HistoryRow;
import dev.villageheart.core.history.Series;
import dev.villageheart.core.job.ToolTier;
import dev.villageheart.core.mood.Mood;
import dev.villageheart.core.mood.MoodBand;
import dev.villageheart.core.mood.MoodBook;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.mood.MoodRecord;
import dev.villageheart.core.mood.MoodRules;
import dev.villageheart.core.mood.VillageMood;
import dev.villageheart.core.raid.RaidFacts;
import dev.villageheart.core.raid.RaidOutcome;
import dev.villageheart.food.Dinner;
import dev.villageheart.growth.GrowthStats;
import dev.villageheart.heart.HeartFacts;
import dev.villageheart.heart.PersonPages;
import dev.villageheart.mood.MoodSwitch;
import dev.villageheart.mood.Moods;
import dev.villageheart.needs.NeedsOverride;
import dev.villageheart.needs.NeedsSystem;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.people.PeopleSystem;
import dev.villageheart.raid.VillageRaids;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Layer 2: mood (#133). What happens in the village reaches each villager's mood, the dawn moves it, and it changes work and births. Each
 * test turns the mood switch on ({@link MoodSwitch#live}); the reset turns it off for every other test. The people switch stays off, so
 * everyone has neutral traits.
 */
public class MoodGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	private static MinecraftServer server(GameTestHelper h) { return h.getLevel().getServer(); }

	private static MoodBook book(GameTestHelper h) { return VillageClaims.data(server(h)).mood(); }

	private static Mood mood(GameTestHelper h, Villager v) { return Moods.of(server(h), village(h), v.getUUID()); }

	private static Optional<MoodReason> reason(GameTestHelper h, Villager v, MoodKind kind) {
		return mood(h, v).reasons().stream().filter(r -> r.kind() == kind).findFirst();
	}

	private static MoodReason mustHave(GameTestHelper h, Villager v, MoodKind kind) {
		return reason(h, v, kind).orElseThrow(() -> h.assertionException("no " + kind + " in " + mood(h, v)));
	}

	/** Gives the villager this score, as the dawns would have, and its worker data the speed that goes with it. */
	private static void setScore(GameTestHelper h, Villager v, int score) {
		VillageClaims.data(server(h)).setMood(book(h).with(v.getUUID(), MoodRecord.NEW.withScore(score)));
		NeedsSystem.mirror(server(h), village(h));
	}

	/** Midday of the current day index; the mood switch on; no births. */
	private static void start(GameTestHelper h) {
		h.getLevel().setDayTime(WageTestSupport.dayIndex(h) * 24000L + 5000);
		NeedsOverride.growthEnabled = false;
		MoodSwitch.live = true;
	}

	/** The village eats now (the clock-driven dinner stays off). */
	private static void eat(GameTestHelper h) { Dinner.serve(h.getLevel(), village(h), WageTestSupport.dayIndex(h)); }

	// ---- the dawn --------------------------------------------------------------------------------

	/**
	 * Cooked dinners and a bright, roomy House with windows and carpets raise a mood dawn by dawn, each time a third of the way to its target;
	 * the same dinners with no home let it fall. The village's average goes in the history.
	 */
	@GameTest(environment = "villageheart-gametest:mood_good_life", structure = YARD, skyAccess = true, maxTicks = 2400)
	public void aGoodDinnerAndANiceHouseRaiseMoodOverTheDawns(GameTestHelper h) {
		Villager[] v = new Villager[2]; // the housed one, the homeless one
		int[] before = new int[2];
		GameTestSequence seq = scene(h, 1, 0, 0).thenExecute(() -> {
			start(h);
			NeedsOverride.forceDefaultNeeds = false;
			for (int x = 1; x <= 3; x++) h.setBlock(HOUSE1.offset(x + 1, 2, 5), Blocks.GLASS); // the south wall
			for (int x = 1; x <= 3; x++) h.setBlock(BuildingTestSupport.inside(HOUSE1, x, 0, 1), Blocks.RED_CARPET);
			AppealTestSupport.recheck(h, marker(HOUSE1));
			NeedsTestSupport.put(h, new ItemStack(Items.COOKED_BEEF, 8), new ItemStack(Items.BREAD, 16));
			v[0] = adult(h, HOUSE1, 1, 0);
			v[1] = adult(h, HOUSE1, 3, 2);
			home(h, v[0], bedHead(HOUSE1, 0));
		}).thenWaitUntil(() -> {
			h.assertValueEqual(3, AppealTestSupport.mustHave(h, marker(HOUSE1)).windows(), "windows");
			h.assertTrue(Dinner.nutrition(server(h)) >= 8 * 8 + 16 * 5, "the stockpile sees the food");
		});
		for (int day = 1; day <= 2; day++) {
			int d = day;
			seq = seq.thenExecute(() -> {
				eat(h);
				for (int i = 0; i < 2; i++) before[i] = mood(h, v[i]).score();
			});
			seq = toDawn(h, seq).thenExecute(() -> {
				log("mood_good_life dawn " + d + ": " + mood(h, v[0]) + " / " + mood(h, v[1]));
				h.assertValueEqual(Balance.MOOD_COOKED_DINNER, mustHave(h, v[0], MoodKind.COOKED_DINNER).points(), "the cooked dinner");
				MoodReason nice = mustHave(h, v[0], MoodKind.NICE_HOUSE);
				h.assertTrue(nice.points() >= 8, "a House well over the neutral appeal: " + nice);
				h.assertValueEqual(Balance.MOOD_NO_HOME, mustHave(h, v[1], MoodKind.NO_HOME).points(), "no home");
				for (int i = 0; i < 2; i++) {
					Mood m = mood(h, v[i]);
					h.assertValueEqual(MoodRules.step(before[i], MoodRules.target(m.reasons())), m.score(), "a third of the way to the target, villager " + i);
				}
				h.assertTrue(mood(h, v[0]).score() > before[0], "the housed one is happier: " + before[0] + " to " + mood(h, v[0]).score());
				h.assertTrue(mood(h, v[1]).score() < before[1], "the homeless one is less happy: " + before[1] + " to " + mood(h, v[1]).score());
				List<HistoryRow> rows = VillageClaims.data(server(h)).history().rows();
				h.assertValueEqual(Moods.village(server(h), village(h)).average().orElse(-1), rows.get(rows.size() - 1).value(Series.MOOD).orElse(-1),
						"the average in the history");
				h.getLevel().setDayTime(WageTestSupport.dayIndex(h) * 24000L + 5000);
			});
		}
		seq.thenExecute(() -> end(h));
	}

	/** A villager with nothing to eat holds the missed dinner against the village; a second one weighs double. */
	@GameTest(environment = "villageheart-gametest:mood_hungry", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void aMissedDinnerLowersMood(GameTestHelper h) {
		Villager[] v = new Villager[1];
		GameTestSequence seq = scene(h, 0, 0, 0).thenExecute(() -> {
			start(h);
			v[0] = NeedsTestSupport.spawn(h, 1).get(0);
			eat(h);
			h.assertValueEqual(Balance.MOOD_MISSED_ONE, mustHave(h, v[0], MoodKind.MISSED_DINNER).points(), "one missed dinner");
			h.assertValueEqual(Balance.MOOD_START, mood(h, v[0]).score(), "the score waits for the dawn");
			eat(h);
			h.assertValueEqual(Balance.MOOD_MISSED_MORE, mustHave(h, v[0], MoodKind.MISSED_DINNER).points(), "two missed dinners");
		});
		toDawn(h, seq).thenExecute(() -> {
			h.assertValueEqual(40, mood(h, v[0]).score(), "from 50 a third of the way to 20");
			end(h);
		});
	}

	// ---- what happens ------------------------------------------------------------------------------

	/** A villager dies: its friend and its child grieve by name, a stranger does not, and at the next dawn their moods fall. */
	@GameTest(environment = "villageheart-gametest:mood_grief", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void aDeathMakesAFriendAndItsFamilyGrieve(GameTestHelper h) {
		@SuppressWarnings("unchecked") List<Villager>[] v = new List[1]; // the one that dies, its friend, its child, a stranger
		String[] name = new String[1];
		GameTestSequence seq = scene(h, 0, 0, 0).thenExecute(() -> {
			start(h);
			v[0] = NeedsTestSupport.spawn(h, 4);
			Villager dead = v[0].get(0), friend = v[0].get(1), child = v[0].get(2);
			name[0] = PeopleBook.name(dead);
			PeopleSystem.census(server(h), village(h));
			long day = PeopleBook.day(server(h));
			PeopleBook.update(server(h), p -> p.born(child.getUUID(), PeopleBook.name(child), List.of(dead.getUUID()), day)
					.withScore(dead.getUUID(), friend.getUUID(), 45, day));
			dead.kill(h.getLevel());
		}).thenWaitUntil(() -> h.assertTrue(village(h).people().remembered(v[0].get(0).getUUID()).isPresent(), "the dead one is remembered"))
				.thenExecute(() -> {
					h.assertValueEqual(new MoodReason(MoodKind.FRIEND_DIED, Balance.MOOD_FRIEND_DIED, List.of(name[0])),
							mustHave(h, v[0].get(1), MoodKind.FRIEND_DIED), "the friend's grief");
					h.assertValueEqual(new MoodReason(MoodKind.FAMILY_DIED, Balance.MOOD_FAMILY_DIED, List.of(name[0])),
							mustHave(h, v[0].get(2), MoodKind.FAMILY_DIED), "the child's grief");
				});
		toDawn(h, seq).thenExecute(() -> {
			h.assertValueEqual(45, mood(h, v[0].get(1)).score(), "the friend: from 50 a third of the way to 35");
			h.assertValueEqual(42, mood(h, v[0].get(2)).score(), "the child: from 50 a third of the way to 25");
			h.assertValueEqual(50, mood(h, v[0].get(3)).score(), "the stranger");
			end(h);
		});
	}

	/** Everyone is glad of a won raid and of no other; the whole mood book reads back from disk the same. */
	@GameTest(environment = "villageheart-gametest:mood_raid", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void onlyAWonRaidGladdensAndMoodSurvivesAReload(GameTestHelper h) {
		@SuppressWarnings("unchecked") List<Villager>[] v = new List[1];
		RaidFacts[] facts = {RaidFacts.NONE};
		GameTestSequence seq = scene(h, 0, 0, 0).thenExecute(() -> {
			start(h);
			v[0] = NeedsTestSupport.spawn(h, 2);
			VillageRaids.setSourceForTest((level, village) -> facts[0]);
		});
		seq = raid(h, seq, facts, 7, RaidOutcome.LOSS).thenExecute(() -> {
			for (Villager x : v[0]) h.assertTrue(reason(h, x, MoodKind.RAID_WON).isEmpty(), "a lost raid gladdens nobody: " + mood(h, x));
		});
		seq = raid(h, seq, facts, 8, RaidOutcome.VICTORY).thenExecute(() -> {
			for (Villager x : v[0]) h.assertValueEqual(Balance.MOOD_RAID_WON, mustHave(h, x, MoodKind.RAID_WON).points(), "the won raid");
			eat(h);
		});
		toDawn(h, seq).thenExecute(() -> {
			MoodBook now = book(h);
			h.assertTrue(now.of(v[0].get(0).getUUID()).score() != Balance.MOOD_START, "the dawn moved the mood: " + now);
			try {
				h.assertValueEqual(now, VillageTestSupport.reload(server(h)).mood(), "the saved moods");
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			end(h);
		});
	}

	/** A raid inside the claim with this id begins and ends with {@code outcome} (pictured raid: no raiders). */
	private static GameTestSequence raid(GameTestHelper h, GameTestSequence seq, RaidFacts[] facts, int id, RaidOutcome outcome) {
		return seq.thenExecute(() -> facts[0] = new RaidFacts(true, id, false, false, false, false, true, 1, 1, 0, 1, false, false))
				.thenWaitUntil(() -> h.assertTrue(village(h).threats().raid().isPresent(), "the raid is tracked"))
				.thenExecute(() -> facts[0] = new RaidFacts(true, id, false, false, outcome == RaidOutcome.VICTORY, outcome == RaidOutcome.LOSS, true, 0, 0, 1,
						1, false, true))
				.thenWaitUntil(() -> {
					h.assertTrue(village(h).threats().raid().isEmpty(), "the raid ended");
					h.assertValueEqual(outcome, village(h).threats().lastRaid().orElseThrow().outcome(), "how it ended");
				});
	}

	// ---- what mood does ----------------------------------------------------------------------------

	/**
	 * A Joyful worker out-works a Miserable one at the same job: the same lumberjack fells a tree at mood 90 (x1.10: 40 / 1.1 = 36.4 ticks a log
	 * with a stone axe) and then at mood 10 (x0.90: 44.4 ticks a log).
	 */
	@GameTest(environment = "villageheart-gametest:mood_work", structure = YARD, skyAccess = true, maxTicks = 6000)
	public void aJoyfulWorkerOutWorksAMiserableOne(GameTestHelper h) {
		WorkerTestSupport.begin(h);
		LumberTestSupport.Watcher w = new LumberTestSupport.Watcher();
		h.onEachTick(() -> w.sample(h));
		BlockPos[] spots = {new BlockPos(3, 0, 12), new BlockPos(3, 0, 20)};
		@SuppressWarnings("unchecked") Set<BlockPos>[] logs = new Set[] {Set.of(), Set.of()}; // never null: a failed step does not stop the next one
		Villager[] v = new Villager[1];
		double[] joyful = new double[1];
		GameTestSequence seq = LumberTestSupport.scene(h, false, true).thenExecute(() -> {
			NeedsTestSupport.sweepVillagers(h);
			LumberTestSupport.putInChest(h, LumberTestSupport.chest(), 0, LumberTestSupport.axe(ToolTier.STONE));
			MoodSwitch.live = true;
			PeopleGameTests.morning(h);
			v[0] = LumberTestSupport.hire(h, LumberTestSupport.spawnSpot());
			setScore(h, v[0], 90);
			h.assertValueEqual(MoodBand.JOYFUL, mood(h, v[0]).band(), "band");
			h.assertValueEqual(1.10, NeedsTestSupport.needs(v[0]).speed(), "a Joyful worker's speed");
			logs[0] = LumberTestSupport.logsOf(h, LumberTestSupport.growOak(h, spots[0], 2L));
			w.start(h, logs[0]);
		});
		seq = seq.thenWaitUntil(() -> h.assertValueEqual(0, LumberTestSupport.standing(h, logs[0]), "logs of tree 0 left"));
		seq = seq.thenExecute(() -> {
			joyful[0] = mean(h, w.gaps());
			h.assertTrue(Math.abs(joyful[0] - 40.0 / 1.10) <= 1.0, "mean gap " + joyful[0] + ", expected 36.4");
			setScore(h, v[0], 10);
			h.assertValueEqual(MoodBand.MISERABLE, mood(h, v[0]).band(), "band");
			h.assertValueEqual(0.90, NeedsTestSupport.needs(v[0]).speed(), "a Miserable worker's speed");
			logs[1] = LumberTestSupport.logsOf(h, LumberTestSupport.growOak(h, spots[1], 3L));
			w.start(h, logs[1]);
		});
		seq = seq.thenWaitUntil(() -> h.assertValueEqual(0, LumberTestSupport.standing(h, logs[1]), "logs of tree 1 left"));
		seq.thenExecute(() -> {
			double miserable = mean(h, w.gaps());
			h.assertTrue(Math.abs(miserable - 40.0 / 0.90) <= 1.0, "mean gap " + miserable + ", expected 44.4");
			h.assertTrue(joyful[0] < miserable, "the Joyful one fells faster: " + joyful[0] + " < " + miserable);
			VillageTestSupport.done(h);
			WorkerTestSupport.end(h);
		});
	}

	private static double mean(GameTestHelper h, List<Long> gaps) {
		log("mood_work gaps " + gaps);
		h.assertTrue(gaps.size() >= 2, "enough logs to measure: " + gaps);
		return gaps.stream().mapToLong(Long::longValue).average().orElseThrow();
	}

	/**
	 * Three adults are ready. The two standing side by side are the nearest pair, but one of them is miserable: the dawn picks the two happy
	 * ones. Their baby makes both parents glad.
	 */
	@GameTest(environment = "villageheart-gametest:mood_parents", structure = YARD, skyAccess = true, maxTicks = 4000)
	public void theHappiestReadyPairGetsTheBirth(GameTestHelper h) {
		Villager[] v = new Villager[3]; // happy, miserable beside it, happy across the room
		GameTestSequence seq = scene(h, 4, 0, 32).thenExecute(() -> {
			start(h);
			NeedsOverride.growthEnabled = true;
			v[0] = adult(h, HOUSE1, 1, 0);
			v[1] = adult(h, HOUSE1, 1, 1);
			v[2] = adult(h, HOUSE1, 3, 3);
			for (int i = 0; i < 3; i++) home(h, v[i], bedHead(HOUSE1, i));
			housingNow(h);
			setScore(h, v[0], 85);
			setScore(h, v[1], 10);
			setScore(h, v[2], 85);
		});
		seq = toDawn(h, seq).thenExecute(() -> {
			GrowthStats.Dawn d = GrowthStats.lastDawn();
			h.assertTrue(d != null && d.reason() == Reason.LICENSED, "the dawn licensed a pair: " + describe(h));
			var pair = licence(h).orElseThrow(() -> h.assertionException("a licence exists")).pair();
			h.assertTrue(pair.contains(v[0].getUUID()) && pair.contains(v[2].getUUID()), "the two happy ones: " + pair + " of " + book(h));
		});
		seq = BuildingTestSupport.awaitWithin(h, seq, 1500, "the baby", () -> h.assertTrue(!babies(h).isEmpty(), "no baby yet: " + describe(h)));
		seq.thenExecute(() -> {
			String baby = PeopleBook.name(babies(h).get(0));
			for (int i : new int[] {0, 2}) {
				h.assertValueEqual(new MoodReason(MoodKind.NEW_BABY, Balance.MOOD_NEW_BABY, List.of(baby)), mustHave(h, v[i], MoodKind.NEW_BABY),
						"parent " + i);
			}
			h.assertTrue(reason(h, v[1], MoodKind.NEW_BABY).isEmpty(), "not the third one");
			end(h);
		});
	}

	// ---- the Heart book ------------------------------------------------------------------------------

	private static PersonPage page(GameTestHelper h, UUID id) {
		return PersonPages.page(server(h), village(h), id, "").orElseThrow(() -> h.assertionException("no page for " + id));
	}

	private static VillageMood overview(GameTestHelper h) {
		return HeartSnapshotBuilder.build(HeartFacts.collect(server(h)).orElseThrow(), Rank.VISITOR).overview().mood();
	}

	/** The page and the snapshot say what {@link Moods} says, for these villagers. */
	private static void assertShown(GameTestHelper h, List<Villager> living) {
		for (Villager v : living) h.assertValueEqual(Optional.of(MoodView.of(mood(h, v))), page(h, v.getUUID()).mood(), "the mood on the page of " + PeopleBook.name(v));
		h.assertValueEqual(Moods.village(server(h), village(h)), overview(h), "the village's mood in the snapshot");
	}

	/**
	 * The Heart book carries the server's moods: the page of someone without a job and of a baby has the score and its reasons, the snapshot the
	 * average and the most common complaint, before and after a dawn moved them. A villager that died is remembered without a mood.
	 */
	@GameTest(environment = "villageheart-gametest:mood_heart_book", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void theHeartBookCarriesTheMoods(GameTestHelper h) {
		@SuppressWarnings("unchecked") List<Villager>[] v = new List[1]; // the one that dies, its friend, a baby
		GameTestSequence seq = scene(h, 0, 0, 0).thenExecute(() -> {
			start(h);
			h.assertValueEqual(VillageMood.NONE, overview(h), "with nobody in the village");
			v[0] = NeedsTestSupport.spawn(h, 3);
			v[0].get(2).setAge(-24000);
			PeopleSystem.census(server(h), village(h));
			long day = PeopleBook.day(server(h));
			PeopleBook.update(server(h), p -> p.withScore(v[0].get(0).getUUID(), v[0].get(1).getUUID(), 45, day));
			eat(h);
			assertShown(h, v[0]);
			h.assertValueEqual(Balance.MOOD_START, overview(h).average().orElse(-1), "nobody's mood has moved yet");
			h.assertValueEqual(Optional.of(new VillageMood.Complaint(MoodKind.MISSED_DINNER, 3)), overview(h).complaint(), "all three went without dinner");
			h.assertTrue(page(h, v[0].get(2).getUUID()).mood().orElseThrow().reasons().contains(new MoodReason(MoodKind.MISSED_DINNER, Balance.MOOD_MISSED_ONE,
					List.of("1"))), "the baby's page says why");
			v[0].get(0).kill(h.getLevel());
		}).thenWaitUntil(() -> h.assertTrue(village(h).people().remembered(v[0].get(0).getUUID()).isPresent(), "the dead one is remembered"))
				.thenExecute(() -> {
					h.assertValueEqual(Optional.empty(), page(h, v[0].get(0).getUUID()).mood(), "the mood of the dead");
					h.assertTrue(page(h, v[0].get(1).getUUID()).mood().orElseThrow().reasons().stream().anyMatch(r -> r.kind() == MoodKind.FRIEND_DIED),
							"the friend's page has its grief");
				});
		toDawn(h, seq).thenExecute(() -> {
			assertShown(h, v[0].subList(1, 3));
			h.assertTrue(overview(h).average().orElseThrow() < Balance.MOOD_START, "the dawn lowered the average: " + overview(h));
			end(h);
		});
	}
}
