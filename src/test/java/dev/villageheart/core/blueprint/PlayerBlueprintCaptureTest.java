package dev.villageheart.core.blueprint;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerBlueprintCaptureTest {
	private static PlayerPlan.PlacedBlock cell(int x, int y, int z, String state) {
		return new PlayerPlan.PlacedBlock(x, y, z, state);
	}

	@Test
	void defaultGrassIsSkippedAndAirNeverEnters() {
		List<PlayerPlan.PlacedBlock> world = List.of(
				cell(0, 0, 0, PlayerBlueprintCapture.DEFAULT_GRASS),
				cell(1, 0, 0, "minecraft:air"),
				cell(2, 0, 0, "air"),
				cell(3, 1, 0, "minecraft:oak_planks"));
		List<PlayerPlan.PlacedBlock> kept = PlayerBlueprintCapture.capture(world);
		assertEquals(List.of(cell(3, 1, 0, "minecraft:oak_planks")), kept);
	}

	@Test
	void replacedGrassIsKept() {
		List<PlayerPlan.PlacedBlock> world = List.of(
				cell(0, 0, 0, "minecraft:cobblestone"),
				cell(1, 0, 0, PlayerBlueprintCapture.DEFAULT_GRASS));
		List<PlayerPlan.PlacedBlock> kept = PlayerBlueprintCapture.capture(world);
		assertEquals(List.of(cell(0, 0, 0, "minecraft:cobblestone")), kept);
	}

	@Test
	void namedPlanCompilesTouchedBlocksOnly() {
		List<PlayerPlan.PlacedBlock> kept = PlayerBlueprintCapture.capture(List.of(
				cell(2, 0, 2, "minecraft:oak_planks"),
				cell(2, 1, 2, "minecraft:oak_planks"),
				cell(3, 0, 2, PlayerBlueprintCapture.DEFAULT_GRASS)));
		PlayerPlan plan = PlayerBlueprintCapture.compile("plan_1", "Oak Post", kept);
		Blueprint bp = PlayerBlueprintCapture.toBlueprint(plan);
		assertEquals("Oak Post", bp.name());
		assertEquals("plan_1", bp.id());
		assertNull(bp.buildsTypeId());
		assertEquals(2, bp.touchedCount());
		assertEquals(2, bp.placeCount());
		assertEquals(PlacementMode.FOOTPRINT, bp.mode());
		assertEquals(Blueprint.Kind.BUILDING, bp.kind());
		assertEquals(0, bp.base());
		assertTrue(bp.entry(0, 0, 0).isBlock());
		assertEquals("minecraft:oak_planks", bp.entry(0, 0, 0).blockId());
	}

	@Test
	void aHouseSittingOnGrassUsesBaseOne() {
		List<PlayerPlan.PlacedBlock> kept = PlayerBlueprintCapture.capture(List.of(
				cell(0, 1, 0, "minecraft:cobblestone")));
		PlayerPlan plan = PlayerBlueprintCapture.compile("plan_1", "Step", kept);
		assertEquals(1, plan.base());
		assertEquals(0, plan.blocks().get(0).y());
		Blueprint bp = PlayerBlueprintCapture.toBlueprint(plan);
		assertEquals(1, bp.base());
		assertEquals(1, bp.height());
	}

	@Test
	void catalogCapsAtOneHundredAndKeepsTheName() {
		List<PlayerPlan> have = new ArrayList<>();
		PlayerPlan.PlacedBlock one = cell(0, 1, 0, "minecraft:stone");
		for (int i = 0; i < PlayerBlueprintCapture.MAX_PLANS; i++) {
			PlayerBlueprintCapture.Save r = PlayerBlueprintCapture.save(have, "Hut " + i, List.of(one));
			assertTrue(r.ok(), r.message());
			have = r.plans();
		}
		assertEquals(PlayerBlueprintCapture.MAX_PLANS, have.size());
		assertEquals("Hut 0", have.get(0).name());
		PlayerBlueprintCapture.Save full = PlayerBlueprintCapture.save(have, "One more", List.of(one));
		assertFalse(full.ok());
		assertEquals(PlayerBlueprintCapture.MAX_PLANS, full.plans().size());
		PlayerBlueprintCapture.Save replace = PlayerBlueprintCapture.save(have, "Hut 0", List.of(cell(1, 1, 0, "minecraft:bricks")));
		assertTrue(replace.ok());
		assertEquals(PlayerBlueprintCapture.MAX_PLANS, replace.plans().size());
		assertEquals("minecraft:bricks", replace.plans().get(0).blocks().get(0).state());
	}

	@Test
	void emptyCaptureCannotBeSaved() {
		PlayerBlueprintCapture.Save r = PlayerBlueprintCapture.save(List.of(), "Empty", List.of());
		assertFalse(r.ok());
		assertTrue(r.plans().isEmpty());
	}

	@Test
	void deleteRemovesById() {
		PlayerPlan.PlacedBlock one = cell(0, 1, 0, "minecraft:stone");
		List<PlayerPlan> have = PlayerBlueprintCapture.save(List.of(), "Keep", List.of(one)).plans();
		have = PlayerBlueprintCapture.save(have, "Gone", List.of(one)).plans();
		assertEquals(2, have.size());
		List<PlayerPlan> after = PlayerBlueprintCapture.delete(have, have.get(1).id());
		assertEquals(1, after.size());
		assertEquals("Keep", after.get(0).name());
	}
}
