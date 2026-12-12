package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class VillageTickerNestingTest {
	@Test
	void nestedSectionsCountOnce() {
		assertEquals(0, VillageTicker.depthForTests());
		try (var outer = VillageTicker.section()) {
			assertEquals(1, VillageTicker.depthForTests());
			try (var inner = VillageTicker.section()) {
				assertEquals(2, VillageTicker.depthForTests());
			}
			assertEquals(1, VillageTicker.depthForTests());
		}
		assertEquals(0, VillageTicker.depthForTests());
	}
}
