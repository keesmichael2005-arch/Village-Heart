package dev.villageheart.core.worker;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Tier;
import dev.villageheart.core.building.BuildingKind;
import dev.villageheart.core.building.BuildingRequirements;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.building.JobBlockType;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class JobTypeTest {
	@Test
	void matchesDesignTable() {
		assertEquals(9, JobType.values().length);
		check(JobType.FARMER, "farmer", BuildingType.FARMHOUSE, "minecraft:composter");
		check(JobType.LUMBERJACK, "lumberjack", BuildingType.LUMBER_CAMP, "villageheart:chopping_block");
		check(JobType.COOK, "cook", BuildingType.KITCHEN, "minecraft:smoker");
		check(JobType.BUILDER, "builder", BuildingType.BUILDERS_HUT, "villageheart:builders_table");
		check(JobType.MINER, "miner", BuildingType.MINE, "minecraft:stonecutter");
		check(JobType.GUARD, "guard", BuildingType.BARRACKS, "minecraft:grindstone");
		check(JobType.MERCHANT, "merchant", BuildingType.MARKET, "villageheart:market_stall");
		check(JobType.BLACKSMITH, "blacksmith", BuildingType.SMITHY, "minecraft:blast_furnace");
		check(JobType.RANCHER, "rancher", BuildingType.BARN, "villageheart:feed_trough");
	}

	private static void check(JobType j, String id, BuildingType b, String key) {
		assertEquals(id, j.id());
		assertEquals(b, j.building());
		assertEquals(key, j.jobBlockKey());
	}

	@Test
	void everyJobIsARoomBuildingWhoseSlotKeyIsTheJobBlock() {
		for (JobType j : JobType.values()) {
			assertEquals(BuildingKind.ROOM, j.building().kind(), j.id());
			assertEquals(j.jobBlockKey(), BuildingRequirements.of(j.building()).jobKey(), j.id());
		}
	}

	@Test
	void modJobBlockKeysComeFromJobBlockType() {
		assertEquals("villageheart:" + JobBlockType.CHOPPING_BLOCK.id(), JobType.LUMBERJACK.jobBlockKey());
		assertEquals("villageheart:" + JobBlockType.BUILDERS_TABLE.id(), JobType.BUILDER.jobBlockKey());
		assertEquals("villageheart:" + JobBlockType.MARKET_STALL.id(), JobType.MERCHANT.jobBlockKey());
		assertEquals("villageheart:" + JobBlockType.FEED_TROUGH.id(), JobType.RANCHER.jobBlockKey());
		for (JobBlockType t : JobBlockType.values()) {
			assertTrue(java.util.Arrays.stream(JobType.values()).anyMatch(j -> j.building() == t.building()), t.id());
		}
	}

	@Test
	void tiersFollowTheBuilding() {
		assertEquals(Tier.HAMLET, JobType.FARMER.tier());
		assertEquals(Tier.VILLAGE, JobType.MINER.tier());
		assertEquals(Tier.TOWN, JobType.BLACKSMITH.tier());
	}

	@Test
	void byIdRoundTripsAndUnknownIsEmpty() {
		for (JobType j : JobType.values()) assertEquals(Optional.of(j), JobType.byId(j.id()));
		assertEquals(Optional.empty(), JobType.byId("wizard"));
		assertEquals(Optional.empty(), JobType.byId("FARMER"));
		assertEquals(Optional.empty(), JobType.byId("hunter"), "the Hunter is retired (#61)");
	}

	@Test
	void toolTableMatchesDesign() {
		var axe = JobType.LUMBERJACK.tool().orElseThrow();
		assertEquals(dev.villageheart.core.job.ToolKind.AXE, axe.kind());
		assertTrue(axe.required());
		assertEquals(dev.villageheart.core.job.ToolKind.PICKAXE, JobType.MINER.tool().orElseThrow().kind());
		assertEquals(dev.villageheart.core.job.ToolKind.AXE_OR_SWORD, JobType.RANCHER.tool().orElseThrow().kind());
		var hoe = JobType.FARMER.tool().orElseThrow();
		assertEquals(dev.villageheart.core.job.ToolKind.HOE, hoe.kind());
		assertFalse(hoe.required());
		assertEquals(dev.villageheart.core.job.ToolRequirement.Mode.BONUS, hoe.mode());
		for (JobType j : new JobType[] {JobType.COOK, JobType.BUILDER, JobType.GUARD, JobType.MERCHANT, JobType.BLACKSMITH}) {
			assertTrue(j.tool().isEmpty(), j.id());
		}
	}
}
