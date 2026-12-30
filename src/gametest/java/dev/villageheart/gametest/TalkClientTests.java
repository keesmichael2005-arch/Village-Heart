package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.client.talk.ClientTalk;
import dev.villageheart.client.talk.TalkMoves;
import dev.villageheart.client.talk.TalkSettings;
import dev.villageheart.client.talk.VoicesScreen;
import dev.villageheart.core.talk.Situation;
import dev.villageheart.core.talk.TalkLevel;
import dev.villageheart.core.talk.Voice;
import dev.villageheart.core.talk.VoiceLine;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.talk.TalkPayload;
import dev.villageheart.talk.Talks;
import dev.villageheart.talk.VoiceBook;
import dev.villageheart.world.VillageClaims;
import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 4 for talking villagers (#162): one villager says a recorded line beside a silent one, its head and arms moved by its voice on
 * Minecraft's own model ({@code villager_talk}), and the Villager voices setting, opened from the Heart book ({@code voices_settings}). Run
 * alone with {@code -Dvillageheart.l4.only=talk}. The Fresh Animations pack is never fetched here.
 */
final class TalkClientTests {
	private TalkClientTests() {}

	private static int yard(TestServerContext srv, String mode) {
		int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
		for (String c : new String[] {"time set 6000", "gamerule advance_time false", "weather clear", "difficulty peaceful", "gamemode " + mode + " @a",
				"clear @a", "effect give @a minecraft:night_vision infinite 0 true",
				"fill -12 " + (y - 1) + " -12 12 " + (y - 1) + " 12 minecraft:grass_block", "fill -12 " + y + " -12 12 " + (y + 8) + " 12 minecraft:air",
				"kill @e[type=!player]"}) srv.runCommand(c);
		return y;
	}

	/** The tick of the line where its voice is loudest, counted with the tick after it: a screenshot moves the game on by one. */
	private static int loudest(VoiceLine l) {
		int best = 0;
		for (int i = 0; i + 1 < l.ticks(); i++) if (l.loudness(i) + l.loudness(i + 1) > l.loudness(best) + l.loudness(best + 1)) best = i;
		return best;
	}

	/**
	 * Two villagers side by side face the camera. The left one is sent a line (as the server sends it) and is photographed where its voice is
	 * loudest: its head was nodded, the silent one's never. When the line is over it is still again.
	 */
	static void talking(ClientGameTestContext context) {
		UUID talker = new UUID(0L, 1L), silent = new UUID(0L, 2L);
		VoiceLine line = VoiceBook.lines().pool(Situation.PASS, Voice.of(talker)).stream()
				.max(Comparator.comparingDouble(l -> l.loudness(loudest(l)) + l.loudness(loudest(l) + 1)))
				.orElseThrow(() -> new AssertionError("no recorded passing line in the voice of the villager"));
		int peak = loudest(line);
		boolean hideGui = context.computeOnClient(mc -> mc.options.hideGui);
		int fov = context.computeOnClient(mc -> mc.options.fov().get());
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = yard(srv, "creative");
			for (String c : new String[] {
					"summon minecraft:villager -0.75 " + y + " 0.0 {NoAI:1b,UUID:[I;0,0,0,1],Rotation:[0f,0f],VillagerData:{profession:\"minecraft:farmer\",level:2,type:\"minecraft:plains\"}}",
					"summon minecraft:villager 0.75 " + y + " 0.0 {NoAI:1b,UUID:[I;0,0,0,2],Rotation:[0f,0f],VillagerData:{profession:\"minecraft:farmer\",level:2,type:\"minecraft:plains\"}}",
					"tp @a 0.0 " + y + " 3.3 180 4"}) srv.runCommand(c);
			context.runOnClient(mc -> {
				TalkSettings.choose(TalkLevel.NORMAL);
				TalkMoves.record = true;
				mc.options.hideGui = true;
				mc.options.fov().set(48);
			});
			context.waitTicks(30);
			sp.getClientWorld().waitForChunksRender();
			srv.computeOnServer(server -> {
				var level = server.overworld();
				HeartNetwork.send(server.getPlayerList().getPlayers().get(0), new TalkPayload(level.getEntity(talker).getId(), line.id()));
				return null;
			});
			long said = -1;
			for (int i = 0; i < line.ticks() + 40 && said < peak; i++) {
				said = context.computeOnClient(mc -> ClientTalk.said(talker));
				if (said < peak) context.waitTicks(1);
			}
			if (said < peak) throw new AssertionError("the client never got to tick " + peak + " of " + line.id() + ": " + said);
			context.takeScreenshot("villager_talk");
			float nod = context.computeOnClient(mc -> TalkMoves.nodded(talker)), other = context.computeOnClient(mc -> TalkMoves.nodded(silent));
			if (nod < 0.08F) throw new AssertionError("the talking villager's head was nodded by " + nod + " at the loudest of " + line.id());
			if (other != 0) throw new AssertionError("the silent villager's head was nodded by " + other);
			context.waitTicks(line.ticks() + 5);
			float left = context.computeOnClient(mc -> ClientTalk.loudness(talker));
			if (left != 0 || context.computeOnClient(mc -> ClientTalk.line(talker) != null)) throw new AssertionError("still talking after its line: " + left);
		} finally {
			context.runOnClient(mc -> {
				TalkMoves.record = false;
				TalkSettings.choose(TalkLevel.OFF);
				mc.options.hideGui = hideGui;
				mc.options.fov().set(fov);
			});
		}
	}

	/** The Heart book's Villager voices button opens the setting; Lots is chosen with a click, the server hears of it, Done is the book again. */
	static void settings(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = yard(srv, "survival");
			srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
			srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
			context.waitTicks(10);
			String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, y, 0),
					server.getPlayerList().getPlayers().get(0)).name());
			if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
			float pitch = (float) -Math.toDegrees(Math.atan2(0.5 - 1.62, 3.0));
			srv.runCommand("tp @a -1.5 " + y + " 3.5 180 " + pitch);
			context.waitTicks(10);
			sp.getClientWorld().waitForChunksRender();
			HeartScreen.recordLayout = true;
			context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitForScreen(HeartScreen.class);
			context.waitTicks(5);
			HeartScreenClientTests.assertClean(context, "the Village page with the Villager voices button");
			int[] button = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).voicesButtonCentre());
			if (button == null) throw new AssertionError("no Villager voices button on the Village page");
			HeartScreenClientTests.clickAt(context, button);
			context.waitForScreen(VoicesScreen.class);
			context.waitTicks(3);
			HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> ((VoicesScreen) mc.screen).choiceCentre(TalkLevel.LOTS)));
			context.waitTicks(5);
			TalkLevel here = context.computeOnClient(mc -> TalkSettings.get().talk());
			TalkLevel there = srv.computeOnServer(server -> Talks.level(server.getPlayerList().getPlayers().get(0)));
			if (here != TalkLevel.LOTS || there != TalkLevel.LOTS) throw new AssertionError("Lots was chosen: the client has " + here + ", the server " + there);
			context.takeScreenshot("voices_settings");
			context.runOnClient(mc -> mc.screen.onClose());
			context.waitForScreen(HeartScreen.class);
			context.waitTicks(3);
			HeartScreenClientTests.assertClean(context, "the Village page after the setting");
			context.setScreen(() -> null);
			context.waitTicks(5);
		} finally {
			HeartScreen.recordLayout = false;
			context.runOnClient(mc -> TalkSettings.choose(TalkLevel.OFF));
		}
	}
}
