package dev.villageheart.worker.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GuardRuntimeForgetTest {
	@AfterEach
	void clear() {
		GuardRuntime.resetForTests();
		GuardSystem.resetForTests();
	}

	@Test
	void forgetServerStateDropsStaleGuardMaps() {
		UUID id = new UUID(0, 99);
		GuardRuntime.rememberForTests(id);
		assertEquals(1, GuardRuntime.heldForTests());
		Guards.forgetServerState();
		assertEquals(0, GuardRuntime.heldForTests(), "a new world must not inherit the last server's guards");
	}
}
