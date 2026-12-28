package dev.villageheart.gametest;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * Chunks a GameTest force-loads (#107). {@code VillageTestSupport.reset} lets go of all of them, at the start and the end of every claim
 * test, so none stays loaded and ticking for the rest of the run, including those of a test that failed half way.
 */
public final class TestChunks {
	/**
	 * Loads a chunk and the ring round it as far as a force-load does, but does not simulate it: nothing ticks there until something
	 * else (the mod's own ticket) simulates it, and then at once, with no chunk or entity to read from disk. Not saved. The flags differ
	 * from every vanilla type (a ticket type is a record: an equal one would share vanilla's tickets).
	 */
	public static final TicketType LOADED = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
	/** {@code addTicketWithRadius} level 33 - 2 = 31, a force-load's level. */
	private static final int RADIUS = 2;

	private static final Set<Long> FORCED = new LinkedHashSet<>();
	private static final Set<Long> LOADED_ONLY = new LinkedHashSet<>();
	private static boolean registered;

	private TestChunks() {}

	/** Called from the gametest mod's initializer, before the registries freeze. */
	public static void register() {
		if (registered) return;
		Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath("villageheart-gametest", "test_loaded"), LOADED);
		registered = true;
	}

	public static void force(ServerLevel level, int cx, int cz) {
		level.setChunkForced(cx, cz, true);
		FORCED.add(ChunkPos.asLong(cx, cz));
	}

	/** See {@link #LOADED}. */
	public static void loadOnly(ServerLevel level, int cx, int cz) {
		if (LOADED_ONLY.add(ChunkPos.asLong(cx, cz))) level.getChunkSource().addTicketWithRadius(LOADED, new ChunkPos(cx, cz), RADIUS);
	}

	/** The chunk is loaded as far as a force-load would have it (entity-ticking once something simulates it), entities included. */
	public static boolean ready(ServerLevel level, int cx, int cz) {
		var chunk = level.getChunkSource().getChunkNow(cx, cz);
		return chunk != null && chunk.getFullStatus().isOrAfter(FullChunkStatus.ENTITY_TICKING) && level.areEntitiesLoaded(ChunkPos.asLong(cx, cz));
	}

	/**
	 * Lets this tick take as long as a tick of the real game (at most {@link #GAME_TICK_NANOS} more) while {@code ready} is false, doing the
	 * server's chunk work meanwhile. Chunks load on other threads in real time, and a GameTest server runs thousands of ticks a second, so a
	 * bound in ticks on a load can pass within a second (#152). For a wait in a test's setup only: it gives the load more real time.
	 */
	static void atGameSpeedUntil(ServerLevel level, java.util.function.BooleanSupplier ready) {
		long end = System.nanoTime() + GAME_TICK_NANOS;
		while (!ready.getAsBoolean() && System.nanoTime() < end) {
			if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(1_000_000L);
		}
	}

	private static final long GAME_TICK_NANOS = 50_000_000L;

	public static void releaseAll(ServerLevel level) {
		for (long key : FORCED) level.setChunkForced(ChunkPos.getX(key), ChunkPos.getZ(key), false);
		FORCED.clear();
		for (long key : LOADED_ONLY) level.getChunkSource().removeTicketWithRadius(LOADED, new ChunkPos(key), RADIUS);
		LOADED_ONLY.clear();
	}
}
