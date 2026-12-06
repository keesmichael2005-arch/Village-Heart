package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.Tier;
import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.BlueprintParams;
import dev.villageheart.core.blueprint.Blueprints;
import dev.villageheart.core.blueprint.BuildJob;
import dev.villageheart.core.blueprint.PaletteEntry;
import dev.villageheart.core.blueprint.Placement;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.blueprint.Rotation4;
import dev.villageheart.core.blueprint.SiteRules;
import dev.villageheart.core.blueprint.StandPoints;
import dev.villageheart.core.blueprint.TableSnapshot;
import dev.villageheart.core.blueprint.TableSnapshot.TableMaterial;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** docs/plans/player-blueprints.md: the rules of a village's own plans, from capture to save file to site check. */
class PlayerPlanRulesTest {
	private static final HeartLocation HEART = new HeartLocation("minecraft:overworld", 0, 64, 0);
	private static final String DOOR = "minecraft:oak_door[facing=north,half=%s,hinge=left,open=false,powered=false]";
	private static final String BED = "minecraft:red_bed[facing=east,occupied=false,part=%s]";
	private static final String SLAB = "minecraft:oak_slab[type=double,waterlogged=false]";

	private static PlayerPlan.PlacedBlock cell(int x, int y, int z, String state) {
		return new PlayerPlan.PlacedBlock(x, y, z, state);
	}

	private static PlayerPlan hut() {
		return PlayerBlueprintCapture.compile("plan_hut", "Hut", List.of(
				cell(0, 1, 0, SLAB),
				cell(1, 1, 0, String.format(DOOR, "lower")),
				cell(1, 2, 0, String.format(DOOR, "upper")),
				cell(2, 1, 0, String.format(BED, "foot")),
				cell(3, 1, 0, String.format(BED, "head"))),
				Map.of(SLAB, new PlayerPlan.BlockKind("minecraft:oak_slab", PaletteEntry.Pass.MAIN, 2)));
	}

	@Test
	void aTwoBlockThingIsPaidForOnceAndADoubleSlabTwice() {
		Blueprint bp = hut().blueprint();
		assertEquals(2, bp.materials().count("minecraft:oak_slab"));
		assertEquals(1, bp.materials().count("minecraft:oak_door"));
		assertEquals(1, bp.materials().count("minecraft:red_bed"));
		assertEquals(Dir.DOWN, bp.entry(1, 1, 0).partOf());
		assertEquals(Dir.WEST, bp.entry(3, 0, 0).partOf()); // the head belongs to the foot, one step back
	}

	@Test
	void halfADoorCannotBeBuiltSoItIsLeftOut() {
		Blueprint bp = PlayerBlueprintCapture.compile("plan_1", "Half", List.of(cell(0, 1, 0, String.format(DOOR, "upper")),
				cell(1, 1, 0, "minecraft:stone"))).blueprint();
		assertEquals(1, bp.placeCount());
		assertEquals(0, bp.materials().count("minecraft:oak_door"));
	}

	@Test
	void theCompactFormKeepsEveryBlockAndItsPrice() {
		PlayerPlan plan = hut();
		PlayerPlan back = PlayerBlueprintCapture.unpack(plan.id(), plan.name(), plan.base(), plan.width(), plan.height(), plan.depth(),
				plan.anchorX(), plan.anchorZ(), PlayerBlueprintCapture.pack(plan));
		assertEquals(plan, back);
		PlayerPlan.PlacedBlock far = cell(31, 49, 31, "minecraft:stone");
		PlayerPlan big = PlayerBlueprintCapture.compile("plan_2", "Big", List.of(cell(0, 0, 0, "minecraft:stone"), far));
		PlayerPlan bigBack = PlayerBlueprintCapture.unpack(big.id(), big.name(), big.base(), 32, 50, 32, big.anchorX(), big.anchorZ(),
				PlayerBlueprintCapture.pack(big));
		assertEquals(big.blocks(), bigBack.blocks());
	}

	@Test
	void manyKindsOfBlockCompile() {
		List<PlayerPlan.PlacedBlock> cells = new ArrayList<>();
		for (int i = 0; i < 200; i++) cells.add(cell(i % 32, 1, i / 32, "minecraft:stone_" + i));
		assertEquals(200, PlayerBlueprintCapture.compile("plan_1", "Many", cells).blueprint().materials().lines().size());
	}

	@Test
	void aSavedPlanAndABuildOfItSurviveTheSaveFile() {
		PlayerPlan plan = hut();
		var encoded = VillageCodecs.PLAYER_PLAN.encodeStart(JsonOps.INSTANCE, plan).getOrThrow();
		assertEquals(plan, VillageCodecs.PLAYER_PLAN.parse(JsonOps.INSTANCE, encoded).getOrThrow());

		BuildJob job = new BuildJob(new UUID(1, 2), plan.id(), BlueprintParams.NONE, HEART, Rotation4.NONE, 5L, new UUID(0, 1), 2, Map.of(), null)
				.withPlan(plan);
		var json = VillageCodecs.BUILD.encodeStart(JsonOps.INSTANCE, job).getOrThrow();
		BuildJob back = VillageCodecs.BUILD.parse(JsonOps.INSTANCE, json).getOrThrow();
		// the build keeps its own copy: deleting the plan from the book does not touch it
		assertEquals(job, back);
		assertEquals("Hut", back.shownId());
		assertEquals(plan.blueprint().materials(), back.materials());

		// without the copy there is nothing to build, and only that job is refused
		JsonObject bare = json.getAsJsonObject().deepCopy();
		bare.remove("plan");
		assertTrue(VillageCodecs.BUILD.parse(JsonOps.INSTANCE, bare).error().isPresent());
	}

	@Test
	void theVillageKeepsItsPlansUnderOneFlatOptionalKey() {
		var empty = dev.villageheart.core.VillageState.founded(HEART, new UUID(0, 1), "o", 0);
		var plain = VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, empty).getOrThrow().getAsJsonObject();
		assertFalse(plain.has("player_plans"), "a village without plans saves as it did before");
		assertTrue(VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, plain).getOrThrow().playerPlans().isEmpty());

		var saved = empty.withPlayerPlans(List.of(hut()));
		var json = VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, saved).getOrThrow().getAsJsonObject();
		assertTrue(json.has("player_plans"));
		assertEquals(saved, VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, json).getOrThrow());
	}

	@Test
	void anImpossiblePlanIsRefusedByTheSaveFile() {
		JsonObject json = VillageCodecs.PLAYER_PLAN.encodeStart(JsonOps.INSTANCE, hut()).getOrThrow().getAsJsonObject();
		json.addProperty("width", 4000);
		assertTrue(VillageCodecs.PLAYER_PLAN.parse(JsonOps.INSTANCE, json).error().isPresent());
	}

	@Test
	void playersCannotPlaceAStockBlueprint() {
		boolean before = Blueprints.fixturesPlaceable;
		try {
			Blueprints.fixturesPlaceable = false;
			assertTrue(Blueprints.placeable("small_house", List.of()).isEmpty());
			assertTrue(Blueprints.placeable("plan_hut", List.of(hut())).isPresent());
			// a build already running on an old save still finds its blueprint
			assertTrue(Blueprints.resolve("small_house", BlueprintParams.NONE).isPresent());
		} finally {
			Blueprints.fixturesPlaceable = before;
		}
	}

	@Test
	void aBuilderMayStandFartherOnlyForACellNothingIsNear() {
		List<Pos> points = List.of(new Pos(0, 64, 0));
		assertEquals(7.0, StandPoints.reachFor(new Pos(3, 64, 0), points, 7.0));
		assertTrue(StandPoints.reachFor(new Pos(20, 64, 0), points, 7.0) > 20);
	}

	@Test
	void stampsMayStandSideBySideButNotOverlap() {
		List<PlayerPlan.PlacedBlock> cells = new ArrayList<>();
		for (int x = 0; x < 4; x++) cells.add(cell(x, 1, 0, "minecraft:cobblestone"));
		Blueprint wall = PlayerBlueprintCapture.compile("plan_wall", "Wall", cells).blueprint();
		Placement first = new Placement(new Pos(10, 64, 20), Rotation4.NONE);
		SiteRules.Box pending = SiteRules.box(wall, first);
		Placement next = new Placement(new Pos(14, 64, 20), Rotation4.NONE);
		assertTrue(check(wall, next, pending).isEmpty(), "end to end is allowed");
		Placement over = new Placement(new Pos(13, 64, 20), Rotation4.NONE);
		assertEquals(SiteRules.Code.BUILD_OVERLAP, check(wall, over, pending).orElseThrow().code());
	}

	private static java.util.Optional<SiteRules.SiteProblem> check(Blueprint bp, Placement p, SiteRules.Box other) {
		SiteRules.SiteView air = new SiteRules.SiteView() {
			@Override public SiteRules.SiteCell cell(Pos pos) { return SiteRules.SiteCell.AIR; }

			@Override public String blockId(Pos pos) { return "minecraft:air"; }
		};
		return SiteRules.check(new SiteRules.SiteFacts(bp, p, HEART, "minecraft:overworld", Tier.VILLAGE, Rank.STEWARD, -64, 320, air,
				List.of(), List.of(other), 1, (x, z) -> OptionalInt.of(65)));
	}

	@Test
	void theTableShowsTheRestOfALongMaterialListAsOneRow() {
		List<TableMaterial> all = new ArrayList<>();
		for (int i = 0; i < 40; i++) all.add(new TableMaterial("block " + i, 2, 1));
		List<TableMaterial> shown = TableSnapshot.capped(all);
		assertEquals(TableSnapshot.MAX_MATERIALS, shown.size());
		assertEquals(new TableMaterial("25 other kinds", 50, 25), shown.get(shown.size() - 1));
		assertEquals(all.subList(0, 3), TableSnapshot.capped(all.subList(0, 3)));
	}

	@Test
	void savingTheSameNameReplacesThePlanAndKeepsItsId() {
		var first = PlayerBlueprintCapture.save(List.of(), "  Hut ", List.of(cell(0, 1, 0, "minecraft:stone")));
		var second = PlayerBlueprintCapture.save(first.plans(), "hut", List.of(cell(0, 1, 0, "minecraft:bricks")));
		assertEquals("Hut", first.saved().name());
		assertEquals(1, second.plans().size());
		assertEquals(first.saved().id(), second.saved().id());
		assertTrue(PlayerBlueprintCapture.isPlayerPlanId(second.saved().id()));
		assertFalse(PlayerBlueprintCapture.save(List.of(), "§§", List.of(cell(0, 1, 0, "minecraft:stone"))).ok());
	}
}
