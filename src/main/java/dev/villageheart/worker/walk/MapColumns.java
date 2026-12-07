package dev.villageheart.worker.walk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.walk.Top;
import dev.villageheart.core.walk.WalkMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Reads map columns from the world: the walk height (one above the top block that stops movement, leaves not counted, and a door or
 * fence gate counted as the floor it stands on) and what the top is ({@link Top}). The {@code villageheart:natural_ground} tag says what
 * natural terrain is; {@code villageheart:preferred_path} is always a road.
 */
final class MapColumns {
	public static final TagKey<Block> PREFERRED_PATH = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "preferred_path"));
	public static final TagKey<Block> NATURAL_GROUND = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "natural_ground"));

	/** The raw columns of one chunk, in {@link WalkMap#putPiece} order. */
	record Piece(short[] y, byte[] top, int[] id) {}

	private static final class Col {
		int y;
		Top top;
		boolean hollow;
		int id;
	}

	private MapColumns() {}

	/** The raw columns of a loaded chunk, or null when it is not loaded (the map never loads a chunk, nor keeps one loaded). */
	static Piece readPiece(ServerLevel level, int cx, int cz) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
		if (chunk == null) return null;
		short[] y = new short[256];
		byte[] top = new byte[256];
		int[] id = new int[256];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		Col col = new Col();
		for (int i = 0; i < 256; i++) {
			read(chunk, level.getMinY(), (cx << 4) | (i & 15), (cz << 4) | (i >> 4), pos, col);
			y[i] = (short) col.y;
			top[i] = WalkMap.encode(col.top, col.hollow);
			id[i] = col.id;
		}
		return new Piece(y, top, id);
	}

	/** Reads one column again into the map (a block changed there, or the sweep came by). */
	static void update(ServerLevel level, WalkMap map, int x, int z, BlockPos.MutableBlockPos pos) {
		if (!map.known(x, z)) return;
		LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return;
		Col col = new Col();
		read(chunk, level.getMinY(), x, z, pos, col);
		map.setColumn(x, z, col.y, col.top, col.hollow, col.id);
	}

	private static void read(LevelChunk c, int minY, int x, int z, BlockPos.MutableBlockPos p, Col out) {
		int topY = c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
		BlockState top = c.getBlockState(p.set(x, topY, z));
		// a door or a fence gate stands on its floor: the walk height is its bottom, and a hired villager opens it
		for (int k = 0; k < 3 && topY > minY && (top.getBlock() instanceof DoorBlock || top.getBlock() instanceof FenceGateBlock); k++) {
			topY--;
			top = c.getBlockState(p.set(x, topY, z));
		}
		out.y = topY + 1;
		out.id = BuiltInRegistries.BLOCK.getId(top.getBlock());
		out.hollow = false;
		if (topY < minY) {
			out.top = Top.CLOSED;
			return;
		}
		if (top.getFluidState().is(FluidTags.LAVA)) {
			out.top = Top.CLOSED;
			return;
		}
		if (top.getFluidState().is(FluidTags.WATER) && top.getCollisionShape(c, p).isEmpty()) {
			out.top = Top.WATER;
			return;
		}
		if (closedTop(c, p, top) || inTheWay(c.getBlockState(p.set(x, topY + 1, z))) || inTheWay(c.getBlockState(p.set(x, topY + 2, z)))) {
			out.top = Top.CLOSED;
			return;
		}
		if (top.is(PREFERRED_PATH)) out.top = Top.BUILT;
		else if (top.is(NATURAL_GROUND)) out.top = plain(top) ? Top.NATURAL_PLAIN : Top.NATURAL_ROADLIKE;
		else out.top = Top.BUILT;
		if (out.top == Top.BUILT) {
			// a bridge: water right under it, or a drop of two blocks or more
			BlockState below = c.getBlockState(p.set(x, topY - 1, z));
			out.hollow = below.getFluidState().is(FluidTags.WATER)
					|| (below.isAir() && c.getBlockState(p.set(x, topY - 2, z)).isAir());
		}
	}

	/** A top nobody walks on: a log, a fence or wall, a cactus, magma, a campfire, or anything taller than a block. */
	private static boolean closedTop(LevelChunk c, BlockPos.MutableBlockPos p, BlockState top) {
		if (top.is(BlockTags.LOGS) || top.is(BlockTags.FENCES) || top.is(BlockTags.WALLS) || top.is(BlockTags.CAMPFIRES)
				|| top.is(Blocks.CACTUS) || top.is(Blocks.MAGMA_BLOCK)) return true;
		var shape = top.getCollisionShape(c, p);
		return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 1.0;
	}

	/** Something at the feet or head that stops a walker: leaves (a hedge, a low canopy), a berry bush, powder snow, a cobweb, fire, lava. */
	private static boolean inTheWay(BlockState s) {
		return s.is(BlockTags.LEAVES) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.COBWEB) || s.is(BlockTags.FIRE)
				|| s.getFluidState().is(FluidTags.LAVA);
	}

	/** Natural terrain that is never a road, whatever is around it. */
	private static boolean plain(BlockState s) {
		return s.is(Blocks.GRASS_BLOCK) || s.is(BlockTags.SNOW) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.MOSS_BLOCK)
				|| s.is(Blocks.FARMLAND);
	}
}
