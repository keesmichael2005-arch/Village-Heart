package dev.villageheart.gametest;

import static dev.villageheart.gametest.AppealTestSupport.*;
import static dev.villageheart.gametest.BuildingTestSupport.YARD;
import static dev.villageheart.gametest.BuildingTestSupport.assertStatus;
import static dev.villageheart.gametest.BuildingTestSupport.begin;
import static dev.villageheart.gametest.BuildingTestSupport.inside;

import dev.villageheart.block.MarkerStatus;
import dev.villageheart.core.appeal.AppealBand;
import dev.villageheart.core.appeal.AppealRules;
import dev.villageheart.core.appeal.HouseFacts;
import dev.villageheart.core.appeal.HouseScore;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.level.block.Blocks;

/** Village appeal (#134) in the world: a House's light, space, decoration and windows from its room scan. Helpers in {@link AppealTestSupport}. */
public class AppealGameTests {

	/** A bare House (one bed, one torch in a corner, no glass) is Plain at best; glass, lanterns, a painting and carpets raise it. */
	@GameTest(environment = "villageheart-gametest:appeal_bare", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void aBareHouseIsPlainAndDecorationRaisesIt(GameTestHelper h) {
		BlockPos[] m = new BlockPos[1];
		int[] bare = {-1};
		begin(h).thenExecute(() -> m[0] = bigHouse(h, new int[] {0, 0})).thenWaitUntil(() -> {
			assertStatus(h, m[0], MarkerStatus.VALID);
			HouseFacts f = mustHave(h, m[0]);
			h.assertValueEqual(SIDE * SIDE, f.floor(), "floor cells (the two over the bed stand on it)");
			h.assertValueEqual(1, f.beds(), "beds");
			h.assertValueEqual(0, f.decor(), "decoration");
			h.assertValueEqual(0, f.windows(), "windows");
			h.assertTrue(f.litFloor() > 0, "the torch lights its corner: " + f);
		}).thenExecute(() -> {
			HouseFacts f = mustHave(h, m[0]);
			HouseScore s = AppealRules.house(f);
			h.assertTrue(f.darkFloor() > 0, "the far corners are dark: " + f);
			h.assertTrue(s.band() == AppealBand.BLEAK || s.band() == AppealBand.PLAIN, "a bare House is Bleak or Plain: " + s.total() + " " + f);
			bare[0] = s.total();
			// glass in the south wall, a pane and tinted glass in the east wall
			for (int x = 2; x <= 5; x++) h.setBlock(HOUSE.offset(x, 2, SIDE + 1), Blocks.GLASS);
			h.setBlock(HOUSE.offset(SIDE + 1, 2, 3), Blocks.GLASS_PANE);
			h.setBlock(HOUSE.offset(SIDE + 1, 2, 6), Blocks.TINTED_GLASS);
			for (int[] l : new int[][] {{8, 0}, {0, 8}, {4, 6}}) h.setBlock(inside(HOUSE, l[0], 0, l[1]), Blocks.LANTERN);
			for (int[] c : new int[][] {{2, 2}, {3, 2}, {5, 2}, {6, 2}, {2, 6}}) h.setBlock(inside(HOUSE, c[0], 0, c[1]), Blocks.RED_CARPET);
			Painting p = Painting.create(h.getLevel(), h.absolutePos(inside(HOUSE, 0, 1, 4)), Direction.EAST)
					.orElseThrow(() -> h.assertionException("a painting fits on the west wall"));
			h.getLevel().addFreshEntity(p);
			recheck(h, m[0]);
		}).thenWaitUntil(() -> {
			HouseFacts f = mustHave(h, m[0]);
			h.assertValueEqual(6, f.windows(), "glass, a pane and tinted glass in the walls");
			h.assertValueEqual(3 + 5 + 1, f.decor(), "three lanterns, five carpets and a painting");
			h.assertValueEqual(SIDE * SIDE, f.floor(), "the floor over a carpet still counts");
		}).thenExecute(() -> {
			HouseScore s = score(h, m[0]);
			h.assertTrue(s.total() > bare[0], "decorated " + s.total() + " > bare " + bare[0]);
			h.assertTrue(s.windows() > 0 && s.decor() > 0, "windows and decoration score: " + s);
			VillageTestSupport.done(h);
		});
	}

	/** Torches in the middle and every corner light the whole floor; taking one corner's away leaves dark spots and lowers the light part. */
	@GameTest(environment = "villageheart-gametest:appeal_dark", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void aDarkCornerLowersTheLightPart(GameTestHelper h) {
		BlockPos[] m = new BlockPos[1];
		double[] lit = {-1};
		begin(h).thenExecute(() -> m[0] = bigHouse(h, new int[] {0, 0}, new int[] {8, 0}, new int[] {0, 8}, new int[] {8, 8}, new int[] {4, 4}))
				.thenWaitUntil(() -> {
					assertStatus(h, m[0], MarkerStatus.VALID);
					HouseFacts f = mustHave(h, m[0]);
					h.assertValueEqual(0, f.darkFloor(), "every floor cell is lit: " + f);
				}).thenExecute(() -> {
					lit[0] = score(h, m[0]).light();
					h.assertTrue(Math.abs(lit[0] - 25.0) < 1e-9, "full light points: " + lit[0]);
					h.setBlock(inside(HOUSE, 0, 0, 8), Blocks.AIR);
					recheck(h, m[0]);
				}).thenWaitUntil(() -> {
					HouseFacts f = mustHave(h, m[0]);
					h.assertValueEqual(3, f.darkFloor(), "the corner's three far cells are dark: " + f);
				}).thenExecute(() -> {
					HouseScore s = score(h, m[0]);
					h.assertTrue(s.light() < lit[0], "light " + s.light() + " < " + lit[0]);
					VillageTestSupport.done(h);
				});
	}

	/** Forty flower pots count forty items, and still score less than the decoration cap. */
	@GameTest(environment = "villageheart-gametest:appeal_pots", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void fortyFlowerPotsDoNotPassTheDecorationCap(GameTestHelper h) {
		BlockPos[] m = new BlockPos[1];
		begin(h).thenExecute(() -> {
			m[0] = bigHouse(h, new int[] {0, 0});
			for (int k = 2; k <= 6; k++) for (int i = 0; i <= 7; i++) h.setBlock(inside(HOUSE, i, 0, k), (i + k) % 2 == 0 ? Blocks.FLOWER_POT : Blocks.POTTED_POPPY);
		}).thenWaitUntil(() -> {
			assertStatus(h, m[0], MarkerStatus.VALID);
			h.assertValueEqual(40, mustHave(h, m[0]).decor(), "forty pots, empty or planted");
		}).thenExecute(() -> {
			HouseScore s = score(h, m[0]);
			double twenty = AppealRules.house(new HouseFacts(81, 0, 1, 20, 0)).decor();
			h.assertTrue(s.decor() < 25.0, "under the cap: " + s.decor());
			h.assertTrue(s.decor() > twenty, "more than twenty items give: " + s.decor() + " > " + twenty);
			h.assertTrue(s.total() <= 100, "a score is at most 100");
			VillageTestSupport.done(h);
		});
	}

	/** A House that turns invalid loses its score; it comes back with the next valid check. */
	@GameTest(environment = "villageheart-gametest:appeal_invalid", structure = YARD, skyAccess = true, maxTicks = 1200)
	public void anInvalidHouseHasNoScore(GameTestHelper h) {
		BlockPos m = GrowthTestSupport.marker(HOUSE);
		BlockPos torch = inside(HOUSE, 2, 0, 3);
		begin(h).thenExecute(() -> GrowthTestSupport.buildHouse(h, HOUSE, 1)).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.VALID);
			h.assertTrue(facts(h, m).isPresent(), "a valid House is scored");
		}).thenExecute(() -> {
			h.setBlock(torch, Blocks.AIR);
			recheck(h, m);
		}).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.INVALID);
			h.assertTrue(facts(h, m).isEmpty(), "an invalid House has no score");
		}).thenExecute(() -> {
			h.setBlock(torch, Blocks.TORCH);
			recheck(h, m);
		}).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.VALID);
			h.assertTrue(facts(h, m).isPresent(), "scored again once valid");
		}).thenExecute(() -> VillageTestSupport.done(h));
	}
}
