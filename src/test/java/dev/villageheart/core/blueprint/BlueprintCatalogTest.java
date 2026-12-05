package dev.villageheart.core.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BlueprintCatalogTest {
	@Test
	void aNewVillageBookIsEmptyAndStockPlansStayHidden() {
		assertTrue(BlueprintCatalog.in(BlueprintGroup.BUILDINGS).isEmpty());
		assertTrue(BlueprintCatalog.in(BlueprintGroup.PRODUCTION).isEmpty());
		assertTrue(BlueprintCatalog.in(BlueprintGroup.DEFENCE).isEmpty());
		Blueprint hut = PlayerBlueprintCapture.toBlueprint(PlayerBlueprintCapture.compile("plan_1", "Hut",
				List.of(new PlayerPlan.PlacedBlock(0, 1, 0, "minecraft:oak_planks"))));
		assertEquals(List.of("plan_1"), BlueprintCatalog.in(BlueprintGroup.BUILDINGS, List.of(hut)).stream().map(Blueprint::id).toList());
		assertTrue(BlueprintCatalog.in(BlueprintGroup.PRODUCTION, List.of(hut)).isEmpty());
		assertTrue(BlueprintCatalog.in(BlueprintGroup.DEFENCE, List.of(hut)).isEmpty());
		assertTrue(BlueprintCatalog.in(BlueprintGroup.BUILDINGS, List.of(hut)).stream().noneMatch(bp -> bp.id().equals("small_house")));
	}

	@Test
	void fixturePlansKeepTheirGroupsForOldJobs() {
		assertEquals(BlueprintGroup.BUILDINGS, BlueprintCatalog.groupOf(Blueprints.SMALL_HOUSE));
		assertEquals(BlueprintGroup.PRODUCTION, BlueprintCatalog.groupOf(Blueprints.FARM_PLOT));
		assertEquals(BlueprintGroup.DEFENCE, BlueprintCatalog.groupOf(Blueprints.WALL_SEGMENT));
		assertEquals(List.of("small_house", "storage_shed", "farmhouse", "lumber_camp", "kitchen", "builders_hut", "mine",
				"hunting_lodge", "barracks", "market", "smithy"), fixtureIds(BlueprintGroup.BUILDINGS));
		assertEquals(List.of("farm_plot", "hunting_grove"), fixtureIds(BlueprintGroup.PRODUCTION));
		assertEquals(List.of("wall_segment", "gate", "lamp_post", "watchtower"), fixtureIds(BlueprintGroup.DEFENCE));
	}

	private static List<String> fixtureIds(BlueprintGroup group) {
		return Blueprints.all().stream().filter(b -> BlueprintCatalog.groupOf(b) == group).map(Blueprint::id).toList();
	}
}
