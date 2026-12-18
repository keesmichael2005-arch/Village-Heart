package dev.villageheart.gametest;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Chunks a GameTest force-loads (#107). {@code VillageTestSupport.reset} lets go of all of them, at the start and the end of every claim
 * test, so none stays loaded and ticking for the rest of the run, including those of a test that failed half way.
 */
public final class TestChunks {
	private static final Set<Long> FORCED = new LinkedHashSet<>();

	private TestChunks() {}

	public static void force(ServerLevel level, int cx, int cz) {
		level.setChunkForced(cx, cz, true);
		FORCED.add(ChunkPos.asLong(cx, cz));
	}

	public static void releaseAll(ServerLevel level) {
		for (long key : FORCED) level.setChunkForced(ChunkPos.getX(key), ChunkPos.getZ(key), false);
		FORCED.clear();
	}
}
