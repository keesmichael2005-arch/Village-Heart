package dev.villageheart.core.people;

/**
 * A villager's trait (#132). Every villager has two, rolled once from its id ({@link Traits#roll}) and saved. Ordinals are saved: append
 * only. What each one does is in {@link TraitEffects}, every number in {@code Balance}.
 */
public enum Trait {
	HARD_WORKER, LAZY, QUICK_LEARNER, EARLY_RISER, NIGHT_OWL, GLUTTON, LIGHT_EATER, STURDY, BRAVE, TIMID, CHATTY, SHY, SOCIAL, HOMEBODY;

	/** The trait this one contradicts, or null when it has none. */
	public Trait opposite() {
		return switch (this) {
			case HARD_WORKER -> LAZY;
			case LAZY -> HARD_WORKER;
			case EARLY_RISER -> NIGHT_OWL;
			case NIGHT_OWL -> EARLY_RISER;
			case GLUTTON -> LIGHT_EATER;
			case LIGHT_EATER -> GLUTTON;
			case BRAVE -> TIMID;
			case TIMID -> BRAVE;
			case CHATTY -> SHY;
			case SHY -> CHATTY;
			case SOCIAL -> HOMEBODY;
			case HOMEBODY -> SOCIAL;
			default -> null;
		};
	}

	/** True when the two never roll together. */
	public static boolean contradict(Trait a, Trait b) { return a.opposite() == b; }

	/** True for the traits that are a help, false for the ones that cost (the list colours them). */
	public boolean good() {
		return switch (this) {
			case LAZY, GLUTTON, TIMID, SHY, HOMEBODY -> false;
			default -> true;
		};
	}

	/** The lower-case id used in lang keys. */
	public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

	/** The trait of a saved ordinal, or null when the ordinal is unknown (a save from a newer version). */
	public static Trait byOrdinal(int i) {
		Trait[] all = values();
		return i >= 0 && i < all.length ? all[i] : null;
	}
}
