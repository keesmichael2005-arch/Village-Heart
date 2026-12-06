package dev.villageheart.core.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.HeartLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PendingBuildsTest {
	private static final PlayerPlan PLAN = new PlayerPlan("player:hut", "Hut", 0, 1, 1, 1, 0, 0,
			List.of(new PlayerPlan.PlacedBlock(0, 0, 0, "minecraft:stone")));

	private static BuildJob job(int n, String dimension, Rotation4 rotation, PlayerPlan plan) {
		return new BuildJob(new UUID(0, n), plan == null ? "small_house" : "player:hut", BlueprintParams.NONE,
				new HeartLocation(dimension, n, 64, n * 2), rotation, 1000L + n, new UUID(9, 9), 0, java.util.Map.of(), null, plan);
	}

	@Test
	void villagePlansOnlyInThisDimension() {
		List<BuildJob> jobs = List.of(job(1, "minecraft:overworld", Rotation4.NONE, PLAN), job(2, "minecraft:overworld", Rotation4.NONE, null),
				job(3, "minecraft:the_nether", Rotation4.NONE, PLAN));
		List<PendingBuilds.Entry> got = PendingBuilds.of(jobs, "minecraft:overworld");
		assertEquals(1, got.size(), "a stock blueprint cannot be drawn by a client, and another dimension is not seen");
		assertEquals(new PendingBuilds.Entry("player:hut", 1, 64, 2, 0), got.get(0));
	}

	@Test
	void rotationAndPlaceAreKept() {
		PendingBuilds.Entry e = PendingBuilds.of(List.of(job(4, "minecraft:overworld", Rotation4.CLOCKWISE_180, PLAN)), "minecraft:overworld").get(0);
		assertEquals(Rotation4.CLOCKWISE_180, e.rotationEnum());
		assertEquals(4, e.x());
		assertEquals(8, e.z());
	}

	@Test
	void oldestFirstAndCapped() {
		List<BuildJob> jobs = new ArrayList<>();
		for (int i = 60; i >= 1; i--) jobs.add(job(i, "minecraft:overworld", Rotation4.NONE, PLAN)); // newest first in the list
		List<PendingBuilds.Entry> got = PendingBuilds.of(jobs, "minecraft:overworld");
		assertEquals(PendingBuilds.MAX, got.size(), "never more than the cap");
		assertEquals(1, got.get(0).x(), "the oldest build comes first");
		assertEquals(PendingBuilds.MAX, got.get(PendingBuilds.MAX - 1).x(), "and the cap cuts the newest");
		assertEquals(3, PendingBuilds.of(jobs, "minecraft:overworld", 3).size());
		assertTrue(PendingBuilds.of(jobs, "minecraft:overworld", 0).isEmpty());
		assertTrue(PendingBuilds.of(List.of(), "minecraft:overworld").isEmpty(), "no builds, nothing to draw");
	}

	@Test
	void anEntryRefusesABadRotation() {
		assertThrows(IllegalArgumentException.class, () -> new PendingBuilds.Entry("player:hut", 0, 0, 0, 4));
		assertThrows(IllegalArgumentException.class, () -> new PendingBuilds.Entry("player:hut", 0, 0, 0, -1));
	}
}
