package dev.villageheart.core.people;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.Balance;
import org.junit.jupiter.api.Test;

/** What each trait does (#132): every number is in {@link Balance}, and neutral traits change nothing. */
class TraitEffectsTest {
	private static Traits of(Trait a, Trait b) { return new Traits(java.util.List.of(a, b)); }

	@Test
	void workSpeed() {
		assertEquals(1.10, TraitEffects.workSpeed(of(Trait.HARD_WORKER, Trait.STURDY)), 1e-9);
		assertEquals(0.90, TraitEffects.workSpeed(of(Trait.LAZY, Trait.CHATTY)), 1e-9);
		assertEquals(1.0, TraitEffects.workSpeed(of(Trait.BRAVE, Trait.CHATTY)), 1e-9);
		assertEquals(1.0, TraitEffects.workSpeed(Traits.NONE), 1e-9);
	}

	@Test
	void jobXp() {
		assertEquals(Balance.TRAIT_QUICK_LEARNER_XP, TraitEffects.xp(of(Trait.QUICK_LEARNER, Trait.LAZY)), 1e-9);
		assertEquals(1.25, Balance.TRAIT_QUICK_LEARNER_XP, 1e-9);
		assertEquals(1.0, TraitEffects.xp(of(Trait.LAZY, Trait.SHY)), 1e-9);
	}

	@Test
	void foodAndTheFoodDays() {
		assertEquals(1.2, TraitEffects.food(of(Trait.GLUTTON, Trait.SHY)), 1e-9);
		assertEquals(0.8, TraitEffects.food(of(Trait.LIGHT_EATER, Trait.SHY)), 1e-9);
		assertEquals(1.0, TraitEffects.food(Traits.NONE), 1e-9);
		// a glutton's dinner is 12 nutrition, a light eater's 8
		assertEquals(12, TraitEffects.dailyNutrition(of(Trait.GLUTTON, Trait.SHY), false));
		assertEquals(8, TraitEffects.dailyNutrition(of(Trait.LIGHT_EATER, Trait.SHY), false));
		assertEquals(10, TraitEffects.dailyNutrition(Traits.NONE, false));
		assertEquals(5, TraitEffects.dailyNutrition(Traits.NONE, true), "a baby eats half");
	}

	@Test
	void greetingsAndFriendship() {
		assertEquals(2.0, TraitEffects.greet(of(Trait.CHATTY, Trait.LAZY)), 1e-9);
		assertEquals(0.5, TraitEffects.greet(of(Trait.SHY, Trait.LAZY)), 1e-9);
		assertEquals(1.0, TraitEffects.greet(of(Trait.BRAVE, Trait.LAZY)), 1e-9);
		assertEquals(1.5, TraitEffects.friendship(of(Trait.CHATTY, Trait.LAZY)), 1e-9);
		assertEquals(0.5, TraitEffects.friendship(of(Trait.SHY, Trait.LAZY)), 1e-9);
	}

	@Test
	void tavernOdds() {
		assertEquals(1.0, TraitEffects.tavernChance(of(Trait.SOCIAL, Trait.LAZY)), 1e-9);
		assertEquals(0.25, TraitEffects.tavernChance(of(Trait.HOMEBODY, Trait.LAZY)), 1e-9);
		assertEquals(Balance.TAVERN_GO_CHANCE, TraitEffects.tavernChance(of(Trait.BRAVE, Trait.LAZY)), 1e-9);
	}

	@Test
	void theDayShape() {
		assertEquals(Balance.WORK_START - 500, TraitEffects.workStart(of(Trait.EARLY_RISER, Trait.LAZY)));
		assertEquals(Balance.WORK_START + 500, TraitEffects.workStart(of(Trait.NIGHT_OWL, Trait.LAZY)));
		assertEquals(Balance.WORK_START, TraitEffects.workStart(Traits.NONE));
		assertEquals(12000, TraitEffects.tavernLeave(of(Trait.EARLY_RISER, Trait.LAZY)));
		assertEquals(Balance.TAVERN_LEAVE, TraitEffects.tavernLeave(of(Trait.NIGHT_OWL, Trait.LAZY)));
	}

	@Test
	void guardsAndHealth() {
		assertEquals(4, TraitEffects.extraHealth(of(Trait.STURDY, Trait.LAZY)), 1e-9);
		assertEquals(0, TraitEffects.extraHealth(of(Trait.BRAVE, Trait.LAZY)), 1e-9);
		assertEquals(1.10, TraitEffects.guardDamage(of(Trait.BRAVE, Trait.LAZY), false), 1e-9);
		assertEquals(1.0, TraitEffects.guardDamage(of(Trait.NIGHT_OWL, Trait.LAZY), false), 1e-9, "a night owl by day: no bonus");
		assertEquals(1.10, TraitEffects.guardDamage(of(Trait.NIGHT_OWL, Trait.LAZY), true), 1e-9, "a night owl on the night shift");
		assertEquals(1.21, TraitEffects.guardDamage(of(Trait.NIGHT_OWL, Trait.BRAVE), true), 1e-9, "both multiply");
		assertTrue(TraitEffects.retreatBelow(of(Trait.BRAVE, Trait.LAZY)) < Balance.GUARD_RETREAT_BELOW, "brave falls back later");
		assertTrue(TraitEffects.retreatBelow(of(Trait.TIMID, Trait.LAZY)) > Balance.GUARD_RETREAT_BELOW, "timid falls back sooner");
		assertEquals(Balance.GUARD_RETREAT_BELOW, TraitEffects.retreatBelow(Traits.NONE), 1e-9);
		assertEquals(1.15, TraitEffects.shelterSpeed(of(Trait.TIMID, Trait.LAZY)), 1e-9);
		assertEquals(1.0, TraitEffects.shelterSpeed(of(Trait.BRAVE, Trait.LAZY)), 1e-9);
	}
}
