package dev.villageheart.build;

import dev.villageheart.build.net.PendingBuildsPayload;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.blueprint.PendingBuilds;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.item.ModItems;
import dev.villageheart.world.VillageClaims;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Tells a player holding the Blueprint Book (either hand) where the village's placed-but-unfinished plans are, so their client can draw
 * faint holograms. Sent only when the list changes, and an empty list once when the book is put away. Rules: {@link PendingBuilds}.
 */
public final class PendingBuildsSync {
	private PendingBuildsSync() {}

	/** How often each player is looked at, in ticks. */
	public static final int CHECK_TICKS = 10;

	private static final Map<UUID, List<PendingBuilds.Entry>> LAST = new HashMap<>();

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(PendingBuildsSync::onEndTick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST.remove(handler.getPlayer().getUUID()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> LAST.clear());
	}

	private static void onEndTick(MinecraftServer server) {
		if (server.getTickCount() % CHECK_TICKS != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) update(server, player);
	}

	/** True when a Blueprint Book is in either hand. */
	public static boolean holdsBook(ServerPlayer player) {
		return player.getMainHandItem().is(ModItems.BLUEPRINT_BOOK) || player.getOffhandItem().is(ModItems.BLUEPRINT_BOOK);
	}

	/** The list this player should have now: empty unless a book is held. */
	public static List<PendingBuilds.Entry> wanted(MinecraftServer server, ServerPlayer player) {
		if (!holdsBook(player)) return List.of();
		List<dev.villageheart.core.blueprint.BuildJob> jobs = VillageClaims.current(server).map(VillageState::builds).orElse(List.of());
		return PendingBuilds.of(jobs, player.level().dimension().identifier().toString());
	}

	/** Sends the list when it differs from what this player last got. Returns whether it sent. */
	public static boolean update(MinecraftServer server, ServerPlayer player) {
		List<PendingBuilds.Entry> now = wanted(server, player);
		List<PendingBuilds.Entry> before = LAST.getOrDefault(player.getUUID(), List.of());
		if (now.equals(before)) return false;
		if (!ServerPlayNetworking.canSend(player, PendingBuildsPayload.TYPE)) return false;
		LAST.put(player.getUUID(), now);
		HeartNetwork.send(player, new PendingBuildsPayload(now));
		return true;
	}

	public static void reset() { LAST.clear(); }
}
