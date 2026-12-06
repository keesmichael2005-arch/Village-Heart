package dev.villageheart.core.rank;

import static dev.villageheart.core.Rank.OWNER;
import static dev.villageheart.core.Rank.RESIDENT;
import static dev.villageheart.core.Rank.STEWARD;
import static dev.villageheart.core.Rank.VISITOR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorldClaim;
import dev.villageheart.core.heart.ActionGate;
import dev.villageheart.core.heart.HeartAction;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.core.heart.Rejection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Owner decision 2026-12-06: a Steward is a co-owner, except for the Heart, the hand-over and anyone at Steward or above. */
class StewardCoOwnerTest {
	private static final HeartLocation HEART = new HeartLocation("minecraft:overworld", 1, 64, 2);
	private static final UUID BOSS = new UUID(0, 1);
	private static final UUID STEW = new UUID(0, 2);
	private static final UUID PEER = new UUID(0, 3);
	private static final UUID RES = new UUID(0, 4);
	private static final UUID VIS = new UUID(0, 5);
	private static final UUID STRANGER = new UUID(0, 6);

	private static VillageState village() {
		return VillageState.founded(HEART, BOSS, "boss", 100)
				.withRank(STEW, "stew", STEWARD, 1)
				.withRank(PEER, "peer", STEWARD, 1)
				.withRank(RES, "res", RESIDENT, 1)
				.seen(VIS, "vis", 1);
	}

	private static Set<Permission> allowed(Rank rank) {
		Set<Permission> out = EnumSet.noneOf(Permission.class);
		for (Permission p : Permission.values()) if (Permissions.allows(rank, p)) out.add(p);
		return out;
	}

	@Test
	void aStewardHasEverythingButTheHeartAndTheHandOver() {
		assertEquals(EnumSet.allOf(Permission.class), allowed(OWNER));
		assertEquals(EnumSet.complementOf(EnumSet.of(Permission.BREAK_HEART, Permission.TRANSFER_OWNERSHIP)), allowed(STEWARD));
		assertEquals(EnumSet.of(Permission.VIEW_OVERVIEW, Permission.VIEW_DETAILS, Permission.OPEN_CONTAINERS, Permission.DEPOSIT_TREASURY),
				allowed(RESIDENT));
		assertEquals(EnumSet.of(Permission.VIEW_OVERVIEW), allowed(VISITOR));
	}

	@Test
	void theScreenGateLetsAStewardWithdrawButNotHandOver() {
		Optional<VillageState> v = Optional.of(village());
		assertEquals(Optional.empty(), ActionGate.check(true, true, true, v, STEW, new HeartAction.Withdraw(1)));
		assertEquals(Optional.empty(), ActionGate.check(true, true, true, v, STEW, new HeartAction.SetRank(RES, VISITOR.ordinal())));
		assertEquals(Optional.of(Rejection.NO_PERMISSION),
				ActionGate.check(true, true, true, v, STEW, new HeartAction.Transfer(RES, RESIDENT.ordinal())));
		assertEquals(Optional.of(Rejection.NO_PERMISSION), ActionGate.check(true, true, true, v, RES, new HeartAction.Withdraw(1)));
		assertEquals(Optional.of(Rejection.NO_PERMISSION),
				ActionGate.check(true, true, true, v, RES, new HeartAction.SetRank(VIS, RESIDENT.ordinal())));
	}

	@Test
	void aStewardCannotBreakTheHeart() {
		WorldClaim w = new WorldClaim();
		w.claim(HEART, BOSS, "boss", 3, 100);
		w.update(v -> v.withRank(STEW, STEWARD));
		assertEquals(WorldClaim.BreakDecision.DENIED_NOT_OWNER, w.mayBreakHeart(HEART, STEW));
		assertEquals(WorldClaim.BreakDecision.ALLOWED_OWNER, w.mayBreakHeart(HEART, BOSS));
	}

	@Test
	void aStewardMovesPlayersBelowStewardBetweenResidentAndVisitor() {
		VillageState v = village();
		assertEquals(Optional.empty(), RankRules.setRankBy(v, STEW, VIS, RESIDENT, true));
		assertEquals(Optional.empty(), RankRules.setRankBy(v, STEW, RES, VISITOR, true));
		// offline players the village has seen follow the same rule
		assertEquals(Optional.empty(), RankRules.setRankBy(v, STEW, VIS, RESIDENT, false));
		assertEquals(Optional.empty(), RankRules.setRankBy(v, STEW, RES, VISITOR, false));
		assertEquals(Optional.empty(), RankRules.setRankBy(v, STEW, STRANGER, RESIDENT, true));
		assertEquals(Optional.of(Rejection.UNKNOWN_PLAYER), RankRules.setRankBy(v, STEW, STRANGER, RESIDENT, false));
		VillageState after = v.withRank(VIS, "vis", RESIDENT, 2).withRank(RES, "res", VISITOR, 2);
		assertEquals(BOSS, after.owner());
		assertTrue(!after.ranks().containsKey(BOSS) && !after.ranks().containsValue(OWNER), after.ranks().toString());
	}

	@Test
	void everyRefusalOfASteward() {
		VillageState v = village();
		for (boolean online : new boolean[] {true, false}) {
			for (Rank wanted : new Rank[] {STEWARD, RESIDENT, VISITOR}) {
				assertEquals(Optional.of(Rejection.OWNER_RANK_FIXED), RankRules.setRankBy(v, STEW, BOSS, wanted, online), "the Owner to " + wanted);
				assertEquals(Optional.of(Rejection.STEWARD_OWN_RANK), RankRules.setRankBy(v, STEW, STEW, wanted, online), "themselves to " + wanted);
				assertEquals(Optional.of(Rejection.STEWARD_OVER_STEWARD), RankRules.setRankBy(v, STEW, PEER, wanted, online), "a Steward to " + wanted);
			}
			assertEquals(Optional.of(Rejection.STEWARD_CANNOT_PROMOTE), RankRules.setRankBy(v, STEW, RES, STEWARD, online));
			assertEquals(Optional.of(Rejection.STEWARD_CANNOT_PROMOTE), RankRules.setRankBy(v, STEW, VIS, STEWARD, online));
			assertEquals(Optional.of(Rejection.BAD_RANK), RankRules.setRankBy(v, STEW, RES, OWNER, online));
		}
	}

	@Test
	void belowStewardNobodyChangesRanks() {
		VillageState v = village();
		assertEquals(Optional.of(Rejection.NO_PERMISSION), RankRules.setRankBy(v, RES, VIS, RESIDENT, true));
		assertEquals(Optional.of(Rejection.NO_PERMISSION), RankRules.setRankBy(v, VIS, RES, VISITOR, true));
	}

	@Test
	void theRanksAsTheyAreNowDecide() {
		VillageState before = village();
		assertEquals(Optional.empty(), RankRules.setRankBy(before, STEW, RES, VISITOR, true));
		// the Owner makes the target a Steward while the first Steward's screen still shows a Resident
		VillageState promoted = before.withRank(RES, "res", STEWARD, 2);
		assertEquals(Optional.of(Rejection.STEWARD_OVER_STEWARD), RankRules.setRankBy(promoted, STEW, RES, VISITOR, true));
		// and the one asking loses the rank meanwhile
		VillageState demoted = before.withRank(STEW, "stew", RESIDENT, 2);
		assertEquals(Optional.of(Rejection.NO_PERMISSION), RankRules.setRankBy(demoted, STEW, RES, VISITOR, true));
	}

	@Test
	void theOwnerStillMakesAndChangesStewards() {
		VillageState v = village();
		assertEquals(Optional.empty(), RankRules.setRankBy(v, BOSS, RES, STEWARD, true));
		assertEquals(Optional.empty(), RankRules.setRankBy(v, BOSS, PEER, VISITOR, false));
		assertEquals(Optional.of(Rejection.OWNER_RANK_FIXED), RankRules.setRankBy(v, BOSS, BOSS, RESIDENT, true));
		assertEquals(Optional.empty(), RankRules.transfer(v, BOSS, STEW, Optional.of(STEWARD)));
	}
}
