package dev.villageheart.core.talk;

import dev.villageheart.core.walk.WalkCosts;
import java.util.UUID;

/** The voice a line was recorded in, and the voice of a villager (#162): fixed for life by its id, so nothing is saved. */
public enum Voice {
	MALE, FEMALE;

	/** The villager's voice, about half and half over all ids. */
	public static Voice of(UUID villager) {
		long h = WalkCosts.seedOf(villager) ^ 0x3C6EF372FE94F82BL;
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return h < 0 ? FEMALE : MALE;
	}
}
