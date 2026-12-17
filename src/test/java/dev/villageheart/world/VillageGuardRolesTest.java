package dev.villageheart.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.guard.GuardRole;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** #52: the guard's role (Sword / Bow) in the village state and its save: a flat, optional key, so old saves load with Sword. */
class VillageGuardRolesTest {
	private static final String DIM = "minecraft:overworld";
	private static final HeartLocation HEART = new HeartLocation(DIM, 0, 64, 0);
	private static final HeartLocation BARRACKS = new HeartLocation(DIM, 30, 64, 0);
	private static final UUID G1 = new UUID(7, 1), G2 = new UUID(7, 2), FARMER = new UUID(7, 9);

	private static WorkerRecord guard(UUID id, int block) { return new WorkerRecord(id, "guard", BARRACKS, new HeartLocation(DIM, 30 + block, 64, 2)); }

	private static VillageState withGuards() {
		return VillageState.founded(HEART, new UUID(0, 1), "o", 0).withWorker(guard(G1, 1)).withWorker(guard(G2, 2));
	}

	private static JsonObject encode(VillageState v) { return VillageCodecs.VILLAGE_STATE.encodeStart(JsonOps.INSTANCE, v).getOrThrow().getAsJsonObject(); }

	private static VillageState decode(JsonObject o) { return VillageCodecs.VILLAGE_STATE.parse(JsonOps.INSTANCE, o).getOrThrow(); }

	@Test
	void aGuardIsASwordUntilSetToBow() {
		VillageState v = withGuards();
		assertEquals(GuardRole.SWORD, v.guardRole(G1));
		VillageState bow = v.withGuardRole(G2, GuardRole.BOW);
		assertEquals(GuardRole.BOW, bow.guardRole(G2));
		assertEquals(GuardRole.SWORD, bow.guardRole(G1));
		assertEquals(GuardRole.SWORD, bow.withGuardRole(G2, GuardRole.SWORD).guardRole(G2));
		assertEquals(v, v.withGuardRole(FARMER, GuardRole.BOW), "a non-guard is a no-op");
	}

	@Test
	void otherChangesKeepTheRole() {
		VillageState v = withGuards().withGuardRole(G1, GuardRole.BOW);
		assertEquals(GuardRole.BOW, v.withTreasury(9).guardRole(G1));
		assertEquals(GuardRole.BOW, v.withWorker(new WorkerRecord(FARMER, "farmer", BARRACKS, new HeartLocation(DIM, 40, 64, 2))).guardRole(G1));
	}

	@Test
	void firingForgetsTheRole() {
		VillageState v = withGuards().withGuardRole(G1, GuardRole.BOW).withoutWorker(G1);
		assertEquals(GuardRole.SWORD, v.withWorker(guard(G1, 1)).guardRole(G1), "a rehired guard starts with the sword");
	}

	@Test
	void roundTripAndAFlatOptionalKey() {
		VillageState v = withGuards().withGuardRole(G2, GuardRole.BOW);
		JsonObject saved = encode(v);
		assertTrue(saved.has("guard_roles"), "a flat key next to guard_shifts: " + saved.keySet());
		assertEquals(v, decode(saved));
		assertEquals(GuardRole.BOW, decode(saved).guardRole(G2));
	}

	@Test
	void aSaveWithoutTheKeyLoadsWithSword() {
		JsonObject old = encode(withGuards().withGuardRole(G2, GuardRole.BOW));
		old.remove("guard_roles");
		VillageState v = decode(old);
		assertEquals(GuardRole.SWORD, v.guardRole(G1));
		assertEquals(GuardRole.SWORD, v.guardRole(G2));
	}

	@Test
	void anUnknownRoleOrANonGuardIsDropped() {
		JsonObject o = encode(withGuards().withGuardRole(G2, GuardRole.BOW));
		var roles = new com.google.gson.JsonArray();
		JsonObject bad = new JsonObject();
		bad.addProperty("villager", G1.toString());
		bad.addProperty("role", "trebuchet");
		roles.add(bad);
		JsonObject farmer = new JsonObject();
		farmer.addProperty("villager", FARMER.toString());
		farmer.addProperty("role", "bow");
		roles.add(farmer);
		JsonObject good = new JsonObject();
		good.addProperty("villager", G2.toString());
		good.addProperty("role", "bow");
		roles.add(good);
		o.add("guard_roles", roles);
		VillageState v = decode(o);
		assertEquals(GuardRole.SWORD, v.guardRole(G1));
		assertEquals(GuardRole.BOW, v.guardRole(G2));
		assertFalse(v.guardRoles().containsKey(FARMER));
	}
}
