package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Balance;
import dev.villageheart.core.ClaimRules;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** #146: moving the Heart. Who may pack it, where it may be placed, where a lost one goes home, and the two-step break. */
class HeartMoveTest {
	static final String OW = "minecraft:overworld";
	static final HeartLocation OLD = new HeartLocation(OW, 100, 64, -40);

	static HeartLocation at(int x, int y, int z) { return new HeartLocation(OW, x, y, z); }

	// ---- who -----------------------------------------------------------------------------------

	@Test void ownerAndStewardsMayMoveTheHeart() {
		assertTrue(HeartMove.mayMove(Rank.OWNER));
		assertTrue(HeartMove.mayMove(Rank.STEWARD));
		assertFalse(HeartMove.mayMove(Rank.RESIDENT));
		assertFalse(HeartMove.mayMove(Rank.VISITOR));
	}

	@Test void onlyTheOwnerStillReleases() {
		assertTrue(Permissions.allows(Rank.OWNER, Permission.BREAK_HEART));
		assertFalse(Permissions.allows(Rank.STEWARD, Permission.BREAK_HEART));
	}

	// ---- where ---------------------------------------------------------------------------------

	@Test void aSpotNearABellInsideTheClaimIsAllowed() {
		assertEquals(HeartMove.Spot.OK, HeartMove.checkSpot(OLD, at(130, 64, -40), 4));
		assertEquals(HeartMove.Spot.OK, HeartMove.checkSpot(OLD, OLD, 0), "the old spot itself");
	}

	@Test void theBellMayBeAtMostSixteenBlocksAway() {
		assertEquals(HeartMove.Spot.OK, HeartMove.checkSpot(OLD, at(110, 64, -40), ClaimRules.MAX_BELL_DISTANCE));
		assertEquals(HeartMove.Spot.NO_BELL_NEARBY, HeartMove.checkSpot(OLD, at(110, 64, -40), ClaimRules.MAX_BELL_DISTANCE + 0.01));
		assertEquals(HeartMove.Spot.NO_BELL_NEARBY, HeartMove.checkSpot(OLD, at(110, 64, -40), -1), "no bell found");
	}

	@Test void theNewSpotMustBeInsideTheCurrentClaim() {
		int r = Balance.CLAIM_RADIUS;
		assertEquals(HeartMove.Spot.OK, HeartMove.checkSpot(OLD, at(100 + r, 64, -40), 3), "the edge counts as inside");
		assertEquals(HeartMove.Spot.OUTSIDE_CLAIM, HeartMove.checkSpot(OLD, at(100 + r + 1, 64, -40), 3));
		assertEquals(HeartMove.Spot.OUTSIDE_CLAIM, HeartMove.checkSpot(OLD, at(100 + 60, 64 + 60, -40), 3), "a sphere, not a box");
	}

	@Test void anotherDimensionIsRefusedFirst() {
		HeartLocation nether = new HeartLocation("minecraft:the_nether", 100, 64, -40);
		assertEquals(HeartMove.Spot.OTHER_DIMENSION, HeartMove.checkSpot(OLD, nether, 2));
		assertEquals(HeartMove.Spot.OTHER_DIMENSION, HeartMove.checkSpot(OLD, nether, -1));
	}

	@Test void theClaimIsCheckedBeforeTheBell() {
		assertEquals(HeartMove.Spot.OUTSIDE_CLAIM, HeartMove.checkSpot(OLD, at(400, 64, -40), -1));
	}

	@Test void everyRefusalHasItsOwnMessageKey() {
		Set<String> keys = new java.util.HashSet<>();
		for (HeartMove.Spot s : HeartMove.Spot.values()) {
			if (s == HeartMove.Spot.OK) continue;
			assertTrue(s.langKey().startsWith("message.villageheart.heart.move."), s.langKey());
			assertTrue(keys.add(s.langKey()), "repeated key " + s.langKey());
		}
	}

	// ---- home ----------------------------------------------------------------------------------

	@Test void aLostHeartGoesBackToItsOldSpotWhenItIsFree() {
		Optional<HeartLocation> home = HeartMove.pickHome(OLD, l -> true, l -> 3);
		assertEquals(Optional.of(OLD), home);
	}

	@Test void theOldSpotNeedsNoBellToTakeItBack() {
		assertEquals(Optional.of(OLD), HeartMove.pickHome(OLD, l -> true, l -> -1));
	}

	@Test void aTakenOldSpotFallsBackToTheNearestFreeCell() {
		HeartLocation free = at(100, 65, -40);
		List<HeartLocation> asked = new ArrayList<>();
		Optional<HeartLocation> home = HeartMove.pickHome(OLD, l -> {
			asked.add(l);
			return l.equals(free) || l.equals(at(103, 64, -40));
		}, l -> 5);
		assertEquals(Optional.of(free), home, "one block up is nearer than three across");
		assertEquals(OLD, asked.get(0), "the old spot is tried first");
	}

	@Test void theFallbackMustBeNearABellAndInsideTheClaim() {
		HeartLocation near = at(101, 64, -40), farther = at(102, 64, -40);
		Optional<HeartLocation> home = HeartMove.pickHome(OLD, l -> !l.equals(OLD), l -> l.equals(near) ? 17 : l.equals(farther) ? 16 : 30);
		assertEquals(Optional.of(farther), home, "the nearer cell has no bell within 16");
	}

	@Test void theSearchOrderIsNearestFirstAndStaysInsideTheSearchRadius() {
		List<HeartLocation> order = HeartMove.homeOrder(OLD);
		assertEquals(OLD, order.get(0));
		long last = -1;
		int r = Balance.HEART_HOME_SEARCH_RADIUS;
		for (HeartLocation l : order) {
			long dx = l.x() - OLD.x(), dy = l.y() - OLD.y(), dz = l.z() - OLD.z();
			long d = dx * dx + dy * dy + dz * dz;
			assertTrue(d >= last, "ordered by distance at " + l);
			assertTrue(d <= (long) r * r, "inside the search radius: " + l);
			last = d;
		}
		assertEquals(order.size(), new java.util.HashSet<>(order).size(), "no cell twice");
		assertTrue(r < Balance.CLAIM_RADIUS, "every cell searched is inside the claim");
	}

	@Test void noFreeCellAnywhereLeavesTheHeartPacked() {
		assertEquals(Optional.empty(), HeartMove.pickHome(OLD, l -> false, l -> 1));
		assertEquals(Optional.empty(), HeartMove.pickHome(OLD, l -> !l.equals(OLD), l -> -1), "free cells, but no bell");
	}

	@Test void theHomeSearchIsDeterministic() {
		assertEquals(HeartMove.homeOrder(OLD), HeartMove.homeOrder(OLD));
		assertEquals(at(100, 63, -40), HeartMove.homeOrder(OLD).get(1), "ties go down first, then along x, then z");
	}

	// ---- the two-step break --------------------------------------------------------------------

	static final UUID A = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
	static final UUID B = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");

	@Test void theFirstBreakOnlyWarnsAndArms() {
		HeartMove.BreakStep s = HeartMove.onBreak(null, A, 1000);
		assertFalse(s.release());
		assertEquals(new HeartMove.BreakArm(A, 1000 + Balance.HEART_BREAK_CONFIRM_TICKS), s.armed());
	}

	@Test void aSecondBreakByTheSamePlayerWithinTheWindowReleases() {
		HeartMove.BreakStep first = HeartMove.onBreak(null, A, 1000);
		HeartMove.BreakStep second = HeartMove.onBreak(first.armed(), A, 1000 + Balance.HEART_BREAK_CONFIRM_TICKS);
		assertTrue(second.release(), "the last tick of the window still counts");
		assertNull(second.armed(), "a release disarms");
		assertTrue(HeartMove.onBreak(first.armed(), A, 1000).release(), "in the same tick");
	}

	@Test void aBreakAfterTheWindowWarnsAgain() {
		HeartMove.BreakStep first = HeartMove.onBreak(null, A, 1000);
		HeartMove.BreakStep late = HeartMove.onBreak(first.armed(), A, 1001 + Balance.HEART_BREAK_CONFIRM_TICKS);
		assertFalse(late.release());
		assertEquals(new HeartMove.BreakArm(A, 1001 + 2L * Balance.HEART_BREAK_CONFIRM_TICKS), late.armed(), "armed again from now");
	}

	@Test void anotherPlayersBreakDoesNotCountAsTheSecond() {
		HeartMove.BreakStep first = HeartMove.onBreak(null, A, 1000);
		HeartMove.BreakStep other = HeartMove.onBreak(first.armed(), B, 1010);
		assertFalse(other.release());
		assertEquals(B, other.armed().player(), "the window is now B's");
		assertFalse(HeartMove.onBreak(other.armed(), A, 1020).release(), "A's window is gone");
	}

	@Test void theWindowIsTenSeconds() {
		assertEquals(200, Balance.HEART_BREAK_CONFIRM_TICKS);
	}

	// ---- the token -----------------------------------------------------------------------------

	@Test void onlyTheLiveTokenPlaces() {
		assertTrue(HeartMove.isLive(77L, 77L));
		assertFalse(HeartMove.isLive(77L, 78L), "a stale item");
		assertFalse(HeartMove.isLive(0L, 0L), "an item with no token, or a village that is not packed");
		assertFalse(HeartMove.isLive(77L, 0L), "the village is not packed any more");
	}

	@Test void aNewTokenIsNeverZero() {
		long[] draws = {0L, 0L, 42L};
		int[] i = {0};
		assertEquals(42L, HeartMove.newToken(() -> draws[i[0]++]));
	}
}
