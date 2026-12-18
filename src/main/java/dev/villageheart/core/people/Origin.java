package dev.villageheart.core.people;

/** How a villager came to be in the village's book (#132). Ordinals are saved: append only. */
public enum Origin {
	/** Lived here before the Heart, or before the mod kept a book (an old save). */
	BEFORE,
	/** Was here when the Heart was placed. */
	FOUNDING,
	/** Born in the village. */
	BORN,
	/** Arrived after the book was started. */
	ARRIVED;

	public static Origin byOrdinal(int i) {
		Origin[] all = values();
		return i >= 0 && i < all.length ? all[i] : BEFORE;
	}
}
