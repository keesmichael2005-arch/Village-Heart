package dev.villageheart.core.people;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Villager lives (#132): every villager gets two traits, rolled once from its id, never a contradicting pair. */
class TraitRollTest {
	private static UUID id(int i) { return new UUID(i * 0x9E3779B97F4A7C15L, ~i * 0xC2B2AE3D27D4EB4FL); }

	@Test
	void everyVillagerGetsTwoDifferentTraitsThatNeverContradict() {
		for (int i = 0; i < 5000; i++) {
			Traits t = Traits.roll(id(i));
			assertEquals(2, t.list().size(), "always two traits");
			assertNotEquals(t.list().get(0), t.list().get(1), "two different traits");
			assertFalse(Trait.contradict(t.list().get(0), t.list().get(1)), "never a contradicting pair: " + t);
		}
	}

	@Test
	void theRollIsStableForTheSameVillager() {
		for (int i = 0; i < 200; i++) assertEquals(Traits.roll(id(i)), Traits.roll(id(i)));
	}

	@Test
	void everyTraitTurnsUpAndPairsVary() {
		Set<Trait> seen = EnumSet.noneOf(Trait.class);
		Set<Traits> pairs = new java.util.HashSet<>();
		for (int i = 0; i < 2000; i++) {
			Traits t = Traits.roll(id(i));
			seen.addAll(t.list());
			pairs.add(t);
		}
		assertEquals(EnumSet.allOf(Trait.class), seen, "every trait is rolled by somebody");
		assertTrue(pairs.size() > 50, "many different pairs: " + pairs.size());
	}

	@Test
	void theContradictingPairsAreTheSixOfThePlan() {
		assertTrue(Trait.contradict(Trait.HARD_WORKER, Trait.LAZY));
		assertTrue(Trait.contradict(Trait.GLUTTON, Trait.LIGHT_EATER));
		assertTrue(Trait.contradict(Trait.EARLY_RISER, Trait.NIGHT_OWL));
		assertTrue(Trait.contradict(Trait.BRAVE, Trait.TIMID));
		assertTrue(Trait.contradict(Trait.CHATTY, Trait.SHY));
		assertTrue(Trait.contradict(Trait.SOCIAL, Trait.HOMEBODY));
		assertTrue(Trait.contradict(Trait.LAZY, Trait.HARD_WORKER), "both ways");
		assertFalse(Trait.contradict(Trait.STURDY, Trait.QUICK_LEARNER), "these two have no opposite");
		assertFalse(Trait.contradict(Trait.BRAVE, Trait.CHATTY));
	}

	@Test
	void theEnumIsAppendOnly() {
		// ordinals are saved: a new trait goes at the end
		Trait[] order = {Trait.HARD_WORKER, Trait.LAZY, Trait.QUICK_LEARNER, Trait.EARLY_RISER, Trait.NIGHT_OWL, Trait.GLUTTON, Trait.LIGHT_EATER,
				Trait.STURDY, Trait.BRAVE, Trait.TIMID, Trait.CHATTY, Trait.SHY, Trait.SOCIAL, Trait.HOMEBODY};
		for (int i = 0; i < order.length; i++) assertEquals(i, order[i].ordinal(), order[i].name());
	}

	@Test
	void neutralTraitsHaveNone() {
		assertTrue(Traits.NONE.list().isEmpty());
		assertFalse(Traits.NONE.has(Trait.LAZY));
	}
}
