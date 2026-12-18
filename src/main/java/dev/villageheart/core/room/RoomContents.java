package dev.villageheart.core.room;

/** Group content keys (decided by the glue adapter). Block ids are the other keys, e.g. "minecraft:chest". */
public final class RoomContents {
	private RoomContents() {}

	/** Any bed, counted on its HEAD half only. */
	public static final String BED = "#bed";
	/** Any door, counted on its LOWER half only. */
	public static final String DOOR = "#door";
	/** Any ChestBlock (chest, trapped chest, copper chests); not the ender chest. */
	public static final String CHEST = "#chest";
	/** Light emission above zero at scan time. */
	public static final String LIGHT = "#light";
	/** A fence, fence gate or wall: too high to step onto, so it closes a pen or a camp whatever its own height (#61). */
	public static final String TALL = "#tall";
	/** Any wooden fence (#116: the leg of a tavern table). */
	public static final String WOODEN_FENCE = "#wooden_fence";
	/** Any pressure plate (#116: the top of a tavern table). */
	public static final String PRESSURE_PLATE = "#pressure_plate";
	/**
	 * A tavern table (#116): a {@link #WOODEN_FENCE} with a {@link #PRESSURE_PLATE} directly on top. Not a cell key: the building rules
	 * count it from the positions of the other two ({@code TavernTables}).
	 */
	public static final String TABLE = "#table";
}
