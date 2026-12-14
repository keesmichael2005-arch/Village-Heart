package dev.villageheart.core.walk;

/** The kind of one walk map cell, as the route planner prices it. Live only: never saved, so the order may change. */
public enum Ground {
	/** Natural terrain: grass, dirt, sand, stone, snow. Costs {@code WALK_GROUND_COST} a step. */
	GROUND,
	/** A built block you stand on (any mix of cobble, bricks, planks, slabs, stairs, dirt path), or a natural-looking block that differs from the ground around it (a gravel strip through grass). */
	ROAD,
	/** A built block with water or a drop under it. Counts as road. */
	BRIDGE,
	/** Water at the feet: walked (swum) only when there is no dry way. */
	WATER,
	/** A wooden door (opened on the way). Priced like road. */
	DOOR,
	/** A fence gate (opened on the way). Priced like road. */
	GATE,
	/** On a ladder, vine or scaffolding with nothing under the feet: climbed. Priced like road, plus the climb. */
	LADDER,
	/**
	 * Natural ground under a natural roof, with no sky above (a cave, a natural overhang): never on a route while a dry way on the surface
	 * exists, and dearer than water (Kees: routes never take a short cut through a cave).
	 */
	CAVE,
	/** Not walked: no cell there. */
	CLOSED;

	/** Road or bridge. */
	public boolean isRoad() { return this == ROAD || this == BRIDGE; }

	public boolean passable() { return this != CLOSED; }

	/** Water or a cave: never entered on the dry way on the surface, only gone on through from a start in it ({@link RoutePlanner}). */
	public boolean dear() { return this == WATER || this == CAVE; }

	/** A door, a gate or a ladder: only walked into and out of straight, never cut across diagonally. */
	public boolean straightOnly() { return this == DOOR || this == GATE || this == LADDER; }
}
