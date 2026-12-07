package dev.villageheart.worker.walk;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.BlockedSpots;
import dev.villageheart.core.walk.PlanBudget;
import dev.villageheart.core.walk.WalkMap;
import dev.villageheart.world.VillageTicker;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The live walk maps, one per level: {@link WalkMap} pieces built where villagers walk (around each village Heart, and along a walk about to
 * be planned), dropped when their chunk unloads. A block change re-reads that column (the {@code ServerLevelWalkMapMixin} hook); a slow
 * sweep reads every held column again in turn and catches anything the hook missed. Not saved, and writes no log lines.
 */
public final class WalkMaps {
	private static final class LevelMap {
		final WalkMap map = new WalkMap();
		final BlockedSpots blocked = new BlockedSpots();
		/** Chunks to build a piece for, oldest first. */
		final LongLinkedOpenHashSet queue = new LongLinkedOpenHashSet();
		/** Chunks kept on the map around the Hearts: one that loads is queued. */
		final LongOpenHashSet wanted = new LongOpenHashSet();
		/** Columns changed since the last tick (packed x, z). */
		final LongLinkedOpenHashSet dirty = new LongLinkedOpenHashSet();
		long[] sweepKeys = new long[0];
		int sweepPiece;
		int sweepColumn;
		long piecesTick = Long.MIN_VALUE;
		int piecesBuilt;
	}

	private static final Map<ServerLevel, LevelMap> MAPS = new IdentityHashMap<>();
	private static final PlanBudget PLANS = new PlanBudget(Balance.WALK_PLANS_PER_TICK);

	private WalkMaps() {}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(WalkMaps::tick);
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			LevelMap m = MAPS.get(level);
			if (m == null) return;
			int cx = chunk.getPos().x, cz = chunk.getPos().z;
			m.map.drop(cx, cz);
			m.queue.remove(WalkMap.key(cx, cz));
		});
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			LevelMap m = MAPS.get(level);
			if (m == null) return;
			long k = WalkMap.key(chunk.getPos().x, chunk.getPos().z);
			if (m.wanted.contains(k)) m.queue.add(k);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> resetForTests());
	}

	/** Forgets every map, blocked spot and plan budget. */
	public static void resetForTests() {
		MAPS.clear();
		PLANS.reset();
	}

	private static LevelMap of(ServerLevel level) { return MAPS.computeIfAbsent(level, l -> new LevelMap()); }

	/** The level's walk map (empty until pieces are built). */
	public static WalkMap map(ServerLevel level) { return of(level).map; }

	/** The level's blocked spots (hops failed there). */
	public static BlockedSpots blocked(ServerLevel level) { return of(level).blocked; }

	/** True when a route may be planned this tick ({@link Balance#WALK_PLANS_PER_TICK} over all villagers); each true counts. */
	public static boolean takePlan(long now) { return PLANS.take(now); }

	/** The block-change hook: the column is read again on the next tick, when its piece is held. */
	public static void blockChanged(ServerLevel level, BlockPos pos) {
		LevelMap m = MAPS.get(level);
		if (m == null || !m.map.known(pos.getX(), pos.getZ())) return;
		m.dirty.add(BlockedSpots.column(pos.getX(), pos.getZ()));
	}

	/** Keeps the map around a village Heart: loaded chunks within {@link Balance#WALK_MAP_HEART_CHUNKS} that have no piece are queued. */
	public static void keepAround(ServerLevel level, int x, int z) {
		LevelMap m = of(level);
		int r = Balance.WALK_MAP_HEART_CHUNKS, cx0 = x >> 4, cz0 = z >> 4;
		for (int cz = cz0 - r; cz <= cz0 + r; cz++) for (int cx = cx0 - r; cx <= cx0 + r; cx++) {
			long k = WalkMap.key(cx, cz);
			m.wanted.add(k);
			if (!m.map.has(cx, cz) && level.hasChunk(cx, cz)) m.queue.add(k);
		}
	}

	/**
	 * Builds the missing pieces of the loaded chunks in the box, within this tick's piece budget ({@link Balance#WALK_MAP_PIECES_PER_TICK}).
	 *
	 * @return true when every loaded chunk in the box has its piece (the route can be planned now)
	 */
	public static boolean ensure(ServerLevel level, int minX, int minZ, int maxX, int maxZ) {
		LevelMap m = of(level);
		long now = level.getGameTime();
		for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
			if (m.map.has(cx, cz) || !level.hasChunk(cx, cz)) continue;
			if (!takePiece(m, now)) return false;
			build(level, m, cx, cz);
		}
		return true;
	}

	private static boolean takePiece(LevelMap m, long now) {
		if (now != m.piecesTick) {
			m.piecesTick = now;
			m.piecesBuilt = 0;
		}
		if (m.piecesBuilt >= Balance.WALK_MAP_PIECES_PER_TICK) return false;
		m.piecesBuilt++;
		return true;
	}

	private static void build(ServerLevel level, LevelMap m, int cx, int cz) {
		MapColumns.Piece p = MapColumns.readPiece(level, cx, cz);
		if (p != null) m.map.putPiece(cx, cz, p.y(), p.top(), p.id());
		m.queue.remove(WalkMap.key(cx, cz));
	}

	private static void tick(MinecraftServer server) {
		if (MAPS.isEmpty()) return;
		try (var t = VillageTicker.section()) {
			for (Map.Entry<ServerLevel, LevelMap> e : MAPS.entrySet()) tickLevel(e.getKey(), e.getValue());
		}
	}

	private static void tickLevel(ServerLevel level, LevelMap m) {
		long now = level.getGameTime();
		m.blocked.prune(now);
		// queued pieces
		while (!m.queue.isEmpty()) {
			long k = m.queue.firstLong();
			int cx = WalkMap.keyX(k), cz = WalkMap.keyZ(k);
			if (m.map.has(cx, cz) || !level.hasChunk(cx, cz)) {
				m.queue.removeFirstLong();
				continue;
			}
			if (!takePiece(m, now)) break;
			build(level, m, cx, cz);
		}
		// changed columns
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int n = 0; n < Balance.WALK_DIRTY_COLUMNS_PER_TICK && !m.dirty.isEmpty(); n++) {
			long c = m.dirty.removeFirstLong();
			int x = (int) (c >> 32), z = (int) c;
			MapColumns.update(level, m.map, x, z, pos);
		}
		// the slow sweep
		int budget = Balance.WALK_SWEEP_COLUMNS_PER_TICK;
		while (budget > 0) {
			if (m.sweepPiece >= m.sweepKeys.length) {
				m.sweepKeys = m.map.pieceKeys();
				m.sweepPiece = 0;
				m.sweepColumn = 0;
				if (m.sweepKeys.length == 0) break;
			}
			long k = m.sweepKeys[m.sweepPiece];
			int cx = WalkMap.keyX(k), cz = WalkMap.keyZ(k);
			if (!m.map.has(cx, cz)) {
				m.sweepPiece++;
				m.sweepColumn = 0;
				continue;
			}
			if (!level.hasChunk(cx, cz)) {
				m.map.drop(cx, cz); // unloaded without the event (it should not happen): unknown again
				m.sweepPiece++;
				m.sweepColumn = 0;
				continue;
			}
			while (budget > 0 && m.sweepColumn < 256) {
				int i = m.sweepColumn++;
				MapColumns.update(level, m.map, (cx << 4) | (i & 15), (cz << 4) | (i >> 4), pos);
				budget--;
			}
			if (m.sweepColumn >= 256) {
				m.sweepPiece++;
				m.sweepColumn = 0;
			}
		}
	}
}
