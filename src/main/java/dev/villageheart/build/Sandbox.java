package dev.villageheart.build;

import dev.villageheart.VillageHeart;
import dev.villageheart.block.JobBlocks;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.building.JobBlockType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** One shared creative sandbox per world, entered from that village's Builder's Table. */
public final class Sandbox {
	private Sandbox() {}

	public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "sandbox"));
	public static final int FLOOR_Y = 64;
	public static final BlockPos ORIGIN = new BlockPos(0, FLOOR_Y, 0);
	public static final BlockPos TABLE = new BlockPos(16, FLOOR_Y + 1, 0);
	public static final BlockPos SPAWN = new BlockPos(16, FLOOR_Y + 1, 8);

	private record Return(ResourceKey<Level> dim, BlockPos pos, float yRot, float xRot, GameType game) {}

	private static final Map<UUID, Return> RETURNS = new ConcurrentHashMap<>();

	public static boolean isSandbox(Level level) {
		return level != null && level.dimension().equals(KEY);
	}

	public static ServerLevel level(MinecraftServer server) {
		return server.getLevel(KEY);
	}

	public static void ensurePlot(ServerLevel level) {
		int size = PlayerBlueprintCapture.SIZE;
		int height = PlayerBlueprintCapture.HEIGHT;
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState barrier = Blocks.BARRIER.defaultBlockState();
		for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
			BlockPos floor = ORIGIN.offset(x, 0, z);
			if (level.getBlockState(floor).isAir()) level.setBlock(floor, grass, 2);
			for (int y = 1; y < height; y++) {
				BlockPos p = ORIGIN.offset(x, y, z);
				if (level.getBlockState(p).is(Blocks.BARRIER)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
			}
		}
		for (int y = 0; y <= height; y++) {
			for (int i = -1; i <= size; i++) {
				level.setBlock(ORIGIN.offset(-1, y, i), barrier, 2);
				level.setBlock(ORIGIN.offset(size, y, i), barrier, 2);
				level.setBlock(ORIGIN.offset(i, y, -1), barrier, 2);
				level.setBlock(ORIGIN.offset(i, y, size), barrier, 2);
			}
			for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
				level.setBlock(ORIGIN.offset(x, height, z), barrier, 2);
			}
		}
		BlockState table = JobBlocks.BLOCKS.get(JobBlockType.BUILDERS_TABLE).defaultBlockState();
		if (table.hasProperty(HorizontalDirectionalBlock.FACING)) table = table.setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH);
		level.setBlock(TABLE, table, 3);
		level.setBlock(TABLE.below(), grass, 2);
	}

	public static void clearPlot(ServerLevel level) {
		int size = PlayerBlueprintCapture.SIZE;
		int height = PlayerBlueprintCapture.HEIGHT;
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
			level.setBlock(ORIGIN.offset(x, 0, z), grass, 2);
			for (int y = 1; y < height; y++) {
				BlockPos p = ORIGIN.offset(x, y, z);
				level.removeBlockEntity(p);
				level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
			}
		}
		ensurePlot(level);
	}

	public static List<PlayerPlan.PlacedBlock> capture(ServerLevel level) {
		List<PlayerPlan.PlacedBlock> world = new ArrayList<>();
		int size = PlayerBlueprintCapture.SIZE;
		int height = PlayerBlueprintCapture.HEIGHT;
		for (int y = 0; y < height; y++) for (int z = 0; z < size; z++) for (int x = 0; x < size; x++) {
			BlockPos p = ORIGIN.offset(x, y, z);
			if (p.equals(TABLE) || p.equals(TABLE.below()) && y == 0) continue;
			BlockState state = level.getBlockState(p);
			if (state.isAir() || state.is(Blocks.BARRIER)) continue;
			world.add(new PlayerPlan.PlacedBlock(x, y, z, serialize(state)));
		}
		return PlayerBlueprintCapture.capture(world);
	}

	public static void stamp(ServerLevel level, PlayerPlan plan) {
		clearPlot(level);
		var lookup = level.holderLookup(Registries.BLOCK);
		for (PlayerPlan.PlacedBlock b : plan.blocks()) {
			int wy = b.y() + plan.base();
			BlockPos p = ORIGIN.offset(b.x(), wy, b.z());
			try {
				BlockState state = BlockStateParser.parseForBlock(lookup, b.state(), false).blockState();
				level.setBlock(p, state, 2);
				BlockEntity be = level.getBlockEntity(p);
				if (be instanceof RandomizableContainerBlockEntity chest) chest.clearContent();
			} catch (Exception ignored) {
				VillageHeart.LOG.warn("Sandbox stamp skipped {}", b.state());
			}
		}
		ensurePlot(level);
	}

	public static void enter(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		ServerLevel sandbox = level(server);
		if (sandbox == null) {
			VillageHeart.LOG.warn("Sandbox dimension is missing");
			return;
		}
		if (!isSandbox(player.level())) {
			RETURNS.put(player.getUUID(), new Return(player.level().dimension(), player.blockPosition(), player.getYRot(), player.getXRot(),
					player.gameMode.getGameModeForPlayer()));
		}
		ensurePlot(sandbox);
		player.setGameMode(GameType.CREATIVE);
		teleport(player, sandbox, SPAWN, 0, 0);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
	}

	public static void leave(ServerPlayer player) {
		Return r = RETURNS.remove(player.getUUID());
		MinecraftServer server = player.level().getServer();
		ServerLevel dest = r == null ? server.overworld() : server.getLevel(r.dim());
		if (dest == null) dest = server.overworld();
		BlockPos pos = r == null ? dest.getRespawnData().pos() : r.pos();
		float yRot = r == null ? 0 : r.yRot();
		float xRot = r == null ? 0 : r.xRot();
		teleport(player, dest, pos, yRot, xRot);
		player.setGameMode(r == null ? GameType.SURVIVAL : r.game());
		player.onUpdateAbilities();
	}

	private static void teleport(ServerPlayer player, ServerLevel dest, BlockPos pos, float yRot, float xRot) {
		player.teleport(new TeleportTransition(dest, new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5), Vec3.ZERO, yRot, xRot,
				TeleportTransition.DO_NOTHING));
	}

	public static String serialize(BlockState state) {
		return BlockStateParser.serialize(state);
	}
}
