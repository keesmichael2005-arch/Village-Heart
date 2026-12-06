package dev.villageheart.worker.path;

import dev.villageheart.core.Balance;
import dev.villageheart.core.path.PathRibbon;
import dev.villageheart.core.path.RouteView;
import dev.villageheart.core.path.Terrain;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The ground columns of a level as the route planner sees them: the top block that is not leaves, read from the height map. A column is
 * a road when the village path map has it or it is a bridge (any block that is not natural ground, with water or open air under it).
 * Columns read are kept for {@link Balance#ROUTE_CACHE_TICKS}, so twenty villagers leaving at dawn read the ground once. Server thread only.
 */
final class RouteTerrain implements RouteView {
	private static final HashMap<Long, Integer> CACHE = new HashMap<>();
	private static ServerLevel cacheLevel;
	private static long cacheUntil;

	private final ServerLevel level;

	private RouteTerrain(ServerLevel level) { this.level = level; }

	static RouteTerrain of(ServerLevel level) {
		long now = level.getGameTime();
		if (cacheLevel != level || now > cacheUntil || now < cacheUntil - Balance.ROUTE_CACHE_TICKS) {
			CACHE.clear();
			cacheLevel = level;
			cacheUntil = now + Balance.ROUTE_CACHE_TICKS;
		}
		return new RouteTerrain(level);
	}

	/** Forget every column read (a test builds a new world under the same coordinates). */
	static void clearCache() {
		CACHE.clear();
		cacheLevel = null;
	}

	@Override
	public Terrain terrain(int x, int z) { return Terrain.values()[column(x, z) & 3]; }

	@Override
	public int height(int x, int z) { return (column(x, z) >> 2) + level.getMinY(); }

	private int column(int x, int z) {
		long key = BlockPos.asLong(x, 0, z);
		Integer known = CACHE.get(key);
		if (known != null) return known;
		int value = read(x, z);
		CACHE.put(key, value);
		return value;
	}

	private int encode(Terrain t, int y) { return ((Math.max(y, level.getMinY()) - level.getMinY()) << 2) | t.ordinal(); }

	private int read(int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) return encode(Terrain.BLOCKED, 0);
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
		if (top <= level.getMinY()) return encode(Terrain.BLOCKED, 0);
		BlockPos pos = new BlockPos(x, top, z);
		BlockState state = level.getBlockState(pos);
		if (state.getFluidState().is(FluidTags.WATER)) return encode(Terrain.WATER, top);
		if (!state.getFluidState().isEmpty()) return encode(Terrain.BLOCKED, top);
		if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Blocks.CACTUS) || state.is(Blocks.MAGMA_BLOCK)
				|| state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.FIRE)) {
			return encode(Terrain.BLOCKED, top);
		}
		VoxelShape shape = state.getCollisionShape(level, pos);
		if (!shape.isEmpty() && shape.max(net.minecraft.core.Direction.Axis.Y) > 1.0) return encode(Terrain.BLOCKED, top); // fence, wall, gate
		if (level.getBlockState(pos.above()).is(BlockTags.LEAVES) || level.getBlockState(pos.above(2)).is(BlockTags.LEAVES)) {
			return encode(Terrain.BLOCKED, top);
		}
		boolean road = VillagePaths.cells().contains(PathRibbon.pack(x, z)) || isBridge(state, pos);
		return encode(road ? Terrain.ROAD : Terrain.OPEN, top);
	}

	/**
	 * Anything that is not natural ground with water under it (a plank bridge, a slab walkway), or with open air for the five blocks under it
	 * (a bridge over a gap, never the roof of a room, which is at most four blocks above its floor).
	 */
	private boolean isBridge(BlockState top, BlockPos pos) {
		if (top.is(VillagePaths.NATURAL_GROUND)) return false;
		BlockState below = level.getBlockState(pos.below());
		if (below.getFluidState().is(FluidTags.WATER)) return true;
		for (int i = 1; i <= 5; i++) if (!level.getBlockState(pos.below(i)).isAir()) return false;
		return true;
	}
}
