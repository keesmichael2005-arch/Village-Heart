package dev.villageheart.worker.job;

import dev.villageheart.core.Balance;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.worker.StandChoice;
import dev.villageheart.room.RoomScans;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * The floor cell beside a workstation or a chest. Pathing at the block itself climbs onto it; the villager stands on an
 * open side instead, same floor, one step away.
 */
public final class WorkstationStand {
	/**
	 * How close the walk must get to the centre of the stand cell. A reach of 1 stops a block short, which is two blocks
	 * from the workstation, and the job then counts that as arrived and never steps in.
	 */
	public static final double REACH = 0.45;

	private WorkstationStand() {}

	/** True when the villager's feet are on a horizontal neighbour of {@code block}, on the same floor. On top of it is not beside it. */
	public static boolean at(Villager villager, BlockPos block) {
		BlockPos feet = villager.blockPosition();
		if (feet.getY() != block.getY()) return false;
		int dx = Math.abs(feet.getX() - block.getX());
		int dz = Math.abs(feet.getZ() - block.getZ());
		return dx + dz == 1;
	}

	/**
	 * The first open side of {@code block}, in north, east, south, west order. The same side every time, so a walk does
	 * not retarget as the villager moves. The block itself when every side is blocked.
	 */
	public static BlockPos spot(ServerLevel level, BlockPos block, Vec3 from) {
		List<Pos> open = new ArrayList<>(4);
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos n = block.relative(d);
			if (standable(level, n)) open.add(RoomScans.pos(n));
		}
		return StandChoice.nearest(open, RoomScans.pos(block)).map(RoomScans::blockPos).orElse(block);
	}

	/**
	 * Where a worker stands to put goods in the chest at {@code box}: an open side at the chest's height, or failing that an open cell
	 * beside it up to {@link Balance#CHEST_REACH_BELOW} blocks lower (the floor beside a stack of chests, #76). Empty when there is none.
	 */
	public static Optional<BlockPos> chestSpot(ServerLevel level, BlockPos box) {
		Pos at = RoomScans.pos(box);
		List<Pos> open = new ArrayList<>();
		for (Pos p : StandChoice.chestSides(at, Balance.CHEST_REACH_BELOW)) {
			if (!standable(level, RoomScans.blockPos(p))) continue;
			boolean clear = true;
			for (Pos o : StandChoice.reachOver(p, at)) {
				BlockPos c = RoomScans.blockPos(o);
				if (!level.getBlockState(c).getCollisionShape(level, c).isEmpty()) clear = false;
			}
			if (clear) open.add(p);
		}
		return StandChoice.nearest(open, at).map(RoomScans::blockPos);
	}

	private static boolean standable(ServerLevel level, BlockPos c) {
		if (level.getChunkSource().getChunkNow(c.getX() >> 4, c.getZ() >> 4) == null) return false;
		if (level.getBlockState(c.below()).getCollisionShape(level, c.below()).isEmpty()) return false;
		if (!level.getBlockState(c).getCollisionShape(level, c).isEmpty()) return false;
		return level.getBlockState(c.above()).getCollisionShape(level, c.above()).isEmpty();
	}
}
