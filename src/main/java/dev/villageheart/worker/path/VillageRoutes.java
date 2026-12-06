package dev.villageheart.worker.path;

import dev.villageheart.core.Balance;
import dev.villageheart.core.path.PathPlanner;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Glue between {@code core.path.PathPlanner} and a hired walk: the waypoints a long walk is cut into. A walk the planner has nothing
 * to say about (short, or no way found) gets no waypoints and is left to the vanilla pathfinder. A straight route is walked in legs too:
 * the legs keep the walk on the surface, where vanilla's own search can slip into a cave under a hill.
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
	 * The feet positions to walk to, in order, before the final leg to {@code goal}; empty when the walk is short or no route was found.
	 *
	 * @param from where the walker stands (its feet block)
	 * @param goal the block it is walking to (a standing spot beside the thing it is going to)
	 */
	public static List<BlockPos> waypoints(ServerLevel level, BlockPos from, BlockPos goal) {
		List<BlockPos> out = new ArrayList<>();
		long dx = from.getX() - goal.getX(), dz = from.getZ() - goal.getZ();
		if (dx * dx + dz * dz < (long) Balance.ROUTE_MIN_WALK * Balance.ROUTE_MIN_WALK) return out;
		PathPlanner.Route route = PathPlanner.plan(RouteTerrain.of(level), new Pos(from.getX(), from.getY() - 1, from.getZ()),
				new Pos(goal.getX(), goal.getY() - 1, goal.getZ()));
		if (route == null) return out;
		for (Pos p : route.waypoints(Balance.ROUTE_WAYPOINT_SPACING)) out.add(new BlockPos(p.x(), p.y() + 1, p.z()));
		return out;
	}

	/** Forget the ground the planner has read (a test builds a new world under the same coordinates). */
	public static void clearForTests() {
		RouteTerrain.clearCache();
		budgetTick = Long.MIN_VALUE;
		budgetUsed = 0;
	}
}
