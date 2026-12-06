package dev.villageheart.core.blueprint;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.Tier;
import dev.villageheart.core.blueprint.SiteRules.Code;
import dev.villageheart.core.blueprint.SiteRules.SiteCell;
import dev.villageheart.core.blueprint.SiteRules.SiteFacts;
import dev.villageheart.core.blueprint.SiteRules.SiteProblem;
import dev.villageheart.core.room.Pos;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class PlayerBlueprintSiteTest {
	private static final HeartLocation HEART = new HeartLocation("minecraft:overworld", 0, 0, 0);

	private static final class World implements SiteRules.SiteView {
		final Map<Pos, SiteCell> cells = new HashMap<>();
		final Map<Pos, String> ids = new HashMap<>();

		@Override public SiteCell cell(Pos p) { return cells.getOrDefault(p, SiteCell.AIR); }

		@Override public String blockId(Pos p) { return ids.getOrDefault(p, "minecraft:stone"); }
	}

	private static Blueprint wallsOnly() {
		List<PlayerPlan.PlacedBlock> kept = PlayerBlueprintCapture.capture(List.of(
				new PlayerPlan.PlacedBlock(0, 1, 0, "minecraft:oak_planks"),
				new PlayerPlan.PlacedBlock(2, 1, 0, "minecraft:oak_planks"),
				new PlayerPlan.PlacedBlock(0, 1, 2, "minecraft:oak_planks"),
				new PlayerPlan.PlacedBlock(2, 1, 2, "minecraft:oak_planks")));
		return PlayerBlueprintCapture.toBlueprint(PlayerBlueprintCapture.compile("plan_1", "Hollow", kept));
	}

	private static SiteFacts facts(Blueprint bp, World w) {
		return new SiteFacts(bp, new Placement(new Pos(10, 64, 20), Rotation4.NONE), HEART, "minecraft:overworld", Tier.VILLAGE,
				Rank.STEWARD, -64, 320, w, List.of(), List.of(), 0, (x, z) -> OptionalInt.of(65));
	}

	@Test
	void hollowInteriorIsNotTouchedSoATreeInsideDoesNotRefuse() {
		Blueprint bp = wallsOnly();
		Placement p = new Placement(new Pos(10, 64, 20), Rotation4.NONE);
		List<Pos> touched = SiteRules.touched(bp, p);
		assertEquals(4, touched.size());
		Pos inside = new Pos(10, 65, 20);
		assertFalse(touched.contains(inside));
		World w = new World();
		w.cells.put(inside, SiteCell.LOG);
		assertTrue(SiteRules.check(facts(bp, w)).isEmpty());
	}

	@Test
	void unloadedAirInsideAHollowPlanIsFine() {
		Blueprint bp = wallsOnly();
		World w = new World();
		w.cells.put(new Pos(10, 65, 20), SiteCell.UNLOADED);
		assertTrue(SiteRules.check(facts(bp, w)).isEmpty());
	}

	@Test
	void unloadedTouchedCellRefuses() {
		Blueprint bp = wallsOnly();
		World w = new World();
		Pos corner = SiteRules.touched(bp, new Placement(new Pos(10, 64, 20), Rotation4.NONE)).get(0);
		w.cells.put(corner, SiteCell.UNLOADED);
		assertEquals(Code.NOT_LOADED, SiteRules.check(facts(bp, w)).map(SiteProblem::code).orElse(null));
	}

	@Test
	void buildStepsClearOnlyTouchedCells() {
		Blueprint bp = wallsOnly();
		List<BuildPlan.Step> steps = BuildPlan.of(bp, new Placement(new Pos(10, 64, 20), Rotation4.NONE));
		List<BuildPlan.Step> clear = steps.stream().filter(s -> s.kind() == BuildPlan.Kind.CLEAR).toList();
		assertEquals(4, clear.size());
		assertEquals(4, BuildPlan.placeCount(steps));
		assertEquals(bp.touchedCount(), clear.size());
	}
}
