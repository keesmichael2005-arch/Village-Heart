package dev.villageheart.core.death;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DeathNoticeTest {
	@Test
	void namesTheJobAndTheBlock() {
		assertEquals("Ada the Farmer died at 12, 64, -8", DeathNotice.line("Ada", "Farmer", 12, 64, -8));
	}
}
