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
import dev.villageheart.core.appeal.OutdoorFacts;
import dev.villageheart.core.economy.PayResult;
import net.minecraft.gametest.framework.GameTestSequence;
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

	// ---- the outdoors (step 3) ------------------------------------------------------------------------

	private static final BlockPos HOUSE_A = new BlockPos(2, 0, 8);
	private static final BlockPos HOUSE_B = new BlockPos(20, 0, 8);

	/** Two Houses with no road between them link nothing; a cobblestone path from door to door links both and raises the roads part. */
	@GameTest(environment = "villageheart-gametest:appeal_road", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void aRoadBetweenTwoBuildingsRaisesTheRoadsPart(GameTestHelper h) {
		OutdoorFacts[] before = new OutdoorFacts[1], after = new OutdoorFacts[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			grassYard(h);
			GrowthTestSupport.buildHouse(h, HOUSE_A, 1);
			GrowthTestSupport.buildHouse(h, HOUSE_B, 1);
		}).thenWaitUntil(() -> {
			assertStatus(h, GrowthTestSupport.marker(HOUSE_A), MarkerStatus.VALID);
			assertStatus(h, GrowthTestSupport.marker(HOUSE_B), MarkerStatus.VALID);
		});
		seq = survey(h, seq, before).thenExecute(() -> {
			h.assertValueEqual(2, got(h, before).buildings(), "two valid buildings");
			h.assertValueEqual(0, got(h, before).linked(), "no road joins them");
			path(h, HOUSE_A.getX() + 3, HOUSE_B.getX() + 3, HOUSE_A.getZ() - 2);
		});
		survey(h, seq, after).thenExecute(() -> {
			h.assertValueEqual(2, got(h, after).linked(), "the path joins both");
			h.assertTrue(outdoorScore(got(h, after)).roads() > outdoorScore(got(h, before)).roads(), "roads part up: " + got(h, after));
			VillageTestSupport.done(h);
		});
	}

	/** Torches beside a path light its cells: the light part goes up. */
	@GameTest(environment = "villageheart-gametest:appeal_light", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void aLitPathScoresHigherOnLightThanADarkOne(GameTestHelper h) {
		OutdoorFacts[] dark = new OutdoorFacts[1], lit = new OutdoorFacts[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			grassYard(h);
			path(h, 2, 29, 16);
		});
		seq = survey(h, seq, dark).thenExecute(() -> {
			h.assertTrue(got(h, dark).roadCells() >= 28, "the path's cells are road: " + got(h, dark));
			for (int x = 2; x <= 26; x += 4) h.setBlock(new BlockPos(x, 0, 17), Blocks.TORCH);
		});
		survey(h, seq, lit).thenExecute(() -> {
			h.assertTrue(got(h, lit).litRoadCells() >= got(h, dark).litRoadCells() + 28, "the 28 path cells are lit: " + got(h, dark) + " -> " + got(h, lit));
			h.assertTrue(got(h, lit).litGroundCells() > got(h, dark).litGroundCells(), "and the ground around them");
			h.assertTrue(outdoorScore(got(h, lit)).light() > outdoorScore(got(h, dark)).light(), "light part up");
			VillageTestSupport.done(h);
		});
	}

	/** Six flowers and an oak beside a path raise the flowers-and-trees part by seven; a flower far from any road does not count. */
	@GameTest(environment = "villageheart-gametest:appeal_flowers", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void flowersAndATreeAlongAPathRaiseTheGreeneryPart(GameTestHelper h) {
		OutdoorFacts[] bare = new OutdoorFacts[1], green = new OutdoorFacts[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			grassYard(h);
			path(h, 2, 29, 16);
		});
		seq = survey(h, seq, bare).thenExecute(() -> {
			for (int x = 20; x <= 25; x++) h.setBlock(new BlockPos(x, 0, 17), Blocks.POPPY);
			h.setBlock(new BlockPos(28, 0, 28), Blocks.DANDELION); // twelve blocks from the path
			LumberTestSupport.growOak(h, new BlockPos(8, 0, 19), 1L);
		});
		survey(h, seq, green).thenExecute(() -> {
			h.assertValueEqual(got(h, bare).greenery() + 7, got(h, green).greenery(), "six flowers and one tree by the path");
			h.assertTrue(outdoorScore(got(h, green)).greenery() > outdoorScore(got(h, bare)).greenery(), "the part goes up");
			VillageTestSupport.done(h);
		});
	}

	/** A real dawn checks the Houses again and surveys the outdoors: the village gets its score. */
	@GameTest(environment = "villageheart-gametest:appeal_dawn", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void theDawnScoresTheOutdoorsAndTheVillage(GameTestHelper h) {
		WorkerTestSupport.begin(h);
		PayResult[] pay = new PayResult[1];
		BlockPos m = GrowthTestSupport.marker(HOUSE);
		GameTestSequence seq = begin(h).thenExecute(() -> GrowthTestSupport.buildHouse(h, HOUSE, 1)).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.VALID);
			h.assertTrue(facts(h, m).isPresent(), "the House is scored");
			h.assertTrue(book(h).outdoor() == null && book(h).village().isEmpty(), "no outdoors and no village score before a dawn");
		});
		WageTestSupport.toDawn(h, seq, pay).thenExecute(() -> h.assertTrue(dev.villageheart.appeal.VillageAppeal.surveying(), "the dawn started the survey"))
				.thenWaitUntil(() -> {
					h.assertTrue(book(h).outdoor() != null, "the outdoors is scored after the dawn");
					h.assertTrue(book(h).village().isPresent(), "and so is the village");
				}).thenExecute(() -> WageTestSupport.done(h));
	}

	// ---- saving (step 4) ------------------------------------------------------------------------------

	/** A scored House and outdoors read back from disk give the same appeal and the same village score. */
	@GameTest(environment = "villageheart-gametest:appeal_reload", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void theScoreIsTheSameAfterAReload(GameTestHelper h) {
		BlockPos m = GrowthTestSupport.marker(HOUSE);
		OutdoorFacts[] out = new OutdoorFacts[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			grassYard(h);
			GrowthTestSupport.buildHouse(h, HOUSE, 1);
		}).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.VALID);
			h.assertTrue(facts(h, m).isPresent(), "the House is scored");
		});
		survey(h, seq, out).thenExecute(() -> {
			var live = book(h);
			h.assertTrue(live.village().isPresent(), "the village is scored");
			dev.villageheart.core.appeal.AppealBook onDisk;
			try {
				onDisk = VillageTestSupport.reload(h.getLevel().getServer()).village().orElseThrow().appeal();
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			h.assertValueEqual(live, onDisk, "the saved appeal");
			h.assertValueEqual(live.village(), onDisk.village(), "the village score after a reload");
			h.assertValueEqual(live.houseScore(BuildingTestSupport.loc(h, m)).map(HouseScore::total),
					onDisk.houseScore(BuildingTestSupport.loc(h, m)).map(HouseScore::total), "the House score after a reload");
			VillageTestSupport.done(h);
		});
	}

	// ---- the Heart book (step 5) ----------------------------------------------------------------------

	private static dev.villageheart.core.heart.HeartSnapshot snapshot(GameTestHelper h) {
		return dev.villageheart.core.heart.HeartSnapshotBuilder.build(
				dev.villageheart.heart.HeartFacts.collect(h.getLevel().getServer()).orElseThrow(), dev.villageheart.core.Rank.OWNER);
	}

	private static java.util.Optional<dev.villageheart.core.heart.AppealRow> shown(GameTestHelper h, BlockPos markerRel) {
		BlockPos p = h.absolutePos(markerRel);
		return snapshot(h).buildings().stream().filter(b -> b.x() == p.getX() && b.y() == p.getY() && b.z() == p.getZ()).findFirst()
				.orElseThrow(() -> h.assertionException("the House is in the snapshot")).appeal();
	}

	/** The Heart's snapshot carries the House's score and the village's once surveyed; a House that turns invalid loses its line. */
	@GameTest(environment = "villageheart-gametest:appeal_book", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void theHeartSnapshotShowsTheAppeal(GameTestHelper h) {
		BlockPos m = GrowthTestSupport.marker(HOUSE);
		OutdoorFacts[] out = new OutdoorFacts[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			grassYard(h);
			GrowthTestSupport.buildHouse(h, HOUSE, 1);
		}).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.VALID);
			HouseFacts f = mustHave(h, m);
			h.assertValueEqual(java.util.Optional.of(dev.villageheart.core.heart.AppealRow.of(f)), shown(h, m), "the House's line");
			h.assertFalse(snapshot(h).overview().appeal().scored(), "no village score before a survey");
		});
		survey(h, seq, out).thenExecute(() -> {
			var v = snapshot(h).overview().appeal();
			h.assertValueEqual(book(h).village().orElseThrow(), v.village(), "the village's score");
			h.assertValueEqual(score(h, m).total(), v.houses(), "the Houses' average of one House");
			h.setBlock(inside(HOUSE, 2, 0, 3), Blocks.AIR); // its torch
			recheck(h, m);
		}).thenWaitUntil(() -> {
			assertStatus(h, m, MarkerStatus.INVALID);
			h.assertValueEqual(java.util.Optional.empty(), shown(h, m), "an invalid House's line");
		}).thenExecute(() -> VillageTestSupport.done(h));
	}
}
