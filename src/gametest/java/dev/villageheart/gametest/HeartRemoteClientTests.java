package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.Rank;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.heart.HeartMenu;
import dev.villageheart.world.VillageClaims;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 4: the Heart key (heart-key). A village is claimed at the origin, the player stands 200 blocks away, presses J (a real key
 * press) and the Overview of the Heart screen opens. Escape closes it on both sides.
 */
final class HeartRemoteClientTests {
	private HeartRemoteClientTests() {}

	static void heartFromAfar(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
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
					VillageClaims.data(server).update(v -> v.withTreasury(12));
					return 0;
				});

				// 200 blocks east, on the ground (the chunk is generated on the server thread first)
				int far = 200;
				int fyFar = srv.computeOnServer(server -> {
					server.overworld().getChunk(far >> 4, 0);
					return server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, far, 0);
				});
				srv.runCommand("tp @a " + far + ".5 " + fyFar + " 0.5 90 0");
				context.waitTicks(20);
				sp.getClientWorld().waitForChunksRender();
				double dist = context.computeOnClient(mc -> Math.sqrt(mc.player.distanceToSqr(-1.5, fy, 0.5)));
				if (dist < 190) throw new AssertionError("the player should be about 200 blocks from the Heart, is " + dist);
				boolean noScreen = context.computeOnClient(mc -> mc.screen == null);
				if (!noScreen) throw new AssertionError("precondition: no screen open before J");
				context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));

				context.getInput().pressKey(GLFW.GLFW_KEY_J);
				context.waitForScreen(HeartScreen.class);
				context.waitTicks(5);

				int tab = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).currentTab());
				if (tab != 0) throw new AssertionError("J should open the Overview, opened tab " + tab);
				HeartSnapshot s = HeartScreenClientTests.snapshot(context);
				if (s.viewerRank() != Rank.OWNER) throw new AssertionError("the owner's screen, got " + s.viewerRank());
				if (s.overview().treasury() != 12) throw new AssertionError("the Overview shows the treasury: " + s.overview());
				BlockPos heart = context.computeOnClient(mc -> ((HeartMenu) mc.player.containerMenu).heartPos());
				if (!heart.equals(new BlockPos(-2, y, 0))) throw new AssertionError("the menu names the Heart's position, got " + heart);
				HeartScreenClientTests.assertClean(context, "overview from afar");
				HeartScreenClientTests.bookShot(context, "heart_opened_from_afar");

				// it stays open far away, and Escape closes it on the server too
				context.waitTicks(10);
				boolean stillOpen = srv.computeOnServer(server -> server.getPlayerList().getPlayers().get(0).containerMenu instanceof HeartMenu);
				if (!stillOpen) throw new AssertionError("the server closed the Heart menu although the village is unchanged");
				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(5);
				boolean closed = srv.computeOnServer(server -> {
					var p = server.getPlayerList().getPlayers().get(0);
					return p.containerMenu == p.inventoryMenu;
				});
				if (!closed) throw new AssertionError("the server still has the Heart menu open after Escape");
				context.waitTicks(2);
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}
}
