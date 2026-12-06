package dev.villageheart.worker;

import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.heart.VillagerNames;
import dev.villageheart.world.VillageClaims;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Chat when a hired villager stalls on a walk. Same flood cap as {@link LevelUpFeedback}: a few names, then “and N more”.
 */
public final class StuckWalkFeedback {
	public static final int MAX_LINES_PER_TICK = LevelUpFeedback.MAX_LINES_PER_TICK;

	private static Consumer<UUID> sink;
	/** Where each villager was when it was last reported: standing there still is not news (a job tries the same target again). */
	private static final java.util.Map<UUID, net.minecraft.core.BlockPos> TOLD_AT = new java.util.HashMap<>();
	private static int linesThisTick;
	private static int overflow;
	private static long tick = Long.MIN_VALUE;

	private StuckWalkFeedback() {}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(StuckWalkFeedback::flush);
	}

	public static void setSinkForTest(Consumer<UUID> s) { sink = s; }

	public static void resetForTests() {
		sink = null;
		TOLD_AT.clear();
		linesThisTick = 0;
		overflow = 0;
		tick = Long.MIN_VALUE;
	}

	public static void tell(Villager villager) {
		if (villager.blockPosition().equals(TOLD_AT.put(villager.getUUID(), villager.blockPosition()))) return;
		if (sink != null) sink.accept(villager.getUUID());
		MinecraftServer server = villager.level().getServer();
		if (server == null) return;
		if (!claim(server)) {
			overflow++;
			return;
		}
		var at = villager.blockPosition();
		tell(server, Component.translatable("message.villageheart.worker_stuck", nameOf(villager), at.getX(), at.getY(), at.getZ()));
	}

	private static boolean claim(MinecraftServer server) {
		long now = server.getTickCount();
		if (now != tick) {
			flush(server);
			tick = now;
			linesThisTick = 0;
		}
		if (linesThisTick >= MAX_LINES_PER_TICK) return false;
		linesThisTick++;
		return true;
	}

	private static void flush(MinecraftServer server) {
		if (overflow > 0) {
			int n = overflow;
			overflow = 0;
			tell(server, Component.translatable("message.villageheart.workers_stuck_more", n));
		}
		linesThisTick = 0;
		tick = Long.MIN_VALUE;
	}

	private static String nameOf(Villager v) {
		return v.hasCustomName() ? v.getCustomName().getString() : VillagerNames.of(v.getUUID());
	}

	private static void tell(MinecraftServer server, Component line) {
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (village.get().rankOf(p.getUUID()).atLeast(Rank.RESIDENT)) p.sendSystemMessage(line);
		}
	}
}
