package dev.villageheart.core.walk;

/** The kind of ground of one map column, as the route planner prices it. Live only: never saved, so the order may change. */
public enum Ground {
	/** Natural terrain: grass, dirt, sand, stone, snow. Costs {@code WALK_GROUND_COST} a step. */
	GROUND,
	/** A built block you can stand on (any mix of cobble, bricks, planks, slabs, stairs, dirt path), or a natural-looking block that differs from the ground around it (a gravel strip through grass). */
	ROAD,
	/** A built block with water or a drop under it. Counts as road. */
	BRIDGE,
	/** Water at the walk height: walked only when there is no dry way. */
	WATER,
	/** Not walked: leaves, logs, fences and walls, lava. */
	CLOSED;

	/** Road or bridge. */
	public boolean isRoad() { return this == ROAD || this == BRIDGE; }

	public boolean passable() { return this != CLOSED; }
}
