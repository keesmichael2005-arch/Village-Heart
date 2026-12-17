package dev.villageheart.gametest;

import dev.villageheart.core.heart.VillagerNames;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/** #111, layer 4: an unhired farmer's trade window opened by a real right-click reads {@code <name> · Farmer}. */
final class TradeWindowClientTests {
	private TradeWindowClientTests() {}

	private static final UUID FARMER = new UUID(0, 111);

	static void tradeWindowName(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode survival @a");
			srv.runCommand("summon minecraft:villager 0.5 " + y + " 2.5 {NoAI:1b,PersistenceRequired:1b,Xp:1,Rotation:[180f,0f],"
					+ "VillagerData:{profession:\"minecraft:farmer\",level:1,type:\"minecraft:plains\"},UUID:" + HeartScreenClientTests.uuid(FARMER) + "}");
			context.waitTicks(10);
			srv.runCommand("tp @a 0.5 " + y + " 4.5 180 10");
			context.waitTicks(15);
			sp.getClientWorld().waitForChunksRender();
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitForScreen(MerchantScreen.class);
			context.waitTicks(5);
			String expected = VillagerNames.of(FARMER) + VillagerNames.TRADE_SEPARATOR + "Farmer";
			String title = context.computeOnClient(mc -> mc.screen.getTitle().getString());
			if (!expected.equals(title)) throw new AssertionError("the trade window title should be '" + expected + "', was '" + title + "'");
			context.takeScreenshot("trade_window_name");
			context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			context.waitTicks(5);
			srv.runCommand("kill @e[type=minecraft:villager]");
			context.waitTicks(10);
		}
	}
}
