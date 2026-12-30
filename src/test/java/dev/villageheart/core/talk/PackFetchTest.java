package dev.villageheart.core.talk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The download of the animation pack (#162, plan step 5), always from a file on this machine: a test never uses the network. */
class PackFetchTest {
	private static final String NAME = "FreshAnimations_v1.zip";
	@TempDir Path dir;
	private Path packs;
	private URI url;
	private byte[] bytes;
	private String hash;

	@BeforeEach
	void setUp() throws Exception {
		packs = dir.resolve("resourcepacks");
		bytes = new byte[300_000];
		new java.util.Random(162).nextBytes(bytes);
		Path source = dir.resolve("source.zip");
		Files.write(source, bytes);
		url = source.toUri();
		hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(bytes));
	}

	private PackFetch.Result run(TalkConfig config, URI from, String sha512) { return PackFetch.run(config, packs, from, sha512, NAME); }

	private List<String> files() throws Exception {
		if (!Files.exists(packs)) return List.of();
		try (var s = Files.list(packs)) {
			return s.map(p -> p.getFileName().toString()).sorted().toList();
		}
	}

	@Test
	void aGoodDownloadIsKept() throws Exception {
		PackFetch.Result r = run(TalkConfig.DEFAULT, url, hash);
		assertEquals(PackFetch.State.DOWNLOADED, r.state(), r.problem());
		assertEquals(NAME, r.pack());
		assertEquals(List.of(NAME), files());
		assertArrayEquals(bytes, Files.readAllBytes(packs.resolve(NAME)));
	}

	@Test
	void aWrongHashLeavesNothingBehind() throws Exception {
		PackFetch.Result r = run(TalkConfig.DEFAULT, url, "0".repeat(128));
		assertEquals(PackFetch.State.FAILED, r.state());
		assertTrue(r.problem().contains("SHA-512"), r.problem());
		assertEquals(List.of(), files());
	}

	@Test
	void aFailedDownloadLeavesNothingBehindAndTheNextStartTriesAgain() throws Exception {
		PackFetch.Result r = run(TalkConfig.DEFAULT, dir.resolve("gone.zip").toUri(), hash);
		assertEquals(PackFetch.State.FAILED, r.state());
		assertFalse(r.problem().isBlank());
		assertEquals(List.of(), files());
		assertEquals(PackFetch.State.DOWNLOADED, run(TalkConfig.DEFAULT, url, hash).state());
	}

	@Test
	void aPackThePlayerHasIsUsedAndNothingIsDownloaded() throws Exception {
		for (String own : new String[] {"FreshAnimations_v1.9.2.zip", "Fresh Animations 1.10.zip", "fresh-animations.zip", "§lFreshAnimations_v1.11.zip"}) {
			Path p = packs.resolve(own);
			Files.createDirectories(packs);
			Files.write(p, new byte[] {1});
			PackFetch.Result r = run(TalkConfig.DEFAULT, dir.resolve("gone.zip").toUri(), hash);
			assertEquals(PackFetch.State.THERE, r.state(), own);
			assertEquals(own, r.pack());
			assertEquals(List.of(own), files());
			Files.delete(p);
		}
		Path folder = packs.resolve("FreshAnimations");
		Files.createDirectories(folder);
		assertEquals("FreshAnimations", run(TalkConfig.DEFAULT, url, hash).pack(), "an unpacked one");
	}

	@Test
	void addOnsAndOtherPacksAreNotThePack() throws Exception {
		Files.createDirectories(packs);
		Files.write(packs.resolve("Faithful 32x.zip"), new byte[] {1});
		Files.write(packs.resolve("FreshAnimations_v1.zip.part"), new byte[] {1}); // a download cut off by a crash
		Files.write(packs.resolve("FA+Player-v1.0.zip"), new byte[] {1});
		Files.write(packs.resolve("FreshAnimations_Extensions_v1.zip"), new byte[] {1});
		Files.write(packs.resolve("FreshAnimations notes.txt"), new byte[] {1});
		assertEquals(PackFetch.State.DOWNLOADED, run(TalkConfig.DEFAULT, url, hash).state());
		assertTrue(files().contains(NAME));
		assertFalse(files().contains(NAME + ".part"));
	}

	@Test
	void switchedOnOnceIsNeverDoneAgain() throws Exception {
		// the player turned the pack off, or threw it away, after the mod had switched it on
		assertEquals(PackFetch.State.OFF, run(TalkConfig.DEFAULT.withPackSwitchedOn(), url, hash).state());
		assertEquals(List.of(), files());
	}

	@Test
	void turnedOffInTheSettingsFileNothingIsDownloaded() throws Exception {
		assertEquals(PackFetch.State.OFF, run(new TalkConfig(TalkLevel.NORMAL, false, false, false), url, hash).state());
		assertEquals(List.of(), files());
	}
}
