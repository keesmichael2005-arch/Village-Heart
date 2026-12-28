package dev.villageheart.gametest;

import static dev.villageheart.gametest.VillageWalkGameTests.WALK_YARD;
import static dev.villageheart.gametest.VillageWalkGameTests.fill;
import static dev.villageheart.gametest.VillageWalkGameTests.finish;
import static dev.villageheart.gametest.VillageWalkGameTests.floor;
import static dev.villageheart.gametest.VillageWalkGameTests.rel;
import static dev.villageheart.gametest.VillageWalkGameTests.ring;
import static dev.villageheart.gametest.VillageWalkGameTests.startScene;
import static dev.villageheart.gametest.VillageWalkGameTests.walker;
import static dev.villageheart.gametest.WorkerTestSupport.hireDirect;
import static dev.villageheart.gametest.WorkerTestSupport.spawnVillager;

import dev.villageheart.core.Balance;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.gametest.VillageWalkGameTests.Leg;
import dev.villageheart.worker.MeetAtBell;
import dev.villageheart.worker.MingleAtBell;
import dev.villageheart.worker.job.WalkTo;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Layer 2: livelier villagers (#92, #94, plan docs/plans/lively-villagers.md steps 2 and 6). Each scene is built on the empty
 * {@code walk_yard} structure in its own environment.
 *
 * <ul>
 *   <li>the bell meeting: four hired workers walk to their spots round the bell, then mill about near it (each moves, all stay within
 *       {@link Balance#MEET_RADIUS}, nothing changes hands, and two of them stand face to face), and a stroll due during a chat comes after it;
 *   <li>a greeting: two walkers passing on parallel paths stop, face each other, and both still arrive with no stall;
 *   <li>walk speed: two walkers with different speed factors take different times over the same 30-block road;
 *   <li>looking at passers-by: a walker passing a standing villager turns its head toward it while its body follows the path.
 * </ul>
 */
public class LivelyGameTests {
	/** A walker faces something when its head points within this many degrees of it. */
	static final float FACING_DEGREES = 45;

	/** The yaw (degrees, Minecraft's: 0 south, 90 west) from {@code a} toward {@code b}. */
	static float yawTo(Vec3 a, Vec3 b) {
		return (float) (Mth.atan2(b.z - a.z, b.x - a.x) * (180.0 / Math.PI)) - 90.0F;
	}

	/** How far (degrees) {@code a}'s head turns away from {@code b}. */
	static float headOff(Villager a, Villager b) { return Math.abs(Mth.wrapDegrees(yawTo(a.position(), b.position()) - a.getYHeadRot())); }

	static boolean faceEachOther(Villager a, Villager b) { return headOff(a, b) <= FACING_DEGREES && headOff(b, a) <= FACING_DEGREES; }

	static double flat(Villager v, Vec3 p) { return Math.hypot(v.getX() - p.x, v.getZ() - p.z); }

	// ---- the bell meeting (#92) -------------------------------------------------------------------------------------------------------

	/**
	 * How one villager mills about, observed each tick from its arrival. The two farthest spots it stood at, not its distance from where it
	 * arrived: a stroll starts anywhere and is at least {@code MeetingMingle.STROLL_MIN} (4) blocks long, so it can lead right past the
	 * arrival spot and still end 2 blocks from it (#123). And its own strolls: a walk to a cell (never to another villager) that began at
	 * least 3 blocks from where it ended and got to its cell; a villager pushed about by the others finishes none.
	 */
	static final class Milling {
		private final List<Vec3> spots = new ArrayList<>();
		private WalkTarget walk;
		private Vec3 from;
		double apart;
		int strolls;

		void observe(Villager v) {
			Vec3 p = v.position();
			for (Vec3 s : spots) apart = Math.max(apart, Math.hypot(p.x - s.x, p.z - s.z));
			spots.add(p);
			WalkTarget w = v.getBrain().getMemory(MemoryModuleType.WALK_TARGET).filter(t -> !(t.getTarget() instanceof EntityTracker)).orElse(null);
			if (w == walk) return;
			if (walk != null && flat(v, walk.getTarget().currentPosition()) < 1.0 && flat(v, from) >= 3.0) strolls++;
			walk = w;
			from = p;
		}

		@Override
		public String toString() { return strolls + " strolls, " + Math.round(apart * 100) / 100.0 + " blocks between its two farthest spots"; }
	}

	/** Ticks of the meeting watched after all four have arrived (plan step 2). */
	static final int MINGLE_TICKS = 600;

	/**
	 * Four hired workers, each carrying 2 bread (food it keeps: no deposit trip), start 16 blocks out from a bell on open grass at the meeting
	 * hour. Each walks to its own spot round the bell on the route planner and arrives ({@link MeetAtBell#arrived}). From there to
	 * {@link #MINGLE_TICKS} ticks after the last arrival each one finishes a stroll of its own ({@link Milling}: walked to its cell, not
	 * shoved there) and stands at two spots at least 3 blocks apart, none
	 * goes farther than {@link Balance#MEET_RADIUS} from the bell, and the bread is still where it was (vanilla's TradeWithVillager, left
	 * out, would throw food from one to another). At some tick during the meeting two of them stand within 2.5 blocks of each other, each
	 * looking at the other (vanilla's SocializeAtBell and the chat).
	 */
	@GameTest(environment = "villageheart-gametest:lively_meeting_mingle", structure = WALK_YARD, skyAccess = true, maxTicks = 1900)
	public void meetingVillagersMingle(GameTestHelper h) {
		BlockPos bell = new BlockPos(24, 0, 24);
		BlockPos[] starts = {new BlockPos(8, 0, 8), new BlockPos(40, 0, 8), new BlockPos(8, 0, 40), new BlockPos(40, 0, 40)};
		Villager[] v = new Villager[4];
		Vec3[] arrivedAt = new Vec3[4];
		Milling[] milling = {new Milling(), new Milling(), new Milling(), new Milling()};
		double[] farthest = new double[4];
		String[] farthestAt = new String[4];
		String[] faced = {null};
		boolean[] watch = {false};
		List<String> problems = new ArrayList<>();
		h.onEachTick(() -> {
			if (!watch[0]) return;
			Vec3 b = Vec3.atBottomCenterOf(h.absolutePos(bell));
			for (int i = 0; i < 4; i++) {
				if (v[i] == null) return;
				if (!v[i].getBrain().isActive(Activity.MEET) && problems.size() < 5) problems.add("@" + h.getTick() + " villager " + i + " not at the meeting: "
						+ v[i].getBrain().getActiveNonCoreActivity().map(Object::toString).orElse("none"));
				if (arrivedAt[i] == null) {
					if (MeetAtBell.arrived(h.getLevel(), v[i])) arrivedAt[i] = v[i].position();
					continue;
				}
				milling[i].observe(v[i]);
				double d = flat(v[i], b);
				if (d > farthest[i]) {
					farthest[i] = d;
					farthestAt[i] = "@" + h.getTick() + " " + rel(h, v[i]).toShortString();
				}
			}
			for (int i = 0; i < 4 && faced[0] == null; i++) for (int j = i + 1; j < 4 && faced[0] == null; j++) {
				if (arrivedAt[i] == null || arrivedAt[j] == null) continue;
				if (v[i].distanceTo(v[j]) <= 2.5 && faceEachOther(v[i], v[j])) faced[0] = i + " and " + j + " @" + h.getTick() + ", " + Math.round(v[i].distanceTo(v[j]) * 100) / 100.0 + " apart";
			}
		});
		GameTestSequence seq = startScene(h, () -> {
			WalkTo.setRouteAllForTest(false); // hired workers: their own brains walk them
			floor(h, 1, 1, 47, 47);
			ring(h, 0, 0, 48, 48, 1);
			h.getLevel().setBlock(h.absolutePos(bell), Blocks.BELL.defaultBlockState(), 3);
		});
		seq = seq.thenExecute(() -> {
			long day = h.getLevel().getDayTime() / Balance.DAY_TICKS;
			h.getLevel().setDayTime(day * Balance.DAY_TICKS + Balance.MEET_START);
			for (int i = 0; i < 4; i++) {
				v[i] = spawnVillager(h, starts[i]);
				hireDirect(h, v[i], JobType.FARMER, new BlockPos(2 + i, 0, 2));
				v[i].getInventory().addItem(new ItemStack(Items.BREAD, 2));
				v[i].getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(h.getLevel().dimension(), h.absolutePos(bell)));
				v[i].getBrain().setActiveActivityIfPossible(Activity.MEET);
			}
			watch[0] = true;
		});
		seq = seq.thenWaitUntil(() -> {
			for (int i = 0; i < 4; i++) h.assertTrue(arrivedAt[i] != null, "villager " + i + " on its way to the bell, at " + rel(h, v[i]).toShortString());
		});
		seq = seq.thenIdle(MINGLE_TICKS).thenExecute(() -> {
			h.assertTrue(problems.isEmpty(), "the meeting: " + problems);
			for (int i = 0; i < 4; i++) {
				h.assertTrue(milling[i].strolls >= 1, "villager " + i + " finishes a stroll of its own: " + milling[i]);
				h.assertTrue(milling[i].apart >= 3.0, "villager " + i + " mills about: " + milling[i]);
				h.assertTrue(farthest[i] <= Balance.MEET_RADIUS, "villager " + i + " stays near the bell: " + Math.round(farthest[i] * 10) / 10.0 + " blocks " + farthestAt[i]);
			}
		});
		// the chat comes when vanilla's SocializeAtBell picks it (1 in 100 a try, near the bell): watched on to the end of the meeting hour
		seq = seq.thenWaitUntil(() -> h.assertTrue(faced[0] != null, "no two villagers stood face to face yet"));
		seq.thenExecute(() -> {
			h.assertTrue(problems.isEmpty(), "the meeting: " + problems);
			for (int i = 0; i < 4; i++) {
				h.assertValueEqual(2, v[i].getInventory().countItem(Items.BREAD), "villager " + i + " still has its bread");
			}
			dev.villageheart.VillageHeart.LOG.info("[lively] meeting: {}, farthest {}, faced {}", java.util.Arrays.toString(milling),
					java.util.Arrays.toString(farthest), faced[0]);
			finish(h);
		});
	}

	/** A stroll that came due during a chat begins at most this many ticks after it (a hop on the spot is over by then). */
	static final int AFTER_CHAT_TICKS = 15;

	/**
	 * Two hired workers at the bell chat ({@code INTERACTION_TARGET} set, as vanilla's SocializeAtBell does), and while they stand chatting the
	 * next stroll of both comes due. The chat keeps them, and when it is over each begins its stroll within {@link #AFTER_CHAT_TICKS}. Before
	 * #123 the stroll was started in the chat, overwritten by it in the same tick, and the villager stood for another 6 to 15 seconds.
	 */
	@GameTest(environment = "villageheart-gametest:lively_stroll_after_chat", structure = WALK_YARD, skyAccess = true, maxTicks = 1000)
	public void aStrollDueDuringAChatComesAfterIt(GameTestHelper h) {
		BlockPos bell = new BlockPos(24, 0, 24);
		Villager[] v = new Villager[2];
		long[] dueAt = {-1}, chatEnd = {-1};
		long[] strollAt = {-1, -1};
		h.onEachTick(() -> {
			if (v[1] == null || !MeetAtBell.arrived(h.getLevel(), v[0]) || !MeetAtBell.arrived(h.getLevel(), v[1])) return;
			boolean chat = MingleAtBell.chatting(v[0]) || MingleAtBell.chatting(v[1]);
			if (dueAt[0] < 0) {
				if (chat && v[0].distanceTo(v[1]) <= 2.5) {
					dueAt[0] = h.getTick();
					for (Villager x : v) MingleAtBell.setStrollDueForTest(x, h.getLevel().getGameTime());
				} else if (!chat && !v[0].getBrain().hasMemoryValue(MemoryModuleType.INTERACTION_TARGET)) {
					v[0].getBrain().setMemory(MemoryModuleType.INTERACTION_TARGET, v[1]);
				}
				return;
			}
			if (chat) return;
			if (chatEnd[0] < 0) chatEnd[0] = h.getTick();
			for (int i = 0; i < 2; i++) if (strollAt[i] < 0 && v[i].getBrain().getMemory(MemoryModuleType.WALK_TARGET)
					.filter(t -> !(t.getTarget() instanceof EntityTracker)).isPresent()) strollAt[i] = h.getTick();
		});
		GameTestSequence seq = startScene(h, () -> {
			WalkTo.setRouteAllForTest(false);
			floor(h, 1, 1, 47, 47);
			ring(h, 0, 0, 48, 48, 1);
			h.getLevel().setBlock(h.absolutePos(bell), Blocks.BELL.defaultBlockState(), 3);
		});
		seq = seq.thenExecute(() -> {
			long day = h.getLevel().getDayTime() / Balance.DAY_TICKS;
			h.getLevel().setDayTime(day * Balance.DAY_TICKS + Balance.MEET_START);
			for (int i = 0; i < 2; i++) {
				v[i] = spawnVillager(h, new BlockPos(i == 0 ? 20 : 28, 0, 24));
				hireDirect(h, v[i], JobType.FARMER, new BlockPos(2 + i, 0, 2));
				MingleAtBell.setStrollDueForTest(v[i], Long.MAX_VALUE); // none until the chat
				v[i].getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(h.getLevel().dimension(), h.absolutePos(bell)));
				v[i].getBrain().setActiveActivityIfPossible(Activity.MEET);
			}
		});
		seq = seq.thenWaitUntil(() -> h.assertTrue(chatEnd[0] >= 0, "the two chat at the bell, and the chat ends"));
		seq.thenIdle(AFTER_CHAT_TICKS).thenExecute(() -> {
			for (int i = 0; i < 2; i++) h.assertTrue(strollAt[i] >= 0, "villager " + i + " begins the stroll that came due in the chat within "
					+ AFTER_CHAT_TICKS + " ticks of its end (due @" + dueAt[0] + ", chat over @" + chatEnd[0] + ")");
			dev.villageheart.VillageHeart.LOG.info("[lively] stroll after a chat: due @{}, chat over @{}, strolls @{} and @{}", dueAt[0], chatEnd[0], strollAt[0], strollAt[1]);
			finish(h);
		});
	}

	// ---- greeting, speed and looking (#94) --------------------------------------------------------------------------------------------

	/** Two walkers walked at once by their own {@link WalkTo}s, each tick, until both arrive. */
	static final class Two {
		final Villager[] v = new Villager[2];
		final WalkTo[] walk = {new WalkTo(), new WalkTo()};
		final Leg[] leg = {new Leg(), new Leg()};
		final boolean[] done = new boolean[2];
		final long[] took = {-1, -1};
		long t0;

		GameTestSequence walk(GameTestHelper h, GameTestSequence seq, BlockPos toA, BlockPos toB, Runnable eachTick) {
			seq = seq.thenExecute(() -> {
				t0 = h.getLevel().getGameTime();
				walk[0].begin(h.absolutePos(toA), 1.5, t0);
				walk[1].begin(h.absolutePos(toB), 1.5, t0);
			});
			return seq.thenWaitUntil(() -> {
				long now = h.getLevel().getGameTime();
				for (int i = 0; i < 2; i++) {
					if (done[i]) continue;
					WalkTo.State st = walk[i].tick(v[i], now);
					leg[i].observe(h, v[i], st, walk[i]);
					h.assertTrue(leg[i].gaveUp.isEmpty(), "walker " + i + " gave up (a stall: the stuck chat) " + leg[i].gaveUp);
					if (st == WalkTo.State.ARRIVED) {
						done[i] = true;
						took[i] = now - t0;
						v[i].getNavigation().stop();
					}
				}
				eachTick.run();
				h.assertTrue(done[0] && done[1], "walking: at " + rel(h, v[0]).toShortString() + " and " + rel(h, v[1]).toShortString());
			});
		}
	}

	/**
	 * Two walkers go opposite ways along parallel lines two blocks apart over open grass, (10, 19) to (50, 19) and (50, 21) to (10, 21), with
	 * the greeting forced ({@code WalkTo.setLivelyForTest}, chance 1). As they pass within {@link Balance#GREET_RANGE} both stop greeting
	 * ({@link WalkTo#greeting}) for {@link Balance#GREET_TICKS_MIN} to {@link Balance#GREET_TICKS_MAX} ticks, standing (under half a block
	 * moved) and facing each other, then walk on, and both arrive: the stop never counts as a stall (no stuck chat, never unreachable).
	 */
	@GameTest(environment = "villageheart-gametest:lively_greet_pass", structure = WALK_YARD, skyAccess = true, maxTicks = 1200)
	public void passingWalkersStopAndGreet(GameTestHelper h) {
		Two two = new Two();
		long[] greetFrom = {-1, -1}, greetTo = {-1, -1};
		Vec3[] greetAt = new Vec3[2];
		double[] greetMoved = new double[2];
		boolean[] faced = new boolean[1];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 60, 40);
			ring(h, 0, 0, 61, 41, 1);
		});
		seq = seq.thenExecute(() -> {
			two.v[0] = walker(h, new BlockPos(10, 0, 19));
			two.v[1] = walker(h, new BlockPos(50, 0, 21));
			for (Villager x : two.v) WalkTo.setLivelyForTest(x, 1.0, 1.0);
		});
		seq = two.walk(h, seq, new BlockPos(50, 0, 19), new BlockPos(10, 0, 21), () -> {
			long now = h.getLevel().getGameTime();
			for (int i = 0; i < 2; i++) {
				boolean g = WalkTo.greeting(two.v[i]);
				if (g && greetFrom[i] < 0) {
					greetFrom[i] = now;
					greetAt[i] = two.v[i].position();
				}
				if (g) {
					greetTo[i] = now;
					greetMoved[i] = Math.max(greetMoved[i], flat(two.v[i], greetAt[i]));
				}
			}
			if (WalkTo.greeting(two.v[0]) && WalkTo.greeting(two.v[1]) && now - Math.max(greetFrom[0], greetFrom[1]) >= 10
					&& faceEachOther(two.v[0], two.v[1])) faced[0] = true;
		});
		seq.thenExecute(() -> {
			for (int i = 0; i < 2; i++) {
				h.assertTrue(greetFrom[i] >= 0, "walker " + i + " greeted");
				long len = greetTo[i] - greetFrom[i] + 1;
				h.assertTrue(len >= Balance.GREET_TICKS_MIN - 2 && len <= Balance.GREET_TICKS_MAX + 2, "walker " + i + " greeted for " + len + " ticks");
				h.assertTrue(greetMoved[i] < 0.5, "walker " + i + " stood while greeting: moved " + greetMoved[i]);
			}
			h.assertTrue(Math.abs(greetFrom[0] - greetFrom[1]) <= 2, "both stopped together: " + greetFrom[0] + ", " + greetFrom[1]);
			h.assertTrue(faced[0], "they faced each other while greeting");
			dev.villageheart.VillageHeart.LOG.info("[lively] greeting: from {} to {}, walks took {} and {} ticks", greetFrom[0] - two.t0, greetTo[0] - two.t0,
					two.took[0], two.took[1]);
			finish(h);
		});
	}

	/**
	 * The same 30-block cobblestone road, (10, 20) to (40, 20), walked first by a walker at speed factor 1 - {@link Balance#WALK_SPEED_SPREAD}
	 * and then by one at 1 + the spread ({@code WalkTo.setLivelyForTest}, no greeting). The faster one arrives in clearly fewer ticks: at
	 * least 8 % fewer (the paces differ by 17 %; measured 244 against 193 ticks).
	 */
	@GameTest(environment = "villageheart-gametest:lively_speed_pair", structure = WALK_YARD, skyAccess = true, maxTicks = 1500)
	public void walkersWithTheirOwnSpeedArriveAtDifferentTicks(GameTestHelper h) {
		double slow = 1 - Balance.WALK_SPEED_SPREAD, fast = 1 + Balance.WALK_SPEED_SPREAD;
		long[] took = {-1, -1};
		Villager[] v = new Villager[1];
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 50, 40);
			ring(h, 0, 0, 51, 41, 1);
			fill(h, 5, -1, 20, 45, -1, 20, Blocks.COBBLESTONE);
		});
		for (int k = 0; k < 2; k++) {
			int i = k;
			seq = seq.thenExecute(() -> {
				if (v[0] != null) v[0].discard();
				v[0] = walker(h, new BlockPos(10, 0, 20));
				WalkTo.setLivelyForTest(v[0], i == 0 ? slow : fast, 0.0);
				h.assertTrue(Math.abs(WalkTo.speedFactor(v[0]) - (i == 0 ? slow : fast)) < 1e-9, "the walker's speed factor");
			}).thenIdle(5);
			long[] t = {-1};
			seq = Walk3dGameTests.walk(h, seq, v, null, new WalkTo(), new BlockPos(40, 0, 20), new Leg(), t, "speed " + (i == 0 ? slow : fast));
			seq = seq.thenExecute(() -> took[i] = t[0]);
		}
		seq.thenExecute(() -> {
			dev.villageheart.VillageHeart.LOG.info("[lively] speed: factor {} took {} ticks, factor {} took {}", slow, took[0], fast, took[1]);
			h.assertTrue(took[0] > 0 && took[1] > 0, "both arrived: " + took[0] + ", " + took[1]);
			h.assertTrue(took[0] - took[1] >= 0.08 * took[0], "the faster walker arrives sooner: " + took[0] + " against " + took[1] + " ticks");
			finish(h);
		});
	}

	/**
	 * A walker goes along a cobblestone road, (10, 20) to (40, 20), past a villager standing still 3 blocks off it at (25, 23). While the
	 * villager is within {@link Balance#WALK_LOOK_RANGE} and at least 25 degrees off the walker's body (its way ahead), the walker's head points
	 * at it (within 15 degrees) at some tick: the head turns to the passer-by while the body keeps to the road.
	 */
	@GameTest(environment = "villageheart-gametest:lively_look_passer", structure = WALK_YARD, skyAccess = true, maxTicks = 800)
	public void aWalkerTurnsItsHeadToAVillagerItPasses(GameTestHelper h) {
		Villager[] v = new Villager[1];
		Villager[] stander = new Villager[1];
		String[] turned = {null};
		double[] bestOff = {999};
		h.onEachTick(() -> {
			if (v[0] == null || stander[0] == null || turned[0] != null) return;
			Villager w = v[0], s = stander[0];
			if (w.distanceTo(s) > Balance.WALK_LOOK_RANGE) return;
			float to = yawTo(w.position(), s.position());
			float offBody = Math.abs(Mth.wrapDegrees(to - w.yBodyRot)), offHead = Math.abs(Mth.wrapDegrees(to - w.getYHeadRot()));
			if (offBody < 25) return;
			bestOff[0] = Math.min(bestOff[0], offHead);
			if (offHead <= 15) turned[0] = "@" + h.getTick() + " body " + Math.round(offBody) + " degrees off, head " + Math.round(offHead);
		});
		GameTestSequence seq = startScene(h, () -> {
			floor(h, 1, 1, 50, 40);
			ring(h, 0, 0, 51, 41, 1);
			fill(h, 5, -1, 20, 45, -1, 20, Blocks.COBBLESTONE);
		});
		seq = seq.thenExecute(() -> {
			stander[0] = spawnVillager(h, new BlockPos(25, 0, 23));
			stander[0].setNoAi(true);
			v[0] = walker(h, new BlockPos(10, 0, 20));
			WalkTo.setLivelyForTest(v[0], 1.0, 0.0);
		}).thenIdle(5);
		long[] t = {-1};
		seq = Walk3dGameTests.walk(h, seq, v, null, new WalkTo(), new BlockPos(40, 0, 20), new Leg(), t, "past a villager");
		seq.thenExecute(() -> {
			h.assertTrue(turned[0] != null, "the walker never turned its head to the villager it passed (closest " + Math.round(bestOff[0]) + " degrees)");
			dev.villageheart.VillageHeart.LOG.info("[lively] look: {}", turned[0]);
			finish(h);
		});
	}
}
