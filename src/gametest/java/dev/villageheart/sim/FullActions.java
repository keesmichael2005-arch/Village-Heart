package dev.villageheart.sim;

import dev.villageheart.VillageHeart;
import dev.villageheart.block.MarkerBlock;
import dev.villageheart.block.MarkerBlocks;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.sim.ScenarioAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The outdoor sites of the {@code full} scenario (M26): a Mineshaft and a cow Pen (#61), placed the way {@code training_yard} places its marker
 * (site-relative {@code at}, an oak fence post, the marker hanging on the post's south face).
 */
final class FullActions {
	private FullActions() {}

	private static void set(ServerLevel level, BlockPos p, BlockState s) { level.setBlock(p, s, Block.UPDATE_CLIENTS); }

	private static void marker(ServerLevel level, BuildingType type, BlockPos post, String what) {
		set(level, post, Blocks.OAK_FENCE.defaultBlockState());
		BlockPos marker = post.south();
		BlockState m = MarkerBlocks.BLOCKS.get(type).defaultBlockState().setValue(MarkerBlock.FACING, Direction.SOUTH);
		if (!m.canSurvive(level, marker)) throw new IllegalStateException(what + ": the marker has no support at " + marker.toShortString());
		set(level, marker, m);
		VillageHeart.LOG.info("[sim] {} at {}", what, marker.toShortString());
	}

	private static BlockPos at(Host ctx, ScenarioAction a, String what) {
		BlockPos site = ctx.site();
		if (site == null) throw new IllegalStateException(what + " needs a site action first");
		var at = (java.util.List<?>) a.fields().get("at");
		return new BlockPos(site.getX() + ((Number) at.get(0)).intValue(), site.getY(), site.getZ() + ((Number) at.get(1)).intValue());
	}

	/**
	 * {@code pen} (#61): a ring of oak fence around {@code size} grass floor blocks (its north-west corner at {@code at}), with {@code count}
	 * adult animals of one kind inside and the Pen marker hanging on the outside of the north fence, facing north.
	 */
	static void pen(Host ctx, ScenarioAction a) {
		ServerLevel level = ctx.level();
		BlockPos g = at(ctx, a, "pen");
		var size = (java.util.List<?>) a.fields().get("size");
		int w = ((Number) size.get(0)).intValue(), d = ((Number) size.get(1)).intValue();
		int y = g.getY() + 1;
		for (int x = -1; x <= w; x++) for (int z = -1; z <= d; z++) {
			BlockPos floor = new BlockPos(g.getX() + x, g.getY(), g.getZ() + z);
			set(level, floor, Blocks.GRASS_BLOCK.defaultBlockState());
			for (int h = 1; h <= 3; h++) set(level, floor.above(h), Blocks.AIR.defaultBlockState());
			boolean edge = x == -1 || x == w || z == -1 || z == d;
			if (edge) set(level, new BlockPos(floor.getX(), y, floor.getZ()), Blocks.OAK_FENCE.defaultBlockState());
		}
		BlockPos post = new BlockPos(g.getX() + w / 2, y, g.getZ() - 1);
		BlockPos marker = post.north();
		BlockState m = MarkerBlocks.BLOCKS.get(BuildingType.PEN).defaultBlockState().setValue(MarkerBlock.FACING, Direction.NORTH);
		if (!m.canSurvive(level, marker)) throw new IllegalStateException("pen: the marker has no support at " + marker.toShortString());
		set(level, marker, m);
		String animal = (String) a.fields().get("animal");
		int count = ((Number) a.fields().get("count")).intValue();
		var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(animal));
		for (int i = 0; i < count; i++) {
			var e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			if (e == null) continue;
			e.snapTo(g.getX() + 0.5 + (i % w), y, g.getZ() + 0.5 + (i / w) % d, 0, 0);
			if (e instanceof net.minecraft.world.entity.Mob mob) mob.setPersistenceRequired();
			level.addFreshEntity(e);
		}
		VillageHeart.LOG.info("[sim] pen of {} {} at {}", count, animal, marker.toShortString());
	}

	/**
	 * {@code mineshaft}: a one-block shaft from the surface down to a 3 x 3 floor two blocks high, {@code depth} (default 14) below the marker. Eight rails and a
	 * torch lie on the floor, which rests on stone (rails need support). The geometry of M16's tests, scaled to the depth.
	 */
	static void mineshaft(Host ctx, ScenarioAction a) {
		ServerLevel level = ctx.level();
		BlockPos g = at(ctx, a, "mineshaft");
		int depth = a.fields().get("depth") instanceof Number n ? n.intValue() : 14;
		int markerY = g.getY() + 1;
		int lowest = markerY - depth;
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			set(level, new BlockPos(g.getX() + x, lowest - 1, g.getZ() + z), Blocks.STONE.defaultBlockState());
			for (int y = lowest; y <= lowest + 1; y++) set(level, new BlockPos(g.getX() + x, y, g.getZ() + z), air);
			// a one-block collar of stone around the shaft above the floor keeps the walls solid where the ground is soft
			if (x != 0 || z != 0) for (int y = lowest + 2; y <= g.getY(); y++) {
				BlockPos p = new BlockPos(g.getX() + x, y, g.getZ() + z);
				if (y < g.getY() && level.getBlockState(p).isAir()) set(level, p, Blocks.STONE.defaultBlockState());
			}
		}
		for (int y = lowest + 2; y <= g.getY(); y++) set(level, new BlockPos(g.getX(), y, g.getZ()), air);
		int n = 0;
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			set(level, new BlockPos(g.getX() + x, lowest, g.getZ() + z), n < 8 ? Blocks.RAIL.defaultBlockState() : Blocks.TORCH.defaultBlockState());
			n++;
		}
		marker(level, BuildingType.MINESHAFT, new BlockPos(g.getX(), markerY, g.getZ() - 1), "mineshaft");
	}
}
