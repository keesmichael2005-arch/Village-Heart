package dev.villageheart.core.appeal;

/**
 * What the dawn survey of the claim found outdoors (#134), the input of the village's outdoor score. Kept in range on construction.
 *
 * @param buildings      valid buildings of the village
 * @param linked         of those, the ones joined by road to at least one other ({@link dev.villageheart.core.walk.RoadLinks})
 * @param roadCells      walk map road and path cells in the claim
 * @param litRoadCells   of those, the ones with block light at or above {@link dev.villageheart.core.Balance#APPEAL_LIT_LEVEL}
 * @param groundCells    walkable cells in the claim (water and caves left out)
 * @param litGroundCells of those, the ones with any block light
 * @param greenery       flowers and trees within {@link dev.villageheart.core.Balance#APPEAL_GREENERY_REACH} blocks of a road or path cell
 */
public record OutdoorFacts(int buildings, int linked, int roadCells, int litRoadCells, int groundCells, int litGroundCells, int greenery) {
	public static final OutdoorFacts NONE = new OutdoorFacts(0, 0, 0, 0, 0, 0, 0);

	public OutdoorFacts {
		buildings = Math.max(0, buildings);
		linked = Math.max(0, Math.min(linked, buildings));
		roadCells = Math.max(0, roadCells);
		litRoadCells = Math.max(0, Math.min(litRoadCells, roadCells));
		groundCells = Math.max(0, groundCells);
		litGroundCells = Math.max(0, Math.min(litGroundCells, groundCells));
		greenery = Math.max(0, greenery);
	}
}
