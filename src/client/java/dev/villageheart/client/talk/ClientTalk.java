package dev.villageheart.client.talk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.talk.TalkLevel;
import dev.villageheart.core.talk.VoiceLine;
import dev.villageheart.talk.TalkPayload;
import dev.villageheart.talk.VoiceBook;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Villagers talking, on the client (#162): the server names the villager and the line, this plays the recording from the villager
 * (Minecraft's Voice/Speech volume) and tells {@link TalkMoves} how loud its voice is at every moment, so that it moves to it.
 */
@Environment(EnvType.CLIENT)
public final class ClientTalk {
	private record Speaking(VoiceLine line, long from, EntityBoundSoundInstance sound) {}

	private static final Map<UUID, Speaking> SPEAKING = new HashMap<>();
	/** Game ticks this client has run, standing still while the game is paused (as the sounds do). */
	private static long ticks;

	private ClientTalk() {}

	public static void register() {
		TalkSettings.register();
		FreshAnimations.register();
		ClientPlayNetworking.registerGlobalReceiver(TalkPayload.TYPE, (payload, ctx) -> say(ctx.client(), payload));
		ClientTickEvents.END_CLIENT_TICK.register(ClientTalk::tick);
		if (FabricLoader.getInstance().isModLoaded("entity_model_features")) EmfTalk.register();
	}

	private static void say(Minecraft mc, TalkPayload payload) {
		if (mc.level == null || TalkSettings.get().talk() == TalkLevel.OFF) return;
		Entity e = mc.level.getEntity(payload.villager());
		VoiceLine line = VoiceBook.lines().byId(payload.line()).orElse(null);
		if (!(e instanceof Villager v) || line == null) return;
		stop(mc, v.getUUID());
		SoundEvent event = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, line.soundEvent()));
		var sound = new EntityBoundSoundInstance(event, SoundSource.VOICE, 1.0F, 1.0F, v, 0L);
		mc.getSoundManager().play(sound);
		SPEAKING.put(v.getUUID(), new Speaking(line, ticks, sound));
	}

	private static void tick(Minecraft mc) {
		if (mc.isPaused()) return;
		ticks++;
		if (SPEAKING.isEmpty()) return;
		if (mc.level == null) SPEAKING.clear();
		else SPEAKING.values().removeIf(s -> ticks - s.from() > s.line().ticks());
	}

	private static void stop(Minecraft mc, UUID villager) {
		Speaking s = SPEAKING.remove(villager);
		if (s != null) mc.getSoundManager().stop(s.sound());
	}

	/** Turned off: whoever is talking falls silent. */
	static void stopAll(Minecraft mc) {
		for (Speaking s : SPEAKING.values()) mc.getSoundManager().stop(s.sound());
		SPEAKING.clear();
	}

	/** The line the villager is saying, or null (client tests read it). */
	public static VoiceLine line(UUID villager) {
		Speaking s = SPEAKING.get(villager);
		return s == null ? null : s.line();
	}

	/** Game ticks since the villager began its line; -1 when it says nothing (client tests time a shot by it). */
	public static long said(UUID villager) {
		Speaking s = SPEAKING.get(villager);
		return s == null ? -1 : ticks - s.from();
	}

	/** How loud the villager's voice is in this frame, 0 to 1; 0 when it says nothing. */
	public static float loudness(UUID villager) {
		Speaking s = SPEAKING.get(villager);
		return s == null ? 0 : s.line().loudness(ticks - s.from() + partial());
	}

	/** The seconds this client has run, to the frame: the swaying of a talking head. */
	static float seconds() { return (ticks % 72_000 + partial()) / 20F; }

	private static float partial() { return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false); }
}
