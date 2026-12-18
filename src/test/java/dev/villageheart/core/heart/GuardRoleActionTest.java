package dev.villageheart.core.heart;

import static dev.villageheart.core.heart.Rejection.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.guard.GuardRole;
import dev.villageheart.heart.net.HeartCodecs;
import io.netty.buffer.Unpooled;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** #52: the SetGuardRole action's gate (Steward and above, like the Shift button) and the role in the villager row. */
class GuardRoleActionTest {
	private static final HeartLocation HEART = new HeartLocation("minecraft:overworld", 0, 64, 0);
	private static final UUID OWNER = UUID.randomUUID(), STEWARD = UUID.randomUUID(), RESIDENT = UUID.randomUUID();
	private static final Optional<VillageState> VILLAGE = Optional.of(VillageState.founded(HEART, OWNER, "O", 0)
			.withRank(STEWARD, Rank.STEWARD).withRank(RESIDENT, Rank.RESIDENT));

	private static Optional<Rejection> gate(UUID p, HeartAction a) { return ActionGate.check(true, true, true, VILLAGE, p, a); }

	@Test
	void aRoleThatDoesNotExistIsRefusedBeforeThePermission() {
		UUID g = UUID.randomUUID();
		assertEquals(Optional.of(BAD_ROLE), gate(STEWARD, new HeartAction.SetGuardRole(g, 2)));
		assertEquals(Optional.of(BAD_ROLE), gate(RESIDENT, new HeartAction.SetGuardRole(g, -1)), "malformed is checked before the permission");
		assertEquals(Optional.of(NO_PERMISSION), gate(RESIDENT, new HeartAction.SetGuardRole(g, 1)));
		for (GuardRole r : GuardRole.values()) assertEquals(Optional.empty(), gate(STEWARD, new HeartAction.SetGuardRole(g, r.ordinal())));
		assertEquals(Optional.empty(), gate(OWNER, new HeartAction.SetGuardRole(g, 1)));
	}

	@Test
	void everyRoleRoundTripsInARow() {
		for (GuardRole role : GuardRole.values()) {
			VillagerRow row = new VillagerRow(UUID.randomUUID(), "n", "guard", "x", 1, 0, 100, NeedsFlags.UNKNOWN, ActivityKind.PATROLLING, false, false,
					false, true, false, GuardShiftView.NIGHT_AUTO, role);
			var buf = Unpooled.buffer();
			HeartCodecs.VILLAGER_ROW.encode(buf, row);
			assertEquals(row, HeartCodecs.VILLAGER_ROW.decode(buf));
			assertEquals(0, buf.readableBytes());
		}
	}

	@Test
	void theRowCarriesTheGuardsRole() {
		UUID g = new UUID(7, 1);
		var village = VillageState.founded(HEART, OWNER, "O", 0)
				.withWorker(new dev.villageheart.core.WorkerRecord(g, "guard", new HeartLocation("minecraft:overworld", 30, 64, 0), new HeartLocation("minecraft:overworld", 31, 64, 2)))
				.withGuardRole(g, GuardRole.BOW);
		var fact = new VillageFacts.VillagerFact(g, "", 0, "guard", "", 1, 0, NeedsFlags.UNKNOWN, ActivityKind.PATROLLING, false, false, false, true,
				GuardShiftView.of(village.guardShift(g)), village.guardRole(g));
		assertEquals(GuardRole.BOW, fact.role());
	}
}
