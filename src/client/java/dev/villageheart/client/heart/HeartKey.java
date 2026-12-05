package dev.villageheart.client.heart;

import com.mojang.blaze3d.platform.InputConstants;
import dev.villageheart.client.ModKeys;
import dev.villageheart.heart.net.OpenHeartPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** J (rebindable): opens the Village Heart screen from anywhere. The server decides what the screen shows, as for a right-click. */
public final class HeartKey {
	private static KeyMapping key;

	private HeartKey() {}

	public static void register() {
		key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.villageheart.open_heart", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J,
				ModKeys.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(HeartKey::tick);
	}

	private static void tick(Minecraft mc) {
		while (key.consumeClick()) {
			if (mc.screen == null && mc.player != null && mc.getConnection() != null) ClientPlayNetworking.send(OpenHeartPayload.INSTANCE);
		}
	}
}
