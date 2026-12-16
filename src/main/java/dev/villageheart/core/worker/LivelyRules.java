package dev.villageheart.core.worker;

import dev.villageheart.core.walk.WalkMap;
import java.util.function.LongPredicate;

/** Stub: livelier villagers (#94). */
public final class LivelyRules {
	private LivelyRules() {}

	public static double speedFactor(long seed) { return 1.0; }

	public record Greeter(boolean hired, boolean guard, boolean alarmed, boolean onWalk, boolean passing, boolean backingUp, boolean stalled, long lastGreetAt) {}

	public static boolean mayGreet(Greeter a, Greeter b, double distance, long now) { return false; }

	public static boolean cooledDown(long lastGreetAt, long now) { return false; }

	public static boolean greets(double roll, double chance) { return false; }

	public static int greetTicks(double roll) { return 0; }

	public static final class Encounters {
		public static final int APART_TICKS = 20;

		public boolean close(int a, int b, long now) { return false; }

		public void prune(long now) {}

		public int size() { return -1; }
	}

	public enum Fidget { LOOK, STEP }

	public static int fidgetWait(double roll) { return 0; }

	public static Fidget fidgetKind(double roll) { return Fidget.LOOK; }

	public static boolean fidgetDue(long now, long dueAt) { return false; }

	public static long fidgetStep(WalkMap map, int sx, int sy, int sz, LongPredicate taken, double roll) { return WalkMap.NONE; }
}
