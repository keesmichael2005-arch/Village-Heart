package dev.villageheart.worker.path;

import dev.villageheart.core.VillageState;
import dev.villageheart.world.VillageSystem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Rebuilds the live path map about once a second. */
public final class VillagePathSystem implements VillageSystem {
	public static final VillagePathSystem INSTANCE = new VillagePathSystem();

	private VillagePathSystem() {}

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		if (server.getTickCount() % 20 != 0) return;
		ServerLevel level = dev.villageheart.worker.Workers.levelOf(server, village.heart());
		if (level == null) return;
		VillagePaths.refresh(level, village);
	}
}
