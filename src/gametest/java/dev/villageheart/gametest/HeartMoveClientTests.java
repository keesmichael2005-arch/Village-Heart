package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.item.ModItems;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 4 for moving the Heart (#146): the Overview's Move the Heart button with its tooltip ({@code heart_move_button}), a real click
 * that packs the Heart, and the Packed Village Heart's tooltip in the inventory ({@code packed_heart_tooltip}). Run alone with
 * {@code -Dvillageheart.l4.only=heart-move}.
 */
final class HeartMoveClientTests {
	private HeartMoveClientTests() {}

	static void heartMove(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode survival @a");
			srv.runCommand("clear @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			HeartScreen.recordLayout = true;
			try {
				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				final int fy = y;
				String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0),
						server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
				srv.computeOnServer(server -> {
					VillageClaims.depositTreasury(server, 12);
					return null;
				});
				// stand 3 blocks south of the Heart, looking at it
				double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
				float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
				srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
				context.waitTicks(10);
				sp.getClientWorld().waitForChunksRender();
				context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				context.waitTicks(5);
				int[] button = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).moveHeartButtonCentre());
				if (button == null) throw new AssertionError("no Move the Heart button on the Overview");
				boolean active = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).moveHeartActive());
				if (!active) throw new AssertionError("the Owner's Move the Heart button is greyed out");
				// hover it: the tooltip says what Move does
				int[] px = context.computeOnClient(mc -> {
					var w = mc.getWindow();
					return new int[] {button[0] * w.getScreenWidth() / w.getGuiScaledWidth(), button[1] * w.getScreenHeight() / w.getGuiScaledHeight()};
				});
				context.getInput().setCursorPos(px[0], px[1]);
				context.waitTicks(5);
				context.takeScreenshot("heart_move_button");
				HeartScreenClientTests.assertClean(context, "the Overview with the Move the Heart button");

				HeartScreenClientTests.clickAt(context, button);
				boolean packed = false;
				for (int i = 0; i < 100 && !packed; i++) {
					context.waitTicks(1);
					packed = srv.computeOnServer(server -> VillageClaims.current(server).map(v -> v.packed()).orElse(false));
				}
				if (!packed) throw new AssertionError("the click did not pack the Heart");
				boolean closed = false;
				for (int i = 0; i < 40 && !closed; i++) {
					context.waitTicks(1);
					closed = context.computeOnClient(mc -> !(mc.screen instanceof HeartScreen));
				}
				if (!closed) throw new AssertionError("the Heart screen stayed open after the Heart was packed");
				boolean gone = srv.computeOnServer(server -> !server.overworld().getBlockState(new BlockPos(-2, fy, 0)).is(dev.villageheart.block.ModBlocks.VILLAGE_HEART));
				if (!gone) throw new AssertionError("the Heart block still stands");

				// the inventory, the cursor on the Packed Heart: its tooltip
				context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
				context.waitForScreen(InventoryScreen.class);
				context.waitTicks(5);
				int[] slot = context.computeOnClient(mc -> {
					var screen = (AbstractContainerScreen<?>) mc.screen;
					for (Slot s : screen.getMenu().slots) {
						if (!s.getItem().is(ModItems.PACKED_VILLAGE_HEART)) continue;
						int left = (screen.width - 176) / 2, top = (screen.height - 166) / 2;
						return new int[] {left + s.x + 8, top + s.y + 8};
					}
					return null;
				});
				if (slot == null) throw new AssertionError("the client's inventory has no Packed Village Heart");
				List<String> lines = context.computeOnClient(mc -> {
					// by item only: findSlotMatchingItem also compares components, and the Packed Heart carries its token
					var inv = mc.player.getInventory();
					var stack = net.minecraft.world.item.ItemStack.EMPTY;
					for (int i = 0; i < inv.getContainerSize() && stack.isEmpty(); i++) {
						if (inv.getItem(i).is(ModItems.PACKED_VILLAGE_HEART)) stack = inv.getItem(i);
					}
					if (stack.isEmpty()) throw new AssertionError("the client's inventory has no Packed Village Heart");
					return stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL).stream().map(c -> c.getString()).toList();
				});
				String owner = context.computeOnClient(mc -> mc.player.getGameProfile().name());
				if (!lines.get(0).equals("Packed Village Heart") || !lines.contains("Village of " + owner) || !lines.contains("From -2 " + y + " 0")) {
					throw new AssertionError("the Packed Heart's tooltip is " + lines);
				}
				int[] slotPx = context.computeOnClient(mc -> {
					var w = mc.getWindow();
					return new int[] {slot[0] * w.getScreenWidth() / w.getGuiScaledWidth(), slot[1] * w.getScreenHeight() / w.getGuiScaledHeight()};
				});
				context.getInput().setCursorPos(slotPx[0], slotPx[1]);
				context.runOnClient(mc -> mc.getToastManager().clear());
				context.waitTicks(5);
				context.takeScreenshot("packed_heart_tooltip");
				context.setScreen(() -> null);

				// leave the village as it was: the Heart goes home
				srv.runCommand("villageheart heart home");
				context.waitTicks(5);
				boolean home = srv.computeOnServer(server -> VillageClaims.current(server).map(v -> !v.packed()).orElse(false));
				if (!home) throw new AssertionError("the Heart did not go home");
				srv.runCommand("gamerule advance_time true");
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}
}
