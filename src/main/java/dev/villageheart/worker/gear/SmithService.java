package dev.villageheart.worker.gear;

import dev.villageheart.core.VillageState;
import dev.villageheart.core.gear.GearNeed;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/**
 * The seam to M19's blacksmith (M19a plan 3.8). No service is registered in M19a, so workers always make their own tools; M19 registers one
 * that says whether the village has a hired blacksmith at a valid Smithy. While it serves, no new self-craft starts (apart from the
 * fallback of {@code SupplyRule}).
 */
public interface SmithService {
	/** The registered service, if any. Tests set and clear it. */
	Holder CURRENT = new Holder();

	final class Holder {
		private volatile Optional<SmithService> value = Optional.empty();

		public Optional<SmithService> get() { return value; }

		public void set(SmithService s) { value = Optional.ofNullable(s); }

		public void clear() { value = Optional.empty(); }
	}

	boolean serves(MinecraftServer server, VillageState village);

	/**
	 * Is a smith working towards {@code need} now: on a job, not stuck, able to work, and the stockpile can make it (#82)? While it is, a
	 * worker's fallback clock for that tool waits. False by default.
	 */
	default boolean busyWith(MinecraftServer server, VillageState village, GearNeed need) { return false; }

	/** Is a smith serving this village now? */
	static boolean servesNow(MinecraftServer server, VillageState village) {
		return CURRENT.get().map(s -> s.serves(server, village)).orElse(false);
	}

	/** Is a smith working towards {@code need} now? */
	static boolean busyNow(MinecraftServer server, VillageState village, GearNeed need) {
		return CURRENT.get().map(s -> s.busyWith(server, village, need)).orElse(false);
	}
}
