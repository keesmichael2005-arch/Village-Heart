package dev.villageheart.gametest;

import static dev.villageheart.gametest.LumberTestSupport.*;

import dev.villageheart.core.Rank;
import dev.villageheart.core.job.ToolTier;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import dev.villageheart.needs.NeedsSystem;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.people.PeopleSwitch;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Layer 2: villager lives (#132). Traits change work and food; relationships change work in a shared building; the life story records
 * what happens. Each test turns the people switch on ({@link PeopleSwitch#live}); the reset turns it off for every other test.
 */
public class PeopleGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	static void setTraits(GameTestHelper h, Villager v, Trait a, Trait b) {
		PeopleBook.update(h.getLevel().getServer(), p -> p.withTraits(v.getUUID(), Traits.of(a, b)));
		NeedsSystem.mirror(h.getLevel().getServer(), NeedsTestSupport.village(h));
	}

	/** Day time to today's 1000, today's dinner counted as served. */
	static long morning(GameTestHelper h) {
		long day = dev.villageheart.core.food.DinnerClock.dayIndex(h.getLevel().getDayTime());
		h.getLevel().setDayTime(day * 24000L + 1000);
		dev.villageheart.world.VillageClaims.data(h.getLevel().getServer()).setLastDinnerDay(day);
		return day;
	}

	private static double mean(List<Long> gaps) { return gaps.stream().mapToLong(Long::longValue).average().orElse(-1); }

	/**
	 * A Hard Worker out-works a Lazy one at the same job: the same lumberjack fells a tree as a Hard Worker (x1.10: 40 / 1.1 = 36.4 ticks a
	 * log with a stone axe) and then as a Lazy one (x0.90: 44.4 ticks a log).
	 */
	@GameTest(environment = "villageheart-gametest:people_hard_worker", structure = YARD, skyAccess = true, maxTicks = 6000)
	public void aHardWorkerOutWorksALazyOne(GameTestHelper h) {
		WorkerTestSupport.begin(h);
		LumberTestSupport.Watcher w = new LumberTestSupport.Watcher();
		h.onEachTick(() -> w.sample(h));
		BlockPos[] spots = {new BlockPos(3, 0, 12), new BlockPos(3, 0, 20)};
		@SuppressWarnings("unchecked") Set<BlockPos>[] logs = new Set[2];
		Villager[] v = new Villager[1];
		double[] hard = new double[1];
		GameTestSequence seq = scene(h, false, true).thenExecute(() -> {
			NeedsTestSupport.sweepVillagers(h);
			putInChest(h, chest(), 0, axe(ToolTier.STONE));
			PeopleSwitch.live = true;
			morning(h);
			v[0] = hire(h, spawnSpot());
			setTraits(h, v[0], Trait.HARD_WORKER, Trait.STURDY);
			h.assertValueEqual(1.10, NeedsTestSupport.needs(v[0]).speed(), "a Hard Worker's speed");
			BlockPos base = growOak(h, spots[0], 2L);
			logs[0] = logsOf(h, base);
			w.start(h, logs[0]);
		});
		seq = seq.thenWaitUntil(() -> h.assertValueEqual(0, standing(h, logs[0]), "logs of tree 0 left"));
		seq = seq.thenExecute(() -> {
			var gaps = w.gaps();
			hard[0] = mean(gaps);
			NeedsTestSupport.log("aHardWorkerOutWorksALazyOne hard: gaps " + gaps + ", mean " + hard[0]);
			h.assertTrue(gaps.size() >= 2, "enough logs to measure: " + gaps);
			h.assertTrue(Math.abs(hard[0] - 40.0 / 1.10) <= 1.0, "mean gap " + hard[0] + ", expected 36.4");
			setTraits(h, v[0], Trait.LAZY, Trait.STURDY);
			h.assertValueEqual(0.90, NeedsTestSupport.needs(v[0]).speed(), "a Lazy worker's speed");
			BlockPos base = growOak(h, spots[1], 3L);
			logs[1] = logsOf(h, base);
			w.start(h, logs[1]);
		});
		seq = seq.thenWaitUntil(() -> h.assertValueEqual(0, standing(h, logs[1]), "logs of tree 1 left"));
		seq.thenExecute(() -> {
			var gaps = w.gaps();
			double lazy = mean(gaps);
			NeedsTestSupport.log("aHardWorkerOutWorksALazyOne lazy: gaps " + gaps + ", mean " + lazy);
			h.assertTrue(gaps.size() >= 2, "enough logs to measure: " + gaps);
			h.assertTrue(Math.abs(lazy - 40.0 / 0.90) <= 1.0, "mean gap " + lazy + ", expected 44.4");
			h.assertTrue(hard[0] < lazy, "the Hard Worker fells faster: " + hard[0] + " < " + lazy);
			VillageTestSupport.done(h);
			WorkerTestSupport.end(h);
		});
	}

	/** A Glutton eats x1.2: the Overview's food days count it (two adults and 50 nutrition: 2.5 days, 2.2 with a Glutton). */
	@GameTest(environment = "villageheart-gametest:people_glutton", structure = YARD, skyAccess = true, maxTicks = 600)
	public void aGluttonsFoodDays(GameTestHelper h) {
		List<Villager>[] vs = new List[1];
		NeedsTestSupport.storageScene(h).thenExecute(() -> {
			NeedsTestHooks.disable();
			PeopleSwitch.live = true;
			NeedsTestSupport.putBread(h, 10); // 50 nutrition
			vs[0] = NeedsTestSupport.spawn(h, 2);
			for (Villager v : vs[0]) setTraits(h, v, Trait.STURDY, Trait.BRAVE);
		}).thenWaitUntil(() -> h.assertValueEqual(25, foodDaysTenths(h), "two plain eaters: 50 / 20 = 2.5 days"))
				.thenExecute(() -> setTraits(h, vs[0].get(0), Trait.GLUTTON, Trait.BRAVE))
				.thenWaitUntil(() -> h.assertValueEqual(22, foodDaysTenths(h), "a Glutton: 50 / 22 = 2.2 days"))
				.thenExecute(() -> setTraits(h, vs[0].get(0), Trait.LIGHT_EATER, Trait.BRAVE))
				.thenWaitUntil(() -> h.assertValueEqual(27, foodDaysTenths(h), "a Light Eater: 50 / 18 = 2.7 days"))
				.thenExecute(() -> VillageTestSupport.done(h)).thenSucceed();
	}

	static int foodDaysTenths(GameTestHelper h) {
		dev.villageheart.heart.HeartFacts.invalidate();
		var facts = dev.villageheart.heart.HeartFacts.collect(h.getLevel().getServer()).orElseThrow();
		return dev.villageheart.core.heart.HeartSnapshotBuilder.build(facts, Rank.OWNER).overview().foodDaysTenths();
	}

	static void setScore(GameTestHelper h, Villager a, Villager b, int score) {
		long day = PeopleBook.day(h.getLevel().getServer());
		PeopleBook.update(h.getLevel().getServer(), p -> p.withScore(a.getUUID(), b.getUUID(), score, day));
		NeedsSystem.mirror(h.getLevel().getServer(), NeedsTestSupport.village(h));
	}

	/**
	 * Two liked coworkers out-work two who dislike each other: the same two lumberjacks of one Lumber Camp at +50 (each x1.05: 38.1 ticks a
	 * log) and then at -50 (each x0.90: 44.4 ticks a log). Neutral traits for both, so only the team counts.
	 */
	@GameTest(environment = "villageheart-gametest:people_coworkers", structure = YARD, skyAccess = true, maxTicks = 6000)
	public void likedCoworkersOutWorkOnesWhoDislikeEachOther(GameTestHelper h) {
		WorkerTestSupport.begin(h);
		LumberTestSupport.Watcher w = new LumberTestSupport.Watcher();
		h.onEachTick(() -> w.sample(h));
		BlockPos[] spots = {new BlockPos(3, 0, 12), new BlockPos(3, 0, 20)};
		@SuppressWarnings("unchecked") Set<BlockPos>[] logs = new Set[2];
		Villager[] v = new Villager[2];
		double[] liked = new double[1];
		GameTestSequence seq = scene(h, true, true).thenExecute(() -> {
			NeedsTestSupport.sweepVillagers(h);
			putInChest(h, chest(), 0, axe(ToolTier.STONE));
			putInChest(h, chest2(), 0, axe(ToolTier.STONE));
			PeopleSwitch.live = true;
			morning(h);
			lightYard(h);
			v[0] = hire(h, spawnSpot());
			v[1] = hire(h, BuildingTestSupport.inside(CAMP, 3, 0, 2));
			for (Villager x : v) PeopleBook.update(h.getLevel().getServer(), p -> p.withTraits(x.getUUID(), Traits.of(Trait.STURDY, Trait.BRAVE)));
			setScore(h, v[0], v[1], 50);
			for (Villager x : v) h.assertValueEqual(1.05, NeedsTestSupport.needs(x).speed(), "a worker with a liked coworker");
			h.assertValueEqual(5, PeopleBook.team(NeedsTestSupport.village(h), v[0].getUUID()).percent(), "Team +5%");
			BlockPos base = growOak(h, spots[0], 2L);
			logs[0] = logsOf(h, base);
			w.start(h, logs[0]);
		});
		seq = seq.thenWaitUntil(() -> h.assertValueEqual(0, standing(h, logs[0]), "logs of tree 0 left; "
				+ status(h, v[0]) + " / " + status(h, v[1])));
		seq = seq.thenExecute(() -> {
			var gaps = w.gaps();
			liked[0] = mean(gaps);
			NeedsTestSupport.log("likedCoworkers liked: gaps " + gaps + ", mean " + liked[0]);
			h.assertTrue(gaps.size() >= 2, "enough logs to measure: " + gaps);
			setScore(h, v[0], v[1], -50);
			for (Villager x : v) h.assertValueEqual(0.90, NeedsTestSupport.needs(x).speed(), "a worker with a disliked coworker");
			h.assertValueEqual(-10, PeopleBook.team(NeedsTestSupport.village(h), v[0].getUUID()).percent(), "Team -10%");
			BlockPos base = growOak(h, spots[1], 3L);
			logs[1] = logsOf(h, base);
			w.start(h, logs[1]);
		});
		seq = seq.thenWaitUntil(() -> h.assertValueEqual(0, standing(h, logs[1]), "logs of tree 1 left"));
		seq.thenExecute(() -> {
			var gaps = w.gaps();
			double disliked = mean(gaps);
			NeedsTestSupport.log("likedCoworkers disliked: gaps " + gaps + ", mean " + disliked);
			h.assertTrue(gaps.size() >= 2, "enough logs to measure: " + gaps);
			h.assertTrue(liked[0] * 1.10 < disliked, "the liked pair fells faster: " + liked[0] + " vs " + disliked);
			VillageTestSupport.done(h);
			WorkerTestSupport.end(h);
		});
	}

	private static dev.villageheart.core.people.People book(GameTestHelper h) { return NeedsTestSupport.village(h).people(); }

	private static boolean told(GameTestHelper h, Villager v, dev.villageheart.core.people.StoryKind kind) {
		return book(h).person(v.getUUID()).map(p -> p.story().has(kind)).orElse(false);
	}

	/**
	 * A hire and a death write their entries: the hired lumberjack's story says so; when it dies it moves to the remembered with its cause,
	 * and its friend's story gets "a friend died".
	 */
	@GameTest(environment = "villageheart-gametest:people_story_hire_death", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void aHireAndADeathWriteTheStory(GameTestHelper h) {
		WorkerTestSupport.begin(h);
		Villager[] v = new Villager[2];
		scene(h, false, true).thenExecute(() -> {
			NeedsTestSupport.sweepVillagers(h);
			v[0] = hire(h, spawnSpot());
			v[1] = WorkerTestSupport.spawnVillager(h, BuildingTestSupport.inside(CAMP, 3, 0, 2));
			dev.villageheart.people.PeopleSystem.census(h.getLevel().getServer(), NeedsTestSupport.village(h));
			h.assertTrue(told(h, v[0], dev.villageheart.core.people.StoryKind.HIRED), "hired is in the story");
			h.assertValueEqual(java.util.List.of("lumberjack"), book(h).person(v[0].getUUID()).orElseThrow().story().entries().get(0).args(), "the job");
			long day = PeopleBook.day(h.getLevel().getServer());
			PeopleBook.update(h.getLevel().getServer(), p -> p.withScore(v[0].getUUID(), v[1].getUUID(), 45, day));
			v[0].kill(h.getLevel());
		}).thenWaitUntil(() -> h.assertTrue(book(h).remembered(v[0].getUUID()).isPresent(), "the dead lumberjack is remembered"))
				.thenExecute(() -> {
					var r = book(h).remembered(v[0].getUUID()).orElseThrow();
					h.assertValueEqual(dev.villageheart.core.people.StoryKind.DIED, r.person().story().entries().get(0).kind(), "the story ends with died");
					h.assertValueEqual("lumberjack", r.jobId(), "its last job");
					h.assertTrue(book(h).person(v[0].getUUID()).isEmpty(), "no longer among the living");
					h.assertTrue(told(h, v[1], dev.villageheart.core.people.StoryKind.FRIEND_DIED), "the friend is told");
					VillageTestSupport.done(h);
					WorkerTestSupport.end(h);
				});
	}

	/** A raid ending writes "survived a raid" for everyone in the claim, the guards' kills, and the guards fought together (+5 a pair). */
	@GameTest(environment = "villageheart-gametest:people_story_raid", structure = YARD, skyAccess = true, maxTicks = 600)
	public void aRaidWritesTheStory(GameTestHelper h) {
		List<Villager>[] vs = new List[1];
		NeedsTestSupport.storageScene(h).thenExecute(() -> {
			NeedsTestHooks.disable();
			PeopleSwitch.live = true;
			vs[0] = NeedsTestSupport.spawn(h, 2);
			var server = h.getLevel().getServer();
			dev.villageheart.people.PeopleSystem.census(server, NeedsTestSupport.village(h));
			dev.villageheart.people.PeopleHooks.raidKill(vs[0].get(0).getUUID());
			dev.villageheart.people.PeopleHooks.raidKill(vs[0].get(0).getUUID());
			dev.villageheart.people.PeopleHooks.raidEnded(server, NeedsTestSupport.village(h));
			for (Villager v : vs[0]) h.assertTrue(told(h, v, dev.villageheart.core.people.StoryKind.SURVIVED_RAID), "survived a raid");
			var kills = book(h).person(vs[0].get(0).getUUID()).orElseThrow().story().entries().stream()
					.filter(e -> e.kind() == dev.villageheart.core.people.StoryKind.RAID_KILLS).findFirst().orElseThrow();
			h.assertValueEqual(List.of("2"), kills.args(), "two raiders");
		}).thenExecute(() -> VillageTestSupport.done(h)).thenSucceed();
	}
}
