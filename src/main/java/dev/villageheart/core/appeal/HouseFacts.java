package dev.villageheart.core.appeal;

/**
 * What one House's room scan found (#134), the input of its appeal score. Kept in range on construction (never negative, never more lit
 * floor than floor), so a bad saved value cannot break a score.
 *
 * @param floor    floor cells: interior air cells standing on a solid block
 * @param litFloor floor cells with block light at or above {@link dev.villageheart.core.Balance#APPEAL_LIT_LEVEL}
 * @param beds     beds in the room
 * @param decor    decoration items: {@code #villageheart:decor} blocks in the room or its walls, and decor entities inside it
 * @param windows  glass, glass panes or tinted glass in the walls (wall blocks beside the interior horizontally)
 */
public record HouseFacts(int floor, int litFloor, int beds, int decor, int windows) {
	public HouseFacts {
		floor = Math.max(0, floor);
		litFloor = Math.max(0, Math.min(litFloor, floor));
		beds = Math.max(0, beds);
		decor = Math.max(0, decor);
		windows = Math.max(0, windows);
	}

	/** Floor cells below the light level. */
	public int darkFloor() { return floor - litFloor; }
}
