package dev.villageheart.core.guard;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.guard.ArcherRules.Bow;
import dev.villageheart.core.guard.ArcherRules.Box;
import dev.villageheart.core.guard.ArcherRules.Candidate;
import dev.villageheart.core.guard.ArcherRules.Move;
import dev.villageheart.core.guard.GuardTargets.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

/** #52 (Kees, 2026-12-18): archers. */
class ArcherRulesTest {
	private static Candidate c(int id, Kind k, double dist, boolean targetsVillager, boolean hitVillager) {
		return new Candidate(id, k, dist * dist, true, targetsVillager, hitVillager, false, false);
	}

	@Test
	void theRoleIsSwordByDefaultAndAppendOnly() {
		assertEquals(List.of(GuardRole.SWORD, GuardRole.BOW), List.of(GuardRole.values()), "ordinals are sent: append only");
		assertEquals("bow", GuardRole.BOW.id());
		assertEquals(GuardRole.BOW, GuardRole.byId("bow").orElseThrow());
		assertTrue(GuardRole.byId("crossbow").isEmpty());
		assertEquals(GuardRole.BOW, GuardRole.SWORD.next());
		assertEquals(GuardRole.SWORD, GuardRole.BOW.next());
	}

	@Test
	void shootsOnlyWhatTargetsOrHitsAVillager() {
		assertTrue(ArcherRules.choose(List.of(c(1, Kind.HOSTILE, 10, false, false))).isEmpty(), "a zombie minding its own business");
		assertEquals(2, ArcherRules.choose(List.of(c(1, Kind.HOSTILE, 5, false, false), c(2, Kind.HOSTILE, 12, true, false))).orElseThrow().id());
		assertEquals(3, ArcherRules.choose(List.of(c(3, Kind.HOSTILE, 12, false, true))).orElseThrow().id(), "it hit a villager");
		assertEquals(4, ArcherRules.choose(List.of(new Candidate(4, Kind.HOSTILE, 100, true, false, false, true, false))).orElseThrow().id(), "it hurt the archer");
	}

	@Test
	void neverACreeperEvenOneThatHuntsAVillager() {
		assertTrue(ArcherRules.choose(List.of(c(1, Kind.CREEPER, 10, true, true))).isEmpty());
		assertTrue(ArcherRules.choose(List.of(new Candidate(1, Kind.CREEPER, 100, true, true, true, true, true))).isEmpty());
	}

	@Test
	void everyRaiderOfTheRaid() {
		assertEquals(5, ArcherRules.choose(List.of(new Candidate(5, Kind.RAIDER, 400, true, false, false, false, true))).orElseThrow().id());
		assertTrue(ArcherRules.choose(List.of(new Candidate(5, Kind.RAIDER, 400, true, false, false, false, false))).isEmpty(), "no raid: a pillager that hunts nobody");
	}

	@Test
	void onlyWhatItSeesWithinItsSight() {
		assertTrue(ArcherRules.choose(List.of(new Candidate(1, Kind.HOSTILE, 100, false, true, false, false, false))).isEmpty(), "not visible");
		double far = Balance.ARCHER_SIGHT + 1;
		assertTrue(ArcherRules.choose(List.of(c(1, Kind.HOSTILE, far, true, false))).isEmpty(), "out of sight");
	}

	@Test
	void hurtMeThenVillagerAttackersThenNearest() {
		var hurtMe = new Candidate(9, Kind.HOSTILE, 400, true, false, false, true, false);
		assertEquals(9, ArcherRules.choose(List.of(c(1, Kind.HOSTILE, 5, true, false), hurtMe)).orElseThrow().id());
		assertEquals(1, ArcherRules.choose(List.of(c(2, Kind.HOSTILE, 15, true, false), c(1, Kind.HOSTILE, 9, true, false))).orElseThrow().id());
	}

	@Test
	void keepsEightToSixteenBlocksBack() {
		assertEquals(8.0, Balance.ARCHER_STANDOFF_MIN);
		assertEquals(16.0, Balance.ARCHER_STANDOFF_MAX);
		assertEquals(Move.AWAY, ArcherRules.move(4, true));
		assertEquals(Move.HOLD, ArcherRules.move(8, true));
		assertEquals(Move.HOLD, ArcherRules.move(12, true));
		assertEquals(Move.HOLD, ArcherRules.move(16, true));
		assertEquals(Move.CLOSER, ArcherRules.move(20, true));
		assertEquals(Move.CLOSER, ArcherRules.move(12, false), "no line of sight: find one");
		assertEquals(Move.AWAY, ArcherRules.move(4, false), "too close still steps back first");
	}

	@Test
	void holdsFireWithAFriendInTheLine() {
		Box villager = new Box(4.7, 0, -0.3, 5.3, 1.95, 0.3);
		assertFalse(ArcherRules.clearShot(0, 1.5, 0, 10, 1.0, 0, List.of(villager)), "straight through the villager");
		assertTrue(ArcherRules.clearShot(0, 1.5, 0, 10, 1.0, 0, List.of(new Box(4.7, 0, 2.7, 5.3, 1.95, 3.3))), "beside the line");
		assertTrue(ArcherRules.clearShot(0, 1.5, 0, 10, 1.0, 0, List.of(new Box(11.7, 0, -0.3, 12.3, 1.95, 0.3))), "behind the target");
		assertTrue(ArcherRules.clearShot(0, 1.5, 0, 10, 1.0, 0, List.of()));
		assertFalse(ArcherRules.clearShot(0, 1.5, 0, 0, 1.0, 10, List.of(new Box(-0.5, 0, 5, 0.5, 2.7, 6))), "a golem in the line");
	}

	@Test
	void theBestBowCountsEnchantments() {
		Bow plain = new Bow(0, 0, 0, 0, 1.0, 0), power3 = new Bow(3, 0, 0, 0, 1.0, 1), flame = new Bow(0, 0, 1, 0, 1.0, 2);
		assertTrue(ArcherRules.bowScore(power3) > ArcherRules.bowScore(plain));
		assertTrue(ArcherRules.bowScore(flame) > ArcherRules.bowScore(plain));
		assertEquals(power3, ArcherRules.bestBow(List.of(plain, flame, power3)).orElseThrow());
		Bow worn = new Bow(0, 0, 0, 0, 0.05, 3);
		assertEquals(plain, ArcherRules.bestBow(List.of(worn, plain)).orElseThrow(), "the same bow with more durability");
		assertTrue(ArcherRules.bestBow(List.of(worn)).isEmpty(), "a bow about to break is no bow");
		assertTrue(ArcherRules.bestBow(List.of()).isEmpty());
	}

	@Test
	void arrowsGainTheLevelBonus() {
		assertEquals(0.0, ArcherRules.arrowBonus(1));
		assertEquals(1.0, ArcherRules.arrowBonus(2));
		assertEquals(2.0, ArcherRules.arrowBonus(3));
		assertEquals(2.0, ArcherRules.arrowBonus(7), "clamped to the top level");
	}

	/** #132: an archer's traits change its arrows as they change a sword guard's hits: Brave x1.10, a Night Owl on the night shift x1.10. */
	@Test
	void traitsScaleTheArrowDamage() {
		var brave = dev.villageheart.core.people.Traits.of(dev.villageheart.core.people.Trait.BRAVE, dev.villageheart.core.people.Trait.CHATTY);
		var owl = dev.villageheart.core.people.Traits.of(dev.villageheart.core.people.Trait.NIGHT_OWL, dev.villageheart.core.people.Trait.SHY);
		var timid = dev.villageheart.core.people.Traits.of(dev.villageheart.core.people.Trait.TIMID, dev.villageheart.core.people.Trait.SHY);
		assertEquals(2.0, ArcherRules.arrowDamage(1, 1.0), 1e-9);
		assertEquals(4.0, ArcherRules.arrowDamage(3, 1.0), 1e-9);
		assertEquals(2.2, ArcherRules.arrowDamage(1, dev.villageheart.core.people.TraitEffects.guardDamage(brave, false)), 1e-9);
		assertEquals(3.3, ArcherRules.arrowDamage(2, dev.villageheart.core.people.TraitEffects.guardDamage(owl, true)), 1e-9);
		assertEquals(3.0, ArcherRules.arrowDamage(2, dev.villageheart.core.people.TraitEffects.guardDamage(owl, false)), 1e-9);
		assertEquals(2.0, ArcherRules.arrowDamage(1, dev.villageheart.core.people.TraitEffects.guardDamage(timid, true)), 1e-9);
	}
}
