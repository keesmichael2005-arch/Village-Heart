package dev.villageheart.core.talk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The client's own settings file (#162, plan step 6): what is missing, broken or from another version loads as the defaults. */
class TalkConfigTest {
	@TempDir Path dir;

	private TalkConfig load(String text) throws Exception {
		Path f = dir.resolve("villageheart-client.json");
		Files.writeString(f, text);
		return TalkConfig.load(f);
	}

	@Test
	void aMissingFileIsTheDefaults() {
		TalkConfig c = TalkConfig.load(dir.resolve("none.json"));
		assertEquals(TalkConfig.DEFAULT, c);
		assertEquals(TalkLevel.NORMAL, c.talk());
		assertTrue(c.freshAnimations());
		assertFalse(c.packSwitchedOn());
		assertFalse(c.packTold());
	}

	@Test
	void aBrokenFileIsTheDefaults() throws Exception {
		for (String s : new String[] {"", "{", "not json", "[]", "null", "7", "{\"villagersTalk\":"}) assertEquals(TalkConfig.DEFAULT, load(s), s);
	}

	@Test
	void aBrokenValueIsItsDefaultAndTheRestIsKept() throws Exception {
		TalkConfig c = load("{\"villagersTalk\":\"shouting\",\"freshAnimations\":false,\"freshAnimationsSwitchedOn\":\"yes\"}");
		assertEquals(new TalkConfig(TalkLevel.NORMAL, false, false, false), c);
		assertEquals(new TalkConfig(TalkLevel.LOTS, true, false, false), load("{\"villagersTalk\":\"lots\",\"freshAnimations\":3}"));
	}

	@Test
	void anOldFileWithFewerOrOtherKeysLoads() throws Exception {
		assertEquals(TalkConfig.DEFAULT, load("{}"));
		assertEquals(TalkConfig.DEFAULT.withTalk(TalkLevel.QUIET), load("{\"villagersTalk\":\"quiet\",\"somethingElse\":[1,2]}"));
	}

	@Test
	void whatIsSavedIsWhatLoads() throws Exception {
		Path f = dir.resolve("config/villageheart-client.json"); // its folder is made
		for (TalkLevel l : TalkLevel.values()) for (int i = 0; i < 8; i++) {
			TalkConfig c = new TalkConfig(l, (i & 1) != 0, (i & 2) != 0, (i & 4) != 0);
			c.save(f);
			assertEquals(c, TalkConfig.load(f));
		}
		try (var files = Files.list(f.getParent())) {
			assertEquals(1, files.count(), "nothing left beside it");
		}
	}
}
