package dev.villageheart.core.talk;

import dev.villageheart.core.sim.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The player's own settings (#162), kept on the client in {@code config/villageheart-client.json}. A missing or broken file, or a key that is
 * missing or makes no sense, is the default.
 *
 * @param talk            how much villagers talk to this player
 * @param freshAnimations whether the mod may fetch the Fresh Animations pack and switch it on
 * @param packSwitchedOn  it did so once: never again, whatever the player does with the pack
 * @param packTold        the player has been told so
 */
public record TalkConfig(TalkLevel talk, boolean freshAnimations, boolean packSwitchedOn, boolean packTold) {
	public static final TalkConfig DEFAULT = new TalkConfig(TalkLevel.NORMAL, true, false, false);

	public TalkConfig withTalk(TalkLevel l) { return new TalkConfig(l, freshAnimations, packSwitchedOn, packTold); }

	public TalkConfig withPackSwitchedOn() { return new TalkConfig(talk, freshAnimations, true, packTold); }

	public TalkConfig withPackTold() { return new TalkConfig(talk, freshAnimations, packSwitchedOn, true); }

	public static TalkConfig load(Path file) {
		try {
			if (!(Json.parse(Files.readString(file)) instanceof Map<?, ?> m)) return DEFAULT;
			return new TalkConfig(TalkLevel.byId(String.valueOf(m.get("villagersTalk"))).orElse(DEFAULT.talk), flag(m, "freshAnimations", DEFAULT.freshAnimations),
					flag(m, "freshAnimationsSwitchedOn", false), flag(m, "freshAnimationsTold", false));
		} catch (IOException | RuntimeException e) {
			return DEFAULT;
		}
	}

	private static boolean flag(Map<?, ?> m, String key, boolean otherwise) { return m.get(key) instanceof Boolean b ? b : otherwise; }

	/** Written beside the file first and then moved over it: a crash leaves the old one whole. */
	public void save(Path file) throws IOException {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("villagersTalk", talk.id());
		m.put("freshAnimations", freshAnimations);
		m.put("freshAnimationsSwitchedOn", packSwitchedOn);
		m.put("freshAnimationsTold", packTold);
		Path dir = file.toAbsolutePath().getParent();
		Files.createDirectories(dir);
		Path part = dir.resolve(file.getFileName() + ".part");
		Files.writeString(part, Json.write(m, true));
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
	}
}
