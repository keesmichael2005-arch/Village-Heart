package dev.villageheart.talk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.talk.VoiceLines;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** The recorded lines in our jar (#162), read once, the same on the server and the client. Without them nobody talks. */
public final class VoiceBook {
	private static final String FILE = "/assets/villageheart/voice_lines.json";
	private static VoiceLines lines;

	private VoiceBook() {}

	public static synchronized VoiceLines lines() {
		if (lines == null) lines = load();
		return lines;
	}

	/** Tests: another table; null puts the recorded one back. */
	public static synchronized void setForTest(VoiceLines table) { lines = table; }

	private static VoiceLines load() {
		try (InputStream in = VoiceBook.class.getResourceAsStream(FILE)) {
			if (in == null) throw new java.io.FileNotFoundException(FILE);
			return VoiceLines.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		} catch (java.io.IOException | RuntimeException e) {
			VillageHeart.LOG.error("[talk] the voice lines cannot be read: villagers stay silent", e);
			return VoiceLines.EMPTY;
		}
	}
}
