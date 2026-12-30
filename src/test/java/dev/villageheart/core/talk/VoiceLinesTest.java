package dev.villageheart.core.talk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.sim.Json;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The recorded lines that ship (#162): the table, its clips and {@code sounds.json} belong together. */
class VoiceLinesTest {
	private static final Path ASSETS = Path.of(System.getProperty("villageheart.resourcesDir", "src/main/resources"), "assets/villageheart");

	private static VoiceLines table() throws Exception { return VoiceLines.parse(Files.readString(ASSETS.resolve("voice_lines.json"))); }

	@Test
	void everyLineHasItsClipAndALoudnessAsLongAsItsSeconds() throws Exception {
		VoiceLines t = table();
		assertEquals(85, t.all().size(), "the recorded lines");
		for (VoiceLine l : t.all()) {
			Path ogg = ASSETS.resolve("sounds/voice/" + l.id() + ".ogg");
			assertTrue(Files.isRegularFile(ogg), "no clip " + ogg);
			assertFalse(l.text().isBlank(), l.id());
			assertTrue(Math.abs(l.ticks() - l.seconds() * 20) <= 1.01, l.id() + ": " + l.ticks() + " ticks of loudness for " + l.seconds() + " s");
			Clip c = clip(ogg);
			assertEquals(1, c.channels(), l.id() + " must be mono: Minecraft plays a stereo clip at full volume everywhere");
			assertEquals(l.seconds(), c.seconds(), 0.06, l.id() + ": the clip's own length");
		}
	}

	@Test
	void noClipIsLeftOver() throws Exception {
		Set<String> ids = table().all().stream().map(VoiceLine::id).collect(Collectors.toSet());
		try (Stream<Path> files = Files.list(ASSETS.resolve("sounds/voice"))) {
			for (Path p : files.toList()) assertTrue(ids.contains(p.getFileName().toString().replaceFirst("\\.ogg$", "")), "no line for " + p);
		}
	}

	@Test
	void everySituationHasBothVoices() throws Exception {
		VoiceLines t = table();
		for (Situation s : Situation.values()) for (Voice v : Voice.values()) {
			assertTrue(t.pool(s, v).size() >= 2, s + " " + v + ": " + t.pool(s, v).size() + " lines");
		}
	}

	@Test
	void everyPairOfVoicesHasAConversation() throws Exception {
		VoiceLines t = table();
		assertEquals(8, t.conversations().size());
		for (Voice a : Voice.values()) for (Voice b : Voice.values()) {
			assertTrue(new TalkMemory().pickChat(new java.util.UUID(1, 1), t.conversations(), a, b, 0.5).isPresent(), a + " and " + b);
		}
		for (Conversation c : t.conversations()) {
			assertTrue(c.parts().size() >= 2, "conversation " + c.number());
			for (int i = 0; i < c.parts().size(); i++) assertEquals(i + 1, c.parts().get(i).part(), "conversation " + c.number());
		}
	}

	/** {@code sounds.json}: one event a line, not streamed (the mouth must start with the voice), its subtitle the words. */
	@Test
	@SuppressWarnings("unchecked")
	void soundsJsonHasEveryLine() throws Exception {
		Map<String, Object> sounds = (Map<String, Object>) Json.parse(Files.readString(ASSETS.resolve("sounds.json")));
		Set<String> events = new HashSet<>();
		for (VoiceLine l : table().all()) {
			Map<String, Object> e = (Map<String, Object>) sounds.get(l.soundEvent());
			assertTrue(e != null, "sounds.json has no " + l.soundEvent());
			events.add(l.soundEvent());
			assertEquals(l.text(), e.get("subtitle"), l.id());
			Map<String, Object> clip = (Map<String, Object>) ((List<Object>) e.get("sounds")).get(0);
			assertEquals("villageheart:voice/" + l.id(), clip.get("name"));
			assertEquals(false, clip.get("stream"));
		}
		assertEquals(events, sounds.keySet());
	}

	private record Clip(int channels, double seconds) {}

	/** Channels and length of an Ogg Vorbis file: the identification header of its first page, the last page's sample count. */
	private static Clip clip(Path p) throws Exception {
		byte[] b = Files.readAllBytes(p);
		ByteBuffer buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
		int head = new String(b, 0, Math.min(b.length, 200), StandardCharsets.ISO_8859_1).indexOf("\u0001vorbis");
		assertTrue(head > 0, "not Ogg Vorbis: " + p);
		int channels = b[head + 11], rate = buf.getInt(head + 12);
		long samples = 0;
		for (int i = 0; i + 27 < b.length; i++) {
			if (b[i] == 'O' && b[i + 1] == 'g' && b[i + 2] == 'g' && b[i + 3] == 'S') samples = Math.max(samples, buf.getLong(i + 6));
		}
		return new Clip(channels, samples / (double) rate);
	}
}
