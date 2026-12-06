package dev.villageheart.worker.path;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.path.RoadRoute;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Glue between {@link RoadRoute} and a hired walk: the waypoints a long walk is cut into. Roads lead where a villager needs to go, so a
 * walk with a road within {@link Balance#ROUTE_ROAD_REACH} blocks of both ends goes to the road, follows it, and leaves it. A walk with no
 * such road gets no waypoints and is left to the vanilla pathfinder. Each walk that is long enough logs one line saying which.
 */
public final class VillageRoutes {
	private static long budgetTick = Long.MIN_VALUE;
	private static int budgetUsed;

	private VillageRoutes() {}

	/** True when a plan may be made this tick; every call that returns true counts against {@link Balance#ROUTE_PLANS_PER_TICK}. */
	public static boolean takePlan(long now) {
		if (now != budgetTick) {
			budgetTick = now;
			budgetUsed = 0;
		}
		if (budgetUsed >= Balance.ROUTE_PLANS_PER_TICK) return false;
		budgetUsed++;
		return true;
	}

	/**
	 * The feet positions to walk to, in order, before the final leg to {@code goal}: where the road is entered, along it, and where it is
	 * left. Empty when the walk is short or no road is worth taking.
	 *
	 * @param from where the walker stands (its feet block)
	 * @param goal the block it is walking to
	 */
	public static List<BlockPos> waypoints(ServerLevel level, BlockPos from, BlockPos goal) {
		List<BlockPos> out = new ArrayList<>();
		long dx = from.getX() - goal.getX(), dz = from.getZ() - goal.getZ();
		if (dx * dx + dz * dz < (long) Balance.ROUTE_MIN_WALK * Balance.ROUTE_MIN_WALK) return out;
		Set<Long> roads = VillagePaths.cells();
		List<Pos> route = RoadRoute.plan(roads, from.getX(), from.getZ(), goal.getX(), goal.getZ(), Balance.ROUTE_ROAD_REACH);
		if (route.isEmpty()) {
			VillageHeart.LOG.info("[route] {} -> {}: no road ({} road columns), walking straight", from.toShortString(), goal.toShortString(), roads.size());
			return out;
		}
		for (Pos p : RoadRoute.waypoints(route, Balance.ROUTE_WAYPOINT_SPACING)) {
			if (!level.hasChunk(p.x() >> 4, p.z() >> 4)) continue;
			out.add(new BlockPos(p.x(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.x(), p.z()), p.z()));
		}
		VillageHeart.LOG.info("[route] {} -> {}: road of {} columns, {} waypoints", from.toShortString(), goal.toShortString(), route.size(), out.size());
		return out;
	}

	/** Forget the plan budget (a test starts a new tick count). */
	public static void clearForTests() {
		budgetTick = Long.MIN_VALUE;
		budgetUsed = 0;
	}
}
