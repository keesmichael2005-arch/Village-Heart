package dev.villageheart.heart;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.RateLimiter;
import dev.villageheart.worker.Workers;
import net.minecraft.server.MinecraftServer;
import dev.villageheart.world.VillageClaims;
import java.util.Optional;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.Nullable;

public final class HeartScreens {
	private HeartScreens() {}

	/** The Heart key (J): presses per player. Cleared with {@link HeartActions#reset} and {@link HeartActions#forget}. */
	public static final RateLimiter OPEN_RATE = new RateLimiter(Balance.HEART_OPEN_RATE_CAPACITY, Balance.HEART_OPEN_RATE_REFILL_TICKS);

	/**
	 * The Heart key (J, server thread): opens the Heart screen of the world's village wherever {@code player} stands, in any
	 * dimension. The menu belongs to the Heart's own level and position, the same as a right-click. Ignored when rate-limited or
	 * when another screen is open; with no village the action bar says so.
	 */
	public static void openFromAfar(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (!OPEN_RATE.tryAcquire(player.getUUID(), server.getTickCount())) return;
		if (player.containerMenu != player.inventoryMenu) return;
		if (dev.villageheart.build.Sandbox.isSandbox(player.level())) {
			player.displayClientMessage(Component.translatable("message.villageheart.sandbox.not_here"), true);
			return;
		}
		Optional<VillageState> village = VillageClaims.current(server);
		ServerLevel heartLevel = village.map(v -> Workers.levelOf(server, v.heart())).orElse(null);
		if (heartLevel == null) {
			player.displayClientMessage(Component.translatable("message.villageheart.heart.no_village_yet"), true);
			return;
		}
		if (village.get().packed()) { // #146: the screen opens again once the Heart is placed
			player.displayClientMessage(Component.translatable("message.villageheart.heart.packed_closed"), true);
			return;
		}
		HeartLocation heart = village.get().heart();
		open(player, heartLevel, new BlockPos(heart.x(), heart.y(), heart.z()));
	}

	/** Opens the Heart screen for {@code player} (server thread). The caller has checked that this Heart holds the village. */
	public static void open(ServerPlayer player, ServerLevel level, BlockPos heart) {
		Optional<HeartSnapshot> opening = HeartMenu.build(level.getServer(), player);
		if (opening.isEmpty()) return;
		int epoch = VillageClaims.data(level.getServer()).epoch();
		HeartOpenData data = new HeartOpenData(heart, opening.get());
		player.openMenu(new ExtendedScreenHandlerFactory<HeartOpenData>() {
			@Override
			public HeartOpenData getScreenOpeningData(ServerPlayer p) { return data; }

			@Override
			public Component getDisplayName() { return Component.translatable("container.villageheart.heart"); }

			@Nullable
			@Override
			public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
				return new HeartMenu(id, inventory, level, player, heart, epoch, data.snapshot());
			}
		});
	}
}
