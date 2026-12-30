package dev.villageheart.client.talk;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.talk.PackFetch;
import java.net.URI;
import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/**
 * Fresh Animations, by FreshLX (#162): with that resource pack a villager has a mouth and a brow to talk with. It is not ours to ship, so on
 * the first start this fetches it from its creator's page in the background ({@link PackFetch}), switches it on and says so once. Switched on
 * once only: a player who turns it off keeps it off. Never in a client test, unless it asks with {@code -Dvillageheart.freshAnimations=true}.
 */
@Environment(EnvType.CLIENT)
public final class FreshAnimations {
	private static final String PAGE = "https://modrinth.com/resourcepack/fresh-animations";
	/** The pack to switch on once the game shows no loading screen, or null. Client thread only. */
	private static String found;

	private FreshAnimations() {}

	static void register() {
		if (TalkSettings.IN_TEST && !Boolean.getBoolean("villageheart.freshAnimations")) return;
		ClientLifecycleEvents.CLIENT_STARTED.register(FreshAnimations::fetch);
		ClientTickEvents.END_CLIENT_TICK.register(FreshAnimations::tick);
	}

	private static void fetch(Minecraft mc) {
		var config = TalkSettings.get();
		if (!config.freshAnimations() || config.packSwitchedOn()) return;
		Path packs = mc.getResourcePackDirectory();
		Thread t = new Thread(() -> {
			PackFetch.Result r = PackFetch.run(config, packs, PackFetch.URL, PackFetch.SHA512, PackFetch.FILE);
			if (r.state() == PackFetch.State.FAILED) VillageHeart.LOG.warn("[talk] Fresh Animations is not downloaded, the next start tries again: {}", r.problem());
			if (r.pack() != null) mc.execute(() -> found = r.pack());
		}, "Village Heart pack download");
		t.setDaemon(true);
		t.start();
	}

	private static void tick(Minecraft mc) {
		if (mc.getOverlay() != null) return;
		if (found != null) {
			switchOn(mc, found);
			found = null;
		}
		var config = TalkSettings.get();
		if (config.packSwitchedOn() && !config.packTold() && mc.player != null) {
			mc.player.displayClientMessage(Component.translatable("message.villageheart.fresh_animations", Component.literal(PAGE)
					.withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(URI.create(PAGE))))), false);
			TalkSettings.set(config.withPackTold());
		}
	}

	private static void switchOn(Minecraft mc, String pack) {
		var repo = mc.getResourcePackRepository();
		repo.reload();
		String id = "file/" + pack;
		if (repo.getSelectedIds().contains(id)) {
			TalkSettings.set(TalkSettings.get().withPackSwitchedOn().withPackTold()); // the player's own doing: nothing to say
			return;
		}
		if (!repo.addPack(id)) {
			VillageHeart.LOG.warn("[talk] the resource pack {} cannot be switched on", pack);
			return;
		}
		TalkSettings.set(TalkSettings.get().withPackSwitchedOn());
		mc.options.updateResourcePacks(repo); // saves the choice and reloads
	}
}
