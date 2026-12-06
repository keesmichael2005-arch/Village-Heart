package dev.villageheart.core.path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PathDropTest {
	@Test
	void aTwoBlockDropIsBanned() {
		assertTrue(PathDrop.allows(0));
		assertTrue(PathDrop.allows(1), "one block is a step");
		assertFalse(PathDrop.allows(2));
		assertFalse(PathDrop.allows(4));
	}
}
