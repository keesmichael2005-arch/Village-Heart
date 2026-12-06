package dev.villageheart.worker.path;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.building.BuildingStatus;
import dev.villageheart.core.path.GroundKind;
import dev.villageheart.core.path.GroundView;
import dev.villageheart.core.path.PathRibbon;
import dev.villageheart.core.room.Pos;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Live estimated path map. Not saved. */
public final class VillagePaths {
	public static final TagKey<Block> PREFERRED_PATH = TagKey.create(Registries.BLOCK,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "preferred_path"));
	public static final TagKey<Block> NATURAL_GROUND = TagKey.create(Registries.BLOCK,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "natural_ground"));

	private static Set<Long> cells = Set.of();
	private static HeartLocation heart;
	private static long claimedAt = Long.MIN_VALUE;

	private VillagePaths() {}

	public static void resetForTests() {
		cells = Set.of();
		heart = null;
		claimedAt = Long.MIN_VALUE;
	}

	public static Set<Long> cells() { return cells; }

	/** Tests set the path map by hand (no village ticks it). */
	public static void setCellsForTest(Set<Long> testCells) { cells = Set.copyOf(testCells); }

	/**
	 * A bridge: a block that is not natural ground with water under it, or open air for the five blocks under it (a bridge over a gap,
	 * never the roof of a room, which is at most four blocks above its floor).
	 */
	static boolean isBridge(ServerLevel level, BlockPos pos, BlockState top) {
		if (top.isAir() || top.is(NATURAL_GROUND)) return false;
		if (level.getBlockState(pos.below()).getFluidState().is(FluidTags.WATER)) return true;
		for (int i = 1; i <= 5; i++) if (!level.getBlockState(pos.below(i)).isAir()) return false;
		return true;
	}

	public static GroundKind classify(BlockState state) {
		if (state.is(PREFERRED_PATH)) return GroundKind.TAGGED;
		if (state.getBlock() instanceof StairBlock || state.is(BlockTags.STAIRS)) return GroundKind.STAIRS;
		if (state.is(NATURAL_GROUND)) return GroundKind.NATURAL;
		return GroundKind.PAVED;
	}

	public static boolean isPathBlock(BlockState state) {
		GroundKind k = classify(state);
		return k == GroundKind.TAGGED || k == GroundKind.STAIRS;
	}

	public static void refresh(ServerLevel level, VillageState village) {
		if (village.claimedAtGameTime() != claimedAt || heart == null || !village.heart().equals(heart)) {
			claimedAt = village.claimedAtGameTime();
			heart = village.heart();
		}
		HeartLocation h = village.heart();
		int r = Math.min(Balance.CLAIM_RADIUS, 48);
		int minX = h.x() - r, maxX = h.x() + r, minZ = h.z() - r, maxZ = h.z() + r;
		cells = Set.copyOf(PathRibbon.cells(new LevelGround(level, minX, maxX, minZ, maxZ)));
	}

	public static boolean buildingsShareAPath(VillageState village) {
		Set<Long> path = cells;
		if (path.isEmpty()) return false;
		java.util.ArrayList<Pos> pts = new java.util.ArrayList<>();
		for (BuildingRecord b : village.buildings()) {
			if (b.status() != BuildingStatus.VALID) continue;
			pts.add(new Pos(b.marker().x(), 0, b.marker().z()));
		}
		for (int i = 0; i < pts.size(); i++) for (int j = i + 1; j < pts.size(); j++) {
			if (PathRibbon.buildingsShare(path, pts.get(i), pts.get(j))) return true;
		}
		return false;
	}

	private static final class LevelGround implements GroundView {
		private final ServerLevel level;
		private final int minX, maxX, minZ, maxZ;

		LevelGround(ServerLevel level, int minX, int maxX, int minZ, int maxZ) {
			this.level = level;
			this.minX = minX;
			this.maxX = maxX;
			this.minZ = minZ;
			this.maxZ = maxZ;
		}

		@Override
		public GroundKind kind(int x, int z) {
			if (!level.hasChunk(x >> 4, z >> 4)) return GroundKind.NATURAL;
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
			BlockState state = level.getBlockState(new BlockPos(x, y, z));
			if (state.isAir() && y > level.getMinY()) state = level.getBlockState(new BlockPos(x, y - 1, z));
			// water is not paving: a river a few blocks wide must not read as a road
			if (!state.getFluidState().isEmpty()) return GroundKind.NATURAL;
			// a bridge is a path, whatever it is made of and however short
			if (isBridge(level, new BlockPos(x, y, z), state)) return GroundKind.TAGGED;
			return classify(state);
		}

		@Override
		public int minX() { return minX; }
		@Override
		public int maxX() { return maxX; }
		@Override
		public int minZ() { return minZ; }
		@Override
		public int maxZ() { return maxZ; }
	}
}
