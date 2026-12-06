package dev.villageheart.build;

import dev.villageheart.VillageHeart;
import dev.villageheart.block.JobBlocks;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.building.JobBlockType;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/**
 * The one shared creative sandbox of a world, entered from the village's Builder's Table by the Owner and Stewards.
 *
 * <p>The rule that keeps players safe: whatever they had is saved on the player ({@link SandboxReturn}) before anything is touched, and
 * every tick, a living player who has that record and is not in the sandbox gets it all back. So leaving by any road (the button, the
 * command, a death, a teleport, a lost rank, a released village) restores them, and a disconnect or a server restart in the sandbox
 * keeps both them and the record where they are.
 */
public final class Sandbox {
	private Sandbox() {}

	public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "sandbox"));
	public static final int FLOOR_Y = 64;
	/** The north-west corner of the grass. The plot is x and z 0..31, y 0..49 from here. */
	public static final BlockPos ORIGIN = new BlockPos(0, FLOOR_Y, 0);
	/** The Builder's Table, set in the north wall: outside the plot, so it is never part of a plan and never in the way. */
	public static final BlockPos TABLE = new BlockPos(16, FLOOR_Y + 1, -1);

	private static final int SIZE = PlayerBlueprintCapture.SIZE;
	private static final int HEIGHT = PlayerBlueprintCapture.HEIGHT;
	/** Clearing: no drops, no neighbour shape updates, containers do not spill. */
	private static final int CLEAR_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
			| Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
	/** Stamping a plan back: the blocks exactly as saved. */
	private static final int STAMP_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

	public static boolean isSandbox(Level level) {
		return level != null && level.dimension().equals(KEY);
	}

	public static ServerLevel level(MinecraftServer server) {
		return server.getLevel(KEY);
	}

	public static void register() {
		SandboxReturn.register();
		ServerTickEvents.END_SERVER_TICK.register(Sandbox::enforce);
		ServerTickEvents.START_WORLD_TICK.register(Sandbox::noMobs);
		ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
			if (!isSandbox(player.level())) restore(player);
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> !isSandbox(level) || inPlot(pos));
	}

	private static boolean inPlot(BlockPos p) {
		int x = p.getX() - ORIGIN.getX(), y = p.getY() - ORIGIN.getY(), z = p.getZ() - ORIGIN.getZ();
		return x >= 0 && x < SIZE && z >= 0 && z < SIZE && y >= 0 && y < HEIGHT;
	}

	/** Whether this player may be in the sandbox now: there is a village and they are its Owner or a Steward. */
	public static boolean mayUse(MinecraftServer server, Player player) {
		Optional<VillageState> village = VillageClaims.current(server);
		return village.isPresent() && Permissions.allows(village.get().rankOf(player.getUUID()), Permission.START_BLUEPRINT);
	}

	// ---- in and out --------------------------------------------------------------------------------------------------

	/** Saves the player's things and takes them to the sandbox. False (and nothing changed) when that cannot be done safely. */
	public static boolean enter(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		ServerLevel sandbox = level(server);
		if (sandbox == null) {
			VillageHeart.LOG.warn("The sandbox dimension is missing");
			return false;
		}
		if (!player.isAlive() || isSandbox(player.level())) return false;
		restore(player); // a record left over from before is given back first, never overwritten
		player.closeContainer();
		player.stopRiding();
		player.ejectPassengers();
		SandboxReturn saved = SandboxReturn.of(player);
		if (!survivesSaving(server, saved)) {
			player.displayClientMessage(Component.translatable("message.villageheart.sandbox.cannot_save"), false);
			return false;
		}
		ensurePlot(sandbox);
		player.setAttached(SandboxReturn.TYPE, saved);
		SandboxReturn.strip(player);
		player.totalExperience = 0;
		player.experienceProgress = 0;
		player.setExperienceLevels(0);
		player.setGameMode(GameType.CREATIVE);
		teleport(player, sandbox, Vec3.atBottomCenterOf(spawn(sandbox)), 180, 0);
		if (!isSandbox(player.level())) {
			restore(player);
			return false;
		}
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.displayClientMessage(Component.translatable("message.villageheart.sandbox.entered"), false);
		return true;
	}

	/** Encodes and decodes the record the way the player file will, so nothing is taken that could not be given back. */
	private static boolean survivesSaving(MinecraftServer server, SandboxReturn saved) {
		var ops = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
		var back = SandboxReturn.CODEC.encodeStart(ops, saved).flatMap(tag -> SandboxReturn.CODEC.parse(ops, tag)).result();
		boolean ok = back.isPresent() && back.get().inventory().size() == saved.inventory().size()
				&& back.get().ender().size() == saved.ender().size() && back.get().body().effects().size() == saved.body().effects().size();
		if (!ok) VillageHeart.LOG.warn("A player's things cannot be saved, so the sandbox was not entered");
		return ok;
	}

	/** The way out: the button on the table, or /leavesandbox. No rank is needed to leave. */
	public static void leave(ServerPlayer player) {
		if (player.getAttached(SandboxReturn.TYPE) != null) restore(player);
		else if (isSandbox(player.level())) eject(player);
	}

	/** Gives back everything in the record, if there is one, and puts the player where they were. */
	private static void restore(ServerPlayer player) {
		SandboxReturn saved = player.getAttached(SandboxReturn.TYPE);
		if (saved == null || !player.isAlive()) return;
		MinecraftServer server = player.level().getServer();
		player.closeContainer();
		player.stopRiding();
		saved.giveBack(player);
		player.removeAttached(SandboxReturn.TYPE);
		player.setGameMode(saved.mode());
		ServerLevel dest = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(saved.dimension())));
		if (dest == null || isSandbox(dest)) eject(player);
		else teleport(player, dest, new Vec3(saved.x(), saved.y(), saved.z()), saved.yRot(), saved.xRot());
		player.resetFallDistance();
		player.onUpdateAbilities();
	}

	/** To the world spawn: for someone in the sandbox with nothing saved (an operator's teleport). Their things are left alone. */
	private static void eject(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		var respawn = server.getRespawnData();
		ServerLevel dest = server.getLevel(respawn.dimension());
		if (dest == null || isSandbox(dest)) dest = server.overworld();
		teleport(player, dest, Vec3.atBottomCenterOf(respawn.pos()), 0, 0);
	}

	private static void teleport(ServerPlayer player, ServerLevel dest, Vec3 pos, float yRot, float xRot) {
		player.teleport(new TeleportTransition(dest, pos, Vec3.ZERO, yRot, xRot, TeleportTransition.DO_NOTHING));
	}

	/** Runs every tick: see the class comment. */
	private static void enforce(MinecraftServer server) {
		for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
			if (!player.isAlive()) continue;
			boolean inside = isSandbox(player.level());
			boolean saved = player.getAttached(SandboxReturn.TYPE) != null;
			if (!inside) {
				if (saved) restore(player);
			} else if (!saved) {
				eject(player);
			} else if (!mayUse(server, player)) {
				restore(player);
				player.displayClientMessage(Component.translatable("message.villageheart.sandbox.put_out"), false);
			}
		}
	}

	/** Only players live in the sandbox: dropped items, mobs and every other entity are removed. Falling blocks and pets stay. */
	private static void noMobs(ServerLevel level) {
		if (!isSandbox(level)) return;
		List<Entity> gone = new ArrayList<>();
		for (Entity e : level.getAllEntities()) {
			if (e instanceof Player || e instanceof FallingBlockEntity) continue;
			if (e instanceof TamableAnimal pet && pet.isTame()) continue;
			gone.add(e);
		}
		gone.forEach(Entity::discard);
	}

	// ---- the plot ----------------------------------------------------------------------------------------------------

	/** The floor, the barriers around and above, and the table. Blocks already in the plot are left alone. */
	private static void ensurePlot(ServerLevel level) {
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState barrier = Blocks.BARRIER.defaultBlockState();
		for (int x = -1; x <= SIZE; x++) for (int z = -1; z <= SIZE; z++) {
			set(level, ORIGIN.offset(x, -1, z), barrier);
			set(level, ORIGIN.offset(x, HEIGHT, z), barrier);
			if (x >= 0 && x < SIZE && z >= 0 && z < SIZE) {
				BlockPos floor = ORIGIN.offset(x, 0, z);
				if (level.getBlockState(floor).isAir()) set(level, floor, grass);
			}
		}
		for (int y = 0; y < HEIGHT; y++) for (int i = -1; i <= SIZE; i++) {
			for (BlockPos p : List.of(ORIGIN.offset(-1, y, i), ORIGIN.offset(SIZE, y, i), ORIGIN.offset(i, y, -1), ORIGIN.offset(i, y, SIZE))) {
				if (!p.equals(TABLE)) set(level, p, barrier);
			}
		}
		BlockState table = JobBlocks.BLOCKS.get(JobBlockType.BUILDERS_TABLE).defaultBlockState();
		if (table.hasProperty(HorizontalDirectionalBlock.FACING)) table = table.setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH);
		set(level, TABLE, table);
	}

	private static void set(ServerLevel level, BlockPos pos, BlockState state) {
		if (level.getBlockState(pos) != state) level.setBlock(pos, state, CLEAR_FLAGS);
	}

	/** Back to bare grass. */
	public static void clearPlot(ServerLevel level) {
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		for (int y = HEIGHT - 1; y >= 0; y--) for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) {
			set(level, ORIGIN.offset(x, y, z), y == 0 ? grass : Blocks.AIR.defaultBlockState());
		}
		ensurePlot(level);
		lift(level);
	}

	/** The first free spot at the middle of the plot: where a player arrives. */
	private static BlockPos spawn(ServerLevel level) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(ORIGIN.getX() + 16, ORIGIN.getY() + 1, ORIGIN.getZ() + 8);
		while (p.getY() < ORIGIN.getY() + HEIGHT - 2 && !(level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir())) {
			p.move(Direction.UP);
		}
		return p.immutable();
	}

	/** Anyone a stamped plan has buried is moved to a free spot. */
	private static void lift(ServerLevel level) {
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (level.noCollision(player)) continue;
			Vec3 to = Vec3.atBottomCenterOf(spawn(level));
			player.teleportTo(to.x, to.y, to.z);
		}
	}

	/** What a save would keep. */
	public record Capture(List<PlayerPlan.PlacedBlock> blocks, Map<String, PlayerPlan.BlockKind> kinds, int leftOut) {}

	public static Capture capture(ServerLevel level) {
		List<PlayerPlan.PlacedBlock> blocks = new ArrayList<>();
		Map<String, PlayerPlan.BlockKind> kinds = new LinkedHashMap<>();
		int leftOut = 0;
		for (int y = 0; y < HEIGHT; y++) for (int z = 0; z < SIZE; z++) for (int x = 0; x < SIZE; x++) {
			BlockState state = level.getBlockState(ORIGIN.offset(x, y, z));
			if (state.isAir()) continue;
			SandboxBlocks.Kept kept = SandboxBlocks.keep(state);
			if (kept == null) {
				// the grass floor counts as nothing either way
				if (!(state.is(Blocks.WATER) || state.is(Blocks.LAVA))) leftOut++;
				continue;
			}
			blocks.add(new PlayerPlan.PlacedBlock(x, y, z, kept.state()));
			kinds.put(kept.state(), kept.kind());
		}
		return new Capture(blocks, kinds, leftOut);
	}

	/** Clears the plot and puts a saved plan back on the grass, in the middle. */
	public static void stamp(ServerLevel level, PlayerPlan plan) {
		clearPlot(level);
		int ox = (SIZE - plan.width()) / 2, oz = (SIZE - plan.depth()) / 2;
		for (PlayerPlan.PlacedBlock b : plan.blocks()) {
			BlockPos p = ORIGIN.offset(ox + b.x(), plan.base() + b.y(), oz + b.z());
			if (!inPlot(p)) continue;
			BlockState state = SandboxBlocks.parse(b.state());
			if (state != null) level.setBlock(p, state, STAMP_FLAGS);
		}
		lift(level);
	}
}
