package dev.villageheart.core.worker;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.Ground;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;

/**
 * Livelier hired villagers (#94): each walks at its own speed, two passing walkers now and then stop and greet each other, and a villager
 * standing idle at its workstation fidgets. None of it is saved: the speed comes from the villager's id, the greeting cooldown and the
 * fidget timers are runtime only.
 */
public final class LivelyRules {
	private LivelyRules() {}

	// ---- walk speed

	/**
	 * The villager's walk pace factor, from 1 - {@link Balance#WALK_SPEED_SPREAD} to 1 + it, fixed by its seed (a villager's id,
	 * {@code WalkCosts.seedOf}): it walks at the base pace times this ({@link #speedSetting} turns it into Minecraft's speed setting).
	 */
	public static double speedFactor(long seed) {
		long h = mix(seed ^ 0x6A09E667F3BCC909L);
		double u = (h >>> 11) * 0x1.0p-53; // [0, 1)
		return 1 + Balance.WALK_SPEED_SPREAD * (2 * u - 1);
	}

	/**
	 * The speed setting that walks a villager at {@code pace} times the base pace: its square root. Minecraft moves a mob at about the square
	 * of its speed setting (the setting scales both the push and its length), so a setting of the factor itself would spread the paces twice
	 * as wide and slow the average walker down.
	 */
	public static double speedSetting(double pace) { return Math.sqrt(pace); }

	private static long mix(long h) {
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return h;
	}

	// ---- greeting

	/**
	 * One of two walkers that pass each other, as the greeting sees it.
	 *
	 * @param hired       a hired villager (a test may force one in)
	 * @param guard       a guard: guards never stop to greet
	 * @param alarmed     in shelter, panic, a raid or hiding
	 * @param onWalk      walking a route now (a {@code WalkTo} ticked this tick, not arrived)
	 * @param passing     stepping aside or waiting before a narrow stretch for an oncoming walker ({@code Passing})
	 * @param backingUp   backing up along its trail
	 * @param stalled     its walk is stalled (not moved a block for the stall time)
	 * @param lastGreetAt when it last greeted, {@link Long#MIN_VALUE} for never
	 */
	public record Greeter(boolean hired, boolean guard, boolean alarmed, boolean onWalk, boolean passing, boolean backingUp, boolean stalled,
			long lastGreetAt) {
		/** Free to greet now: hired, no guard, calm, walking, not passing, backing up or stalled, and the cooldown is over. */
		public boolean free(long now) {
			return hired && !guard && !alarmed && onWalk && !passing && !backingUp && !stalled && cooledDown(lastGreetAt, now);
		}
	}

	/** True when the two may stop and greet: both free to, within {@link Balance#GREET_RANGE} of each other. The chance is rolled apart. */
	public static boolean mayGreet(Greeter a, Greeter b, double distance, long now) {
		return distance <= Balance.GREET_RANGE && a.free(now) && b.free(now);
	}

	/** True when {@link Balance#GREET_COOLDOWN} ticks have passed since the villager last greeted (or it never did). */
	public static boolean cooledDown(long lastGreetAt, long now) {
		return lastGreetAt == Long.MIN_VALUE || now - lastGreetAt >= Balance.GREET_COOLDOWN;
	}

	/** The roll for one encounter, in [0, 1): they greet when it is under the chance ({@link Balance#GREET_CHANCE}, or a test's). */
	public static boolean greets(double roll, double chance) { return roll < chance; }

	/** How long a greeting stops both walkers: {@link Balance#GREET_TICKS_MIN} to {@link Balance#GREET_TICKS_MAX}, by a roll in [0, 1). */
	public static int greetTicks(double roll) { return between(Balance.GREET_TICKS_MIN, Balance.GREET_TICKS_MAX, roll); }

	private static int between(int lo, int hi, double roll) {
		int n = (int) Math.floor(Math.max(0, Math.min(0.999999, roll)) * (hi - lo + 1));
		return lo + n;
	}

	/**
	 * Encounters between walkers: two walkers within range count as one encounter from the first tick they are close until they have been
	 * apart for {@link #APART_TICKS}. The greeting's chance is rolled once per encounter.
	 */
	public static final class Encounters {
		/** Apart for longer than this, two walkers who come close again meet again. */
		public static final int APART_TICKS = 40;
		private final Map<Long, Long> lastClose = new HashMap<>();

		/** Two walkers (entity ids) are close at {@code now}: true when this starts a new encounter. */
		public boolean close(int a, int b, long now) {
			long key = ((long) Math.min(a, b) << 32) | (Math.max(a, b) & 0xFFFFFFFFL);
			Long last = lastClose.put(key, now);
			return last == null || now - last > APART_TICKS;
		}

		/** Forgets the pairs apart for longer than {@link #APART_TICKS}. */
		public void prune(long now) { lastClose.values().removeIf(t -> now - t > APART_TICKS); }

		public int size() { return lastClose.size(); }
	}

	// ---- fidget

	/** What a villager standing idle at its workstation does now and then. */
	public enum Fidget {
		/** Looks at a random spot near it. */
		LOOK,
		/** Steps to a free cell near its stand and back. */
		STEP
	}

	/** Ticks until the next fidget: {@link Balance#FIDGET_MIN} to {@link Balance#FIDGET_MAX}, by a roll in [0, 1). */
	public static int fidgetWait(double roll) { return between(Balance.FIDGET_MIN, Balance.FIDGET_MAX, roll); }

	/** Which fidget, by a roll in [0, 1): a look more often than a step. */
	public static Fidget fidgetKind(double roll) { return roll < 0.6 ? Fidget.LOOK : Fidget.STEP; }

	/** True when the fidget due at {@code dueAt} is due. */
	public static boolean fidgetDue(long now, long dueAt) { return now >= dueAt; }

	/**
	 * Where a fidget step from the stand (sx, sy, sz) goes, packed with {@link WalkMap#cell}: a road, bridge or ground cell at most
	 * {@link Balance#FIDGET_STEP} blocks from the stand each way, reached from it by moves that stay that near, that is not the stand and
	 * not {@code taken} (another villager stands there) and not in the way ({@link #inTheWay}: a doorway, a gap in a wall, or right before
	 * one), chosen by {@code roll} in [0, 1). {@link WalkMap#NONE} when there is none.
	 */
	public static long fidgetStep(WalkMap map, int sx, int sy, int sz, LongPredicate taken, double roll) {
		long stand = map.standCell(sx, sy, sz);
		if (stand == WalkMap.NONE) return WalkMap.NONE;
		int x0 = Trail.unpackX(stand), z0 = Trail.unpackZ(stand);
		Set<Long> seen = new HashSet<>();
		ArrayDeque<Long> open = new ArrayDeque<>();
		seen.add(stand);
		open.add(stand);
		List<Long> out = new ArrayList<>();
		int r = Balance.FIDGET_STEP;
		while (!open.isEmpty()) {
			long c = open.poll();
			if (c != stand && !taken.test(c) && !inTheWay(map, Trail.unpackX(c), Trail.unpackY(c), Trail.unpackZ(c))) out.add(c);
			map.moves(Trail.unpackX(c), Trail.unpackY(c), Trail.unpackZ(c), n -> {
				if (seen.contains(n)) return;
				int nx = Trail.unpackX(n), nz = Trail.unpackZ(n);
				if (Math.abs(nx - x0) > r || Math.abs(nz - z0) > r) return;
				Ground k = map.kind(nx, Trail.unpackY(n), nz);
				if (k != Ground.ROAD && k != Ground.BRIDGE && k != Ground.GROUND) return;
				seen.add(n);
				open.add(n);
			});
		}
		if (out.isEmpty()) return WalkMap.NONE;
		out.sort(null);
		return out.get((int) Math.floor(Math.max(0, Math.min(0.999999, roll)) * out.size()));
	}

	/**
	 * A cell a villager standing about would block: a door, a gate, a passage one wide (a gap in a wall: walls on two opposite sides, open on
	 * the other two), or a cell right beside one of those (a cook idling in the Kitchen doorway, or in front of it, blocks the other cook).
	 */
	static boolean inTheWay(WalkMap map, int x, int y, int z) {
		if (passage(map, x, y, z)) return true;
		for (int[] d : SIDES) if (passage(map, x + d[0], y, z + d[1])) return true;
		return false;
	}

	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private static boolean passage(WalkMap map, int x, int y, int z) {
		if (!map.isCell(x, y, z)) return false;
		Ground k = map.kind(x, y, z);
		if (k == Ground.DOOR || k == Ground.GATE) return true;
		boolean e = map.isCell(x + 1, y, z), w = map.isCell(x - 1, y, z), s = map.isCell(x, y, z + 1), n = map.isCell(x, y, z - 1);
		return (!e && !w && (s || n)) || (!s && !n && (e || w));
	}
}
