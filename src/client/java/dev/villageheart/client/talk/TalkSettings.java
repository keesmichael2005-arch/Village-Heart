package dev.villageheart.client.talk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.talk.TalkConfig;
import dev.villageheart.core.talk.TalkLevel;
import dev.villageheart.talk.TalkSettingPayload;
import java.io.IOException;
import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * This player's settings (#162, {@link TalkConfig}): read once, written on every change, and told to the server on joining and on a change.
 * In a client test they start at Off and never touch the file: only a test that asks for it hears villagers talk.
 */
@Environment(EnvType.CLIENT)
public final class TalkSettings {
	static final boolean IN_TEST = System.getProperty("fabric.client.gametest") != null;
	private static TalkConfig config;

	private TalkSettings() {}

	static void register() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> tellServer());
	}

	private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("villageheart-client.json"); }

	public static synchronized TalkConfig get() {
		if (config == null) config = IN_TEST ? TalkConfig.DEFAULT.withTalk(TalkLevel.OFF) : TalkConfig.load(file());
		return config;
	}

	static synchronized void set(TalkConfig c) {
		config = c;
		if (IN_TEST) return;
		try {
			c.save(file());
		} catch (IOException e) {
			VillageHeart.LOG.warn("[talk] the settings are not saved: {}", e.toString());
		}
	}

	/** The player chose how much villagers talk. */
	public static void choose(TalkLevel level) {
		set(get().withTalk(level));
		if (level == TalkLevel.OFF) ClientTalk.stopAll(Minecraft.getInstance());
		tellServer();
	}

	private static void tellServer() {
		if (ClientPlayNetworking.canSend(TalkSettingPayload.TYPE)) ClientPlayNetworking.send(new TalkSettingPayload(get().talk().ordinal()));
	}
}
