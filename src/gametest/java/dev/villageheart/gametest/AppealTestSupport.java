package dev.villageheart.gametest;

import dev.villageheart.building.Buildings;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.appeal.HouseScore;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.world.VillageClaims;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * Helpers for the appeal GameTests (#134). Each test declares its own environment {@code appeal_<name>}, uses the {@code yard} structure
 * with sky access, starts with {@link BuildingTestSupport#begin} and ends with {@link VillageTestSupport#done}.
 */
public final class AppealTestSupport {
	/** The big House: a 9 x 9 room, 3 high, door in the north wall at interior x 4. */
	public static final BlockPos HOUSE = new BlockPos(4, 0, 6);
	public static final int SIDE = 9;

	private AppealTestSupport() {}

	public static String env(String name) { return "villageheart-gametest:appeal_" + name; }

	public static BlockPos marker(BlockPos origin, int w) { return BuildingTestSupport.markerPos(origin, w); }

	/** A 9 x 9 room with one bed (foot at interior (8, 3), head south) and torches at the given interior (x, z) floor cells; marker placed. */
	public static BlockPos bigHouse(GameTestHelper h, int[]... torches) {
		BuildingTestSupport.room(h, HOUSE, SIDE, SIDE);
		WorkerTestSupport.bed(h, BuildingTestSupport.inside(HOUSE, 8, 0, 3));
		for (int[] t : torches) h.setBlock(BuildingTestSupport.inside(HOUSE, t[0], 0, t[1]), Blocks.TORCH);
		BlockPos m = marker(HOUSE, SIDE);
		BuildingTestSupport.placeMarker(h, BuildingType.HOUSE, m, Direction.NORTH);
		return m;
	}

	public static AppealBook book(GameTestHelper h) {
		return VillageClaims.current(h.getLevel().getServer()).map(VillageState::appeal).orElse(AppealBook.EMPTY);
	}

	public static Optional<HouseFacts> facts(GameTestHelper h, BlockPos markerRel) {
		return book(h).house(BuildingTestSupport.loc(h, markerRel));
	}

	public static HouseFacts mustHave(GameTestHelper h, BlockPos markerRel) {
		return facts(h, markerRel).orElseThrow(() -> h.assertionException("the House at " + markerRel + " is not scored"));
	}

	public static HouseScore score(GameTestHelper h, BlockPos markerRel) {
		return dev.villageheart.core.appeal.AppealRules.house(mustHave(h, markerRel));
	}

	/** Checks the building now (the marker right-click path, without a player). */
	public static void recheck(GameTestHelper h, BlockPos markerRel) {
		HeartLocation loc = BuildingTestSupport.loc(h, markerRel);
		Buildings.request(h.getLevel().getServer(), loc);
	}
}
