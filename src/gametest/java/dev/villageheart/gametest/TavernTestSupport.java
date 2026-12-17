package dev.villageheart.gametest;

import dev.villageheart.core.Tier;
import dev.villageheart.core.building.BuildingType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * Helpers for the Tavern GameTests (#116). Each test has its own environment {@code tavern_<name>}, the {@code yard} structure with sky
 * access, {@link BuildingTestSupport#begin} first (bell at (1, 1, 1), the Heart beside it) and {@code VillageTestSupport.done} last.
 *
 * <p>The tavern is a {@link BuildingTestSupport#room} of 6 x 5 at {@link #ORIGIN} (floor 30): door in the north wall at interior x 2, two
 * tables (oak fence and oak pressure plate) at interior (1, 2) and (4, 2), the note block and the jukebox against the south wall, a lantern
 * in the north-west corner.
 */
public final class TavernTestSupport {
	private TavernTestSupport() {}

	public static final BlockPos ORIGIN = new BlockPos(8, 0, 4);
	public static final int W = 6, D = 5;
	public static final BlockPos TABLE_A = BuildingTestSupport.inside(ORIGIN, 1, 0, 2);
	public static final BlockPos TABLE_B = BuildingTestSupport.inside(ORIGIN, 4, 0, 2);
	public static final BlockPos NOTE_BLOCK = BuildingTestSupport.inside(ORIGIN, 0, 0, 4);
	public static final BlockPos JUKEBOX = BuildingTestSupport.inside(ORIGIN, 5, 0, 4);
	public static final BlockPos LANTERN = BuildingTestSupport.inside(ORIGIN, 0, 0, 0);

	public static String env(String name) { return "villageheart-gametest:tavern_" + name; }

	/** Builds the tavern room with {@code tables} tables (0..2) and returns its marker position (not placed yet). */
	public static BlockPos room(GameTestHelper h, int tables) {
		BlockPos marker = BuildingTestSupport.room(h, ORIGIN, W, D);
		BlockPos[] at = {TABLE_A, TABLE_B};
		for (int i = 0; i < tables; i++) table(h, at[i]);
		h.setBlock(NOTE_BLOCK, Blocks.NOTE_BLOCK);
		h.setBlock(JUKEBOX, Blocks.JUKEBOX);
		h.setBlock(LANTERN, Blocks.LANTERN);
		return marker;
	}

	/** A table: an oak fence with an oak pressure plate on it. */
	public static void table(GameTestHelper h, BlockPos fence) {
		h.setBlock(fence, Blocks.OAK_FENCE);
		h.setBlock(fence.above(), Blocks.OAK_PRESSURE_PLATE);
	}

	/** Village tier, the tavern room, its marker placed. Returns the marker. */
	public static BlockPos tavern(GameTestHelper h, int tables) {
		BuildingTestSupport.setTier(h, Tier.VILLAGE);
		BlockPos marker = room(h, tables);
		BuildingTestSupport.placeMarker(h, BuildingType.TAVERN, marker, Direction.NORTH);
		return marker;
	}
}
