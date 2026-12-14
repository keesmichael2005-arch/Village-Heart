package dev.villageheart.worker.walk;

import dev.villageheart.core.Balance;
import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.building.BuildingStatus;
import dev.villageheart.core.walk.RoadLinks;
import dev.villageheart.world.VillageSystem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Keeps the walk map around the village Heart about once a second (a chunk that loaded there gets its piece), and answers the Guide's
 * "lay a path" question on the same map.
 */
public final class WalkMapSystem implements VillageSystem {
	public static final WalkMapSystem INSTANCE = new WalkMapSystem();

	private WalkMapSystem() {}

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		if (server.getTickCount() % 20 != 0) return;
		ServerLevel level = dev.villageheart.worker.Workers.levelOf(server, village.heart());
		if (level == null) return;
		HeartLocation h = village.heart();
		WalkMaps.keepAround(level, h.x(), h.z());
	}

	private static long linkedAt = Long.MIN_VALUE;
	private static boolean linked;

	/** Forgets the cached "lay a path" answer. */
	public static void resetForTests() {
		linkedAt = Long.MIN_VALUE;
		linked = false;
	}

	/**
	 * True when a road links two valid buildings of the village on the walk map (the Guide's "lay a path" step). Worked out at most once
	 * every 100 ticks.
	 */
	public static boolean buildingsShareAPath(MinecraftServer server, VillageState village) {
		long now = server.getTickCount();
		if (linkedAt != Long.MIN_VALUE && now - linkedAt < 100 && now >= linkedAt) return linked;
		linkedAt = now;
		linked = linkedNow(server, village);
		return linked;
	}

	private static boolean linkedNow(MinecraftServer server, VillageState village) {
		ServerLevel level = dev.villageheart.worker.Workers.levelOf(server, village.heart());
		if (level == null) return false;
		String dim = village.heart().dimension();
		List<int[]> pts = new ArrayList<>();
		for (BuildingRecord b : village.buildings()) {
			if (b.status() != BuildingStatus.VALID || !b.marker().dimension().equals(dim)) continue;
			pts.add(new int[] {b.marker().x(), b.marker().y(), b.marker().z()});
		}
		if (pts.size() < 2) return false;
		return RoadLinks.anyLinked(WalkMaps.map(level), pts, Balance.WALK_LINK_REACH, 20_000);
	}
}
