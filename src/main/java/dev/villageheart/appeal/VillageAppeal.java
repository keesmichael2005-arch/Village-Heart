package dev.villageheart.appeal;

import dev.villageheart.VillageHeart;
import dev.villageheart.building.Buildings;
import dev.villageheart.core.Balance;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.appeal.OutdoorFacts;
import dev.villageheart.core.appeal.OutdoorSurvey;
import dev.villageheart.core.building.BuildingStatus;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.economy.PayResult;
import dev.villageheart.economy.VillageDawn;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageSystem;
import dev.villageheart.world.VillageSystems;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.walk.WalkMaps;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/**
 * Village appeal (#134), the glue. At each dawn every House is checked (and so scored) again, and the outdoors survey starts: an
 * {@link OutdoorSurvey} over the claim's walk map, a few pieces a tick (never in one tick), whose facts go on the village when it ends.
 * The rules are in {@code core.appeal}. Server thread only.
 */
public final class VillageAppeal implements VillageSystem {
	public static final String ID = "villageheart:appeal";
	public static final VillageAppeal INSTANCE = new VillageAppeal();
	/** Flowers that count outdoors ({@code #villageheart:appeal_flowers}). */
	public static final TagKey<Block> FLOWERS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "appeal_flowers"));

	@Nullable
	private static Running running;

	private record Running(OutdoorSurvey survey, int epoch, long day, int ticks) {}

	private VillageAppeal() {}

	public static void register() {
		VillageDawn.register(ID, VillageAppeal::onDawn);
		VillageSystems.register(ID, INSTANCE);
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> running = null);
	}

	static void onDawn(MinecraftServer server, VillageState village, long day, PayResult wages) {
		Buildings.requestType(server, BuildingType.HOUSE);
		start(server, village, day);
	}

	/** Starts a survey of the outdoors now (a running one starts over). Tests and the dawn call it. */
	public static void start(MinecraftServer server, VillageState village, long day) {
		ServerLevel level = Workers.levelOf(server, village.heart());
		if (level == null) return;
		HeartLocation h = village.heart();
		List<int[]> buildings = new ArrayList<>();
		for (BuildingRecord b : village.buildings()) {
			if (b.status() == BuildingStatus.VALID && b.marker().dimension().equals(h.dimension())) {
				buildings.add(new int[] {b.marker().x(), b.marker().y(), b.marker().z()});
			}
		}
		OutdoorSurvey survey = new OutdoorSurvey(WalkMaps.map(level), h.x(), h.y(), h.z(), Balance.CLAIM_RADIUS, buildings, new LevelView(level));
		running = new Running(survey, VillageClaims.data(server).epoch(), day, 0);
	}

	/** True while a survey is running (tests). */
	public static boolean surveying() { return running != null; }

	/** Tests: drop a running survey. */
	public static void resetForTests() { running = null; }

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		Running r = running;
		if (r == null) return;
		if (r.epoch() != VillageClaims.data(server).epoch()) {
			running = null; // the claim changed under the survey
			return;
		}
		if (!r.survey().step()) {
			running = new Running(r.survey(), r.epoch(), r.day(), r.ticks() + 1);
			return;
		}
		running = null;
		OutdoorFacts facts = r.survey().result();
		VillageClaims.data(server).update(v -> v.withAppeal(v.appeal().withOutdoor(facts)));
		VillageHeart.LOG.info("[appeal] day {}: outdoors surveyed in {} ticks: {} of {} buildings on a road, {} of {} road cells lit, {} of {} ground"
				+ " cells with light, {} flowers and trees by the roads", r.day(), r.ticks() + 1, facts.linked(), facts.buildings(),
				facts.litRoadCells(), facts.roadCells(), facts.litGroundCells(), facts.groundCells(), facts.greenery());
	}

	/** The world reads of the survey. Never loads a chunk: a block in a chunk that is not loaded reads as air. */
	private record LevelView(ServerLevel level) implements OutdoorSurvey.View {
		@Override
		public int blockLight(int x, int y, int z) { return level.getBrightness(LightLayer.BLOCK, new BlockPos(x, y, z)); }

		@Override
		public boolean flower(int x, int y, int z) {
			BlockState s = state(x, y, z);
			if (!s.is(FLOWERS)) return false;
			return !s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
		}

		@Override
		public boolean treeBase(int x, int y, int z) {
			if (!state(x, y, z).is(BlockTags.LOGS) || state(x, y - 1, z).is(BlockTags.LOGS)) return false;
			for (int up = 0; up < Balance.APPEAL_TREE_TRUNK_MAX; up++) {
				int ty = y + up;
				if (!state(x, ty, z).is(BlockTags.LOGS)) return state(x, ty, z).is(BlockTags.LEAVES); // leaves on top
				if (state(x + 1, ty, z).is(BlockTags.LEAVES) || state(x - 1, ty, z).is(BlockTags.LEAVES)
						|| state(x, ty, z + 1).is(BlockTags.LEAVES) || state(x, ty, z - 1).is(BlockTags.LEAVES)) return true;
			}
			return false;
		}

		private BlockState state(int x, int y, int z) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
			if (chunk == null || level.isOutsideBuildHeight(y)) return Blocks.AIR.defaultBlockState();
			return chunk.getBlockState(new BlockPos(x, y, z));
		}
	}
}
