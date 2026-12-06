package dev.villageheart.death;

import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.heart.VillagerNames;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.world.VillageClaims;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

/** Chat when a villager in the log dies: name, job, and the block they died on. Residents and above. */
public final class DeathFeedback {
	private DeathFeedback() {}

	public static void tell(Villager villager, Optional<WorkerData> worker) {
		MinecraftServer server = villager.level().getServer();
		if (server == null) return;
		BlockPos at = villager.blockPosition();
		String name = villager.hasCustomName() ? villager.getCustomName().getString() : VillagerNames.of(villager.getUUID());
		String job = worker.map(w -> w.job().displayName()).orElse("Villager");
		Component line = Component.translatable("message.villageheart.villager_died", name, job, at.getX(), at.getY(), at.getZ());
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (village.get().rankOf(p.getUUID()).atLeast(Rank.RESIDENT)) p.sendSystemMessage(line);
		}
	}
}
