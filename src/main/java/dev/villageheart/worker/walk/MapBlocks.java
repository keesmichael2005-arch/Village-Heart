package dev.villageheart.worker.walk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.BlockInfo;
import dev.villageheart.core.walk.BlockView;
import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Reads the walk map's blocks from a loaded chunk, with Minecraft's own block rules only: each block state's collision shape (its top and
 * bottom, and whether it is too thin to stand on), its fluid, and its type (a door a villager opens, a fence gate, something climbable,
 * leaves, something dangerous). The {@code villageheart:natural_ground} tag says what natural terrain is; {@code villageheart:preferred_path}
 * is always a road. Nothing here knows any world.
 */
final class MapBlocks implements BlockView {
	public static final TagKey<Block> PREFERRED_PATH = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "preferred_path"));
	public static final TagKey<Block> NATURAL_GROUND = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "natural_ground"));
	/** A collision shape narrower than this (in blocks) on either axis is not stood on. */
	private static final double NARROW = 0.5;
	/** Below the world: solid. */
	private static final long BEDROCK = BlockInfo.solid(BlockInfo.Material.PLAIN, 0);
	/** One description per block state (they never change while the game runs). Server thread only. */
	private static final Reference2LongOpenHashMap<BlockState> CACHE = new Reference2LongOpenHashMap<>();

	private final LevelChunk chunk;
	private final int minY, endY;

	MapBlocks(LevelChunk chunk) {
		this.chunk = chunk;
		this.minY = chunk.getMinY();
		this.endY = chunk.getMinY() + chunk.getHeight();
	}

	@Override
	public long block(int x, int y, int z) {
		if ((x >> 4) != chunk.getPos().x || (z >> 4) != chunk.getPos().z) return BlockInfo.UNKNOWN;
		if (y < minY) return BEDROCK;
		if (y >= endY) return BlockInfo.AIR;
		LevelChunkSection sec = chunk.getSection(chunk.getSectionIndex(y));
		if (sec.hasOnlyAir()) return BlockInfo.AIR;
		return describe(sec.getBlockState(x & 15, y & 15, z & 15));
	}

	/** The feet heights a chunk's piece is built for: from {@link Balance#WALK_MAP_DEPTH} below its lowest top block to just above its highest. */
	static int[] band(LevelChunk c) {
		int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
		for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
			int top = c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			lo = Math.min(lo, top);
			hi = Math.max(hi, top);
		}
		int min = c.getMinY() + 1, max = c.getMinY() + c.getHeight() - 3;
		return new int[] {Math.max(min, lo + 1 - Balance.WALK_MAP_DEPTH), Math.min(max, hi + 1)};
	}

	/** Builds the piece of a loaded chunk into the map, or does nothing when it is not loaded (the map never loads a chunk). */
	static boolean build(ServerLevel level, dev.villageheart.core.walk.WalkMap map, int cx, int cz) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
		if (chunk == null) return false;
		int[] band = band(chunk);
		map.build(new MapBlocks(chunk), cx, cz, band[0], band[1]);
		return true;
	}

	/** Reads one column again into the map (a block changed there, or the sweep came by). */
	static void update(ServerLevel level, dev.villageheart.core.walk.WalkMap map, int x, int z) {
		if (!map.known(x, z)) return;
		LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return;
		map.updateColumnLater(new MapBlocks(chunk), x, z);
	}

	/** Forgets the block descriptions (block tags may have changed). */
	static void clearCache() { CACHE.clear(); }

	/** The walk map's description of a block state ({@link BlockInfo}), cached. */
	static long describe(BlockState s) {
		if (s.isAir()) return BlockInfo.AIR;
		long cached = CACHE.getOrDefault(s, Long.MIN_VALUE);
		if (cached != Long.MIN_VALUE) return cached;
		long d = compute(s);
		CACHE.put(s, d);
		return d;
	}

	private static long compute(BlockState s) {
		int top = 0, bottom = 0;
		long flags = 0;
		VoxelShape shape;
		try {
			shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		} catch (RuntimeException e) {
			shape = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); // a block whose collision needs a real world: its outline
		}
		if (!shape.isEmpty()) {
			top = (int) Math.ceil(shape.max(Direction.Axis.Y) * BlockInfo.UNIT - 1e-6);
			bottom = (int) Math.floor(shape.min(Direction.Axis.Y) * BlockInfo.UNIT + 1e-6);
			double wx = shape.max(Direction.Axis.X) - shape.min(Direction.Axis.X), wz = shape.max(Direction.Axis.Z) - shape.min(Direction.Axis.Z);
			if (wx < NARROW || wz < NARROW) flags |= BlockInfo.NARROW;
		}
		var fluid = s.getFluidState();
		if (fluid.is(FluidTags.WATER)) flags |= BlockInfo.WATER;
		if (fluid.is(FluidTags.LAVA) || danger(s)) flags |= BlockInfo.DANGER;
		if (s.getBlock() instanceof DoorBlock && DoorBlock.isWoodenDoor(s)) flags |= BlockInfo.DOOR;
		if (s.getBlock() instanceof FenceGateBlock) flags |= BlockInfo.GATE;
		if (s.is(BlockTags.CLIMBABLE)) flags |= BlockInfo.CLIMB;
		if (s.is(BlockTags.LEAVES)) flags |= BlockInfo.LEAVES;
		BlockInfo.Material material;
		if (s.is(PREFERRED_PATH)) material = BlockInfo.Material.BUILT;
		else if (s.is(NATURAL_GROUND)) material = plain(s) ? BlockInfo.Material.PLAIN : BlockInfo.Material.ROADLIKE;
		else material = BlockInfo.Material.BUILT;
		return BlockInfo.of(top, bottom, flags, material, BuiltInRegistries.BLOCK.getId(s.getBlock()));
	}

	/** Never walked into or stood on: fire, a campfire, a cactus, magma, a berry bush, powder snow, a cobweb. */
	private static boolean danger(BlockState s) {
		return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.CACTUS) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.SWEET_BERRY_BUSH)
				|| s.is(Blocks.POWDER_SNOW) || s.is(Blocks.COBWEB);
	}

	/** Natural terrain that is never a road, whatever is around it. */
	private static boolean plain(BlockState s) {
		return s.is(Blocks.GRASS_BLOCK) || s.is(BlockTags.SNOW) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.MOSS_BLOCK)
				|| s.is(Blocks.FARMLAND);
	}
}
