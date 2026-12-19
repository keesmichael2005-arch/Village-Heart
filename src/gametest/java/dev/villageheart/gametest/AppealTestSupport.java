package dev.villageheart.gametest;

import dev.villageheart.appeal.VillageAppeal;
import dev.villageheart.building.Buildings;
import dev.villageheart.core.appeal.OutdoorFacts;
import dev.villageheart.core.appeal.OutdoorScore;
import dev.villageheart.worker.walk.WalkMaps;
import net.minecraft.gametest.framework.GameTestSequence;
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

	/** Grass under the whole yard, so the ground there is natural ground, not road. */
	public static void grassYard(GameTestHelper h) { LumberTestSupport.grass(h, 0, 0, 31, 31); }

	/** A cobblestone path under the cells of z {@code z}, from x {@code x0} to {@code x1} (the cells stand at y 0). */
	public static void path(GameTestHelper h, int x0, int x1, int z) {
		for (int x = x0; x <= x1; x++) h.setBlock(new BlockPos(x, -1, z), Blocks.COBBLESTONE);
	}

	/**
	 * Waits for the yard's walk map, then runs one outdoor survey the way the dawn starts it and waits for its end; {@code out[0]} gets the
	 * facts it put on the village. Asserts the survey took more than one tick.
	 */
	public static GameTestSequence survey(GameTestHelper h, GameTestSequence seq, OutdoorFacts[] out) {
		long[] t0 = new long[1];
		return seq.thenWaitUntil(() -> {
			BlockPos a = h.absolutePos(BlockPos.ZERO), b = h.absolutePos(new BlockPos(31, 0, 31));
			h.assertTrue(WalkMaps.ensure(h.getLevel(), Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()),
					Math.max(a.getZ(), b.getZ())), "the yard's walk map is built");
		}).thenIdle(3).thenExecute(() -> {
			var server = h.getLevel().getServer();
			t0[0] = h.getTick();
			VillageAppeal.start(server, VillageClaims.current(server).orElseThrow(), 0);
			h.assertTrue(VillageAppeal.surveying(), "the survey runs over several ticks");
		}).thenWaitUntil(() -> h.assertFalse(VillageAppeal.surveying(), "the survey ended")).thenExecute(() -> {
			h.assertTrue(h.getTick() - t0[0] > 1, "spread over ticks: " + (h.getTick() - t0[0]));
			out[0] = book(h).outdoor();
			h.assertTrue(out[0] != null, "the outdoors is scored");
		});
	}

	/** The facts a {@link #survey} found; fails the test (never a NullPointerException, which would stop the whole server) when it found none. */
	public static OutdoorFacts got(GameTestHelper h, OutdoorFacts[] out) {
		if (out[0] == null) throw h.assertionException("the survey put no outdoor facts on the village");
		return out[0];
	}

	public static OutdoorScore outdoorScore(OutdoorFacts f) { return dev.villageheart.core.appeal.AppealRules.outdoor(f); }
}
