package dev.villageheart.core.people;

import dev.villageheart.core.Balance;

/** What a villager's traits do (#132). Every number is in {@link Balance}; {@link Traits#NONE} changes nothing. */
public final class TraitEffects {
	private TraitEffects() {}

	/** Work speed factor: Hard Worker x1.10, Lazy x0.90. Multiplies with the other factors of {@code Needs.speed}. */
	public static double workSpeed(Traits t) {
		if (t.has(Trait.HARD_WORKER)) return Balance.TRAIT_HARD_WORKER_SPEED;
		if (t.has(Trait.LAZY)) return Balance.TRAIT_LAZY_SPEED;
		return 1.0;
	}

	/** Job XP factor: Quick Learner x1.25. */
	public static double xp(Traits t) { return t.has(Trait.QUICK_LEARNER) ? Balance.TRAIT_QUICK_LEARNER_XP : 1.0; }

	/** How much food the villager eats: Glutton x1.2, Light Eater x0.8. */
	public static double food(Traits t) {
		if (t.has(Trait.GLUTTON)) return Balance.TRAIT_GLUTTON_FOOD;
		if (t.has(Trait.LIGHT_EATER)) return Balance.TRAIT_LIGHT_EATER_FOOD;
		return 1.0;
	}

	/** Nutrition a day: an adult 10, a baby half, times {@link #food}, rounded. */
	public static int dailyNutrition(Traits t, boolean baby) {
		double base = baby ? Balance.CHILD_NUTRITION : Balance.ADULT_NUTRITION;
		return (int) Math.round(base * food(t));
	}

	/** Greeting chance factor: Chatty x2, Shy x0.5. */
	public static double greet(Traits t) {
		if (t.has(Trait.CHATTY)) return Balance.TRAIT_CHATTY_GREET;
		if (t.has(Trait.SHY)) return Balance.TRAIT_SHY_GREET;
		return 1.0;
	}

	/** How fast friendship (and a clash's dislike) builds: Chatty x1.5, Shy x0.5. */
	public static double friendship(Traits t) {
		if (t.has(Trait.CHATTY)) return Balance.TRAIT_CHATTY_FRIENDSHIP;
		if (t.has(Trait.SHY)) return Balance.TRAIT_SHY_FRIENDSHIP;
		return 1.0;
	}

	/** The chance of going to the Tavern on an evening: Social every night, Homebody 1 night in 4, else {@link Balance#TAVERN_GO_CHANCE}. */
	public static double tavernChance(Traits t) {
		if (t.has(Trait.SOCIAL)) return Balance.TRAIT_SOCIAL_TAVERN;
		if (t.has(Trait.HOMEBODY)) return Balance.TRAIT_HOMEBODY_TAVERN;
		return Balance.TAVERN_GO_CHANCE;
	}

	/** When this villager's work starts: Early Riser 500 ticks before {@link Balance#WORK_START}, Night Owl 500 after. */
	public static int workStart(Traits t) {
		if (t.has(Trait.EARLY_RISER)) return Balance.WORK_START - Balance.TRAIT_SHIFT_OFFSET;
		if (t.has(Trait.NIGHT_OWL)) return Balance.WORK_START + Balance.TRAIT_SHIFT_OFFSET;
		return Balance.WORK_START;
	}

	/** When a tavern-goer leaves the Tavern: an Early Riser at 12000, everyone else at {@link Balance#TAVERN_LEAVE}. */
	public static int tavernLeave(Traits t) {
		return t.has(Trait.EARLY_RISER) ? Balance.TRAIT_EARLY_TAVERN_LEAVE : Balance.TAVERN_LEAVE;
	}

	/** Extra max health: Sturdy +4. */
	public static double extraHealth(Traits t) { return t.has(Trait.STURDY) ? Balance.TRAIT_STURDY_HEALTH : 0; }

	/** A guard's damage factor: Brave x1.10, a Night Owl on the night shift x1.10; both multiply. */
	public static double guardDamage(Traits t, boolean nightShift) {
		double f = 1.0;
		if (t.has(Trait.BRAVE)) f *= Balance.TRAIT_BRAVE_DAMAGE;
		if (nightShift && t.has(Trait.NIGHT_OWL)) f *= Balance.TRAIT_NIGHT_OWL_DAMAGE;
		return f;
	}

	/** The health fraction under which a wounded guard falls back: Brave later, Timid sooner. */
	public static double retreatBelow(Traits t) {
		if (t.has(Trait.BRAVE)) return Balance.TRAIT_BRAVE_RETREAT_BELOW;
		if (t.has(Trait.TIMID)) return Balance.TRAIT_TIMID_RETREAT_BELOW;
		return Balance.GUARD_RETREAT_BELOW;
	}

	/** Walk speed factor on the way to shelter: Timid x1.15. */
	public static double shelterSpeed(Traits t) { return t.has(Trait.TIMID) ? Balance.TRAIT_TIMID_SHELTER_SPEED : 1.0; }
}
