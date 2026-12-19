package dev.villageheart.heart;

import dev.villageheart.VillageHeart;
import dev.villageheart.block.ModBlocks;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.heart.HeartMove;
import dev.villageheart.item.ModItems;
import dev.villageheart.item.PackedHeart;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.Workers;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

/**
 * Moving the Village Heart (#146), the Minecraft side of {@link HeartMove}: packing it from the Heart screen, placing the Packed Village
 * Heart, sending a lost one home, and the two-step break. Server thread only.
 *
 * <p>While packed, the village keeps running around its old spot ({@link VillageState#heart()} does not change), no block is its Heart
 * ({@link VillageState#isHeartAt} is false), so nothing can release it, and the screen does not open. Packing and placing each start a new
 * claim epoch: every cache keyed to the claim is built again, as after a restart, so everything that reads the Heart's position follows it.
 */
public final class HeartMoves {
	private HeartMoves() {}

	/** An ItemEntity older than this has despawned when it is discarded (vanilla's lifetime). */
	private static final int ITEM_LIFETIME = 6000;

	/** The one armed first break (one Heart per world). */
	@Nullable
	private static HeartMove.BreakArm breakArm;

	public static void register() {
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item) onItemRemoved(item, level);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> breakArm = null);
	}

	/** Tests: forget the armed break. */
	public static void resetForTests() { breakArm = null; }

	// ---- pack ------------------------------------------------------------------------------------

	/**
	 * Move on the Heart screen (the caller checked the rank): the Heart becomes a Packed Village Heart in {@code player}'s inventory (at their
	 * feet when it is full). The village is not released: the token is set first, so the removal of the block releases nothing.
	 */
	public static boolean pack(ServerPlayer player, MinecraftServer server) {
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty() || village.get().packed()) return false;
		HeartLocation at = village.get().heart();
		ServerLevel level = Workers.levelOf(server, at);
		if (level == null) return false;
		long token = HeartMove.newToken(() -> ThreadLocalRandom.current().nextLong());
		dev.villageheart.siege.SiegeDamage.flush(server); // the new epoch reads the wall cracks back from the claim
		VillageClaims.data(server).pack(token);
		BlockPos pos = new BlockPos(at.x(), at.y(), at.z());
		if (level.getBlockState(pos).is(ModBlocks.VILLAGE_HEART)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		ItemStack item = packedItem(token, village.get().ownerName(), at);
		if (player.containerMenu != player.inventoryMenu) player.closeContainer();
		if (!player.getInventory().add(item)) player.drop(item, false);
		level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1.0f, 0.8f);
		tell(server, Rank.RESIDENT, Component.translatable("message.villageheart.heart.packed", player.getGameProfile().name()));
		VillageHeart.LOG.info("{} packed the Heart of the village of {} at {}", player.getGameProfile().name(), village.get().ownerName(), at);
		return true;
	}

	/** A Packed Village Heart carrying {@code token}. */
	public static ItemStack packedItem(long token, String owner, HeartLocation from) {
		ItemStack stack = new ItemStack(ModItems.PACKED_VILLAGE_HEART);
		stack.set(ModItems.PACKED_HEART, PackedHeart.of(token, owner, from));
		return stack;
	}

	/** The token on a stack, or 0 (not a Packed Heart, or one with no token: a creative-mode item). */
	public static long token(ItemStack stack) {
		if (!stack.is(ModItems.PACKED_VILLAGE_HEART)) return 0L;
		PackedHeart p = stack.get(ModItems.PACKED_HEART);
		return p == null ? 0L : p.token();
	}

	// ---- place -----------------------------------------------------------------------------------

	/** The item's use on a block: the place the Heart would take, the checks, then the move. */
	public static InteractionResult placeFromItem(ServerPlayer player, ServerLevel level, BlockPlaceContext ctx, ItemStack stack) {
		Optional<String> refused = place(player, level, ctx.getClickedPos(), stack, ctx.canPlace());
		if (refused.isEmpty()) return InteractionResult.SUCCESS_SERVER;
		player.displayClientMessage(Component.translatable(refused.get()), true);
		player.containerMenu.sendAllDataToRemote();
		return InteractionResult.FAIL;
	}

	/** {@link #place(ServerPlayer, ServerLevel, BlockPos, ItemStack, boolean)} for a cell the caller knows is replaceable. */
	public static Optional<String> place(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack stack) {
		return place(player, level, pos, stack, level.getBlockState(pos).canBeReplaced());
	}

	/**
	 * Places the packed Heart at {@code pos}: only the live item, only near a bell inside the current claim, in the same dimension. The block
	 * is set, the claim's Heart moves there, the token is cleared and the item is used up. Buildings the new claim leaves out go red at their
	 * next check (the new epoch checks every building again); their workers keep their jobs.
	 *
	 * @return the lang key of the refusal, or empty when the Heart stands at {@code pos} now
	 */
	public static Optional<String> place(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack stack, boolean replaceable) {
		MinecraftServer server = level.getServer();
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty() || !HeartMove.isLive(token(stack), village.get().packedToken())) {
			return Optional.of("message.villageheart.heart.packed_stale");
		}
		HeartLocation centre = village.get().heart();
		HeartLocation spot = VillageClaims.locate(level, pos);
		boolean near = centre.dimension().equals(spot.dimension()) && dev.villageheart.core.ClaimGeometry.inClaim(centre, spot);
		HeartMove.Spot check = HeartMove.checkSpot(centre, spot, near ? VillageClaims.bellDistance(level, pos) : -1);
		if (check != HeartMove.Spot.OK) return Optional.of(check.langKey());
		BlockState heart = ModBlocks.VILLAGE_HEART.defaultBlockState();
		if (!replaceable || !level.isInWorldBounds(pos) || !level.mayInteract(player, pos)
				|| !level.isUnobstructed(heart, pos, CollisionContext.of(player))) {
			return Optional.of("message.villageheart.heart.move.blocked");
		}
		level.setBlock(pos, heart, Block.UPDATE_ALL);
		stack.shrink(1);
		standAt(level, pos);
		level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
		tell(server, Rank.RESIDENT, Component.translatable("message.villageheart.heart.placed", pos.getX(), pos.getY(), pos.getZ()));
		VillageHeart.LOG.info("{} placed the Heart of the village of {} at {} (from {})", player.getGameProfile().name(), village.get().ownerName(),
				spot, centre);
		return Optional.empty();
	}

	/** The block stands: the claim follows it, and markers the new claim reaches are adopted. */
	private static void standAt(ServerLevel level, BlockPos pos) {
		dev.villageheart.siege.SiegeDamage.flush(level.getServer()); // the new epoch reads the wall cracks back from the claim
		VillageClaims.data(level.getServer()).placeHeart(VillageClaims.locate(level, pos));
		HeartFacts.invalidate();
		dev.villageheart.building.MarkerAdoption.adoptLoaded(level, pos);
	}

	// ---- lost ------------------------------------------------------------------------------------

	/**
	 * An item entity left its level. The live Packed Heart was lost when it was killed ({@code /kill}), fell out of the world or despawned.
	 * Picked up, taken by a hopper or saved with its chunk is no loss. Damage (lava, fire, explosions, cactus) is seen by the item itself.
	 */
	static void onItemRemoved(ItemEntity item, ServerLevel level) {
		Entity.RemovalReason reason = item.getRemovalReason();
		if (reason == null || token(item.getItem()) == 0L) return;
		boolean lost = reason == Entity.RemovalReason.KILLED
				|| (reason == Entity.RemovalReason.DISCARDED && (item.getAge() >= ITEM_LIFETIME || item.getY() < level.getMinY() - 64));
		if (lost) onLost(item.getItem(), level.getServer());
	}

	/** The item holding {@code stack} was destroyed: when it held the live token, the Heart goes home. */
	public static void onLost(ItemStack stack, MinecraftServer server) {
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty() || !HeartMove.isLive(token(stack), village.get().packedToken())) return;
		VillageHeart.LOG.info("The live Packed Heart of the village of {} was lost: sending the Heart home", village.get().ownerName());
		sendHome(server);
	}

	/**
	 * Sends a packed Heart home ({@link HeartMove#pickHome}): its old spot when it is free, else the nearest free cell still near a bell
	 * inside the claim. Nothing is replaced. The Owner and Stewards get a chat line with the coordinates. Empty when the village is not packed
	 * or no cell was free (the Heart stays packed; an operator can try again with {@code /villageheart heart home}).
	 */
	public static Optional<HeartLocation> sendHome(MinecraftServer server) {
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty() || !village.get().packed()) return Optional.empty();
		HeartLocation old = village.get().heart();
		ServerLevel level = Workers.levelOf(server, old);
		if (level == null) return Optional.empty();
		Optional<HeartLocation> home = HeartMove.pickHome(old, loc -> free(level, pos(loc)), loc -> VillageClaims.bellDistance(level, pos(loc)));
		if (home.isEmpty()) {
			VillageHeart.LOG.warn("The packed Heart of the village of {} found no free spot near {}", village.get().ownerName(), old);
			tell(server, Rank.STEWARD, Component.translatable("message.villageheart.heart.no_home", old.x(), old.y(), old.z()));
			return Optional.empty();
		}
		BlockPos pos = pos(home.get());
		level.setBlock(pos, ModBlocks.VILLAGE_HEART.defaultBlockState(), Block.UPDATE_ALL);
		standAt(level, pos);
		tell(server, Rank.STEWARD, Component.translatable("message.villageheart.heart.went_home", pos.getX(), pos.getY(), pos.getZ()));
		VillageHeart.LOG.info("The Heart of the village of {} went home to {}", village.get().ownerName(), home.get());
		return home;
	}

	/** A cell the Heart can stand in without replacing anything: air or a replaceable block (grass, snow, water), inside the world. */
	private static boolean free(ServerLevel level, BlockPos pos) {
		return level.isInWorldBounds(pos) && level.getBlockState(pos).canBeReplaced();
	}

	private static BlockPos pos(HeartLocation loc) { return new BlockPos(loc.x(), loc.y(), loc.z()); }

	// ---- the two-step break ----------------------------------------------------------------------

	/**
	 * A player who may release the village breaks the claimed Heart (Kees, 2026-12-20): the first break does not happen and chat says how
	 * to move it; a second break by the same player within {@link dev.villageheart.core.Balance#HEART_BREAK_CONFIRM_TICKS} releases.
	 *
	 * @return true when this break releases the village
	 */
	public static boolean confirmBreak(ServerPlayer player, MinecraftServer server) {
		HeartMove.BreakStep step = HeartMove.onBreak(breakArm, player.getUUID(), server.getTickCount());
		breakArm = step.armed();
		if (!step.release()) player.sendSystemMessage(Component.translatable("message.villageheart.heart.break_warn"));
		return step.release();
	}

	// ---- messages --------------------------------------------------------------------------------

	/** A chat line to every online player of rank {@code min} or higher. */
	private static void tell(MinecraftServer server, Rank min, Component line) {
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			UUID id = p.getUUID();
			if (village.get().rankOf(id).atLeast(min)) p.sendSystemMessage(line);
		}
	}
}
