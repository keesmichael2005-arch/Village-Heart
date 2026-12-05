package dev.villageheart.core.blueprint;

import java.util.List;
import java.util.Objects;

/**
 * One player-made plan stored with the village: a sparse list of placed block states in sandbox-local coordinates
 * (x and z on the 32×32 grass, y = 0 on the grass).
 */
public record PlayerPlan(String id, String name, int base, int width, int height, int depth, int anchorX, int anchorZ,
		List<PlacedBlock> blocks) {
	public record PlacedBlock(int x, int y, int z, String state) {
		public PlacedBlock {
			Objects.requireNonNull(state, "state");
		}
	}

	public PlayerPlan {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
		blocks = List.copyOf(blocks);
	}
}
