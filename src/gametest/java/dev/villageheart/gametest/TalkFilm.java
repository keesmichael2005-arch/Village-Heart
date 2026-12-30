package dev.villageheart.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import dev.villageheart.client.talk.ClientTalk;
import dev.villageheart.client.talk.TalkSettings;
import dev.villageheart.core.talk.TalkLevel;
import dev.villageheart.core.talk.Voice;
import dev.villageheart.core.talk.VoiceLine;
import dev.villageheart.talk.Talks;
import dev.villageheart.world.VillageClaims;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;

/** Probe (#162, never merged): films the finished mod in real time, one frame a tick, while the workflow records the game's sound. */
final class TalkFilm {
	private TalkFilm() {}

	/** tick, x, z, look x, look z: the player's walk. */
	private static final double[][] WAY = {
			{0, 0, 12, 0, 0}, {30, 0, 12, -0.6, 4}, {62, 0, 7.4, -1.6, 4.6}, {140, 0, 7.4, -1.6, 4.6}, {165, 0, 4.2, 0, -3}, {190, 0, 0.3, 0, -3},
			{375, 0, 0.3, 0, -3}, {390, 0, 0.3, 5, 0}, {415, 4.35, 0.03, 5, 0}, {419, 4.35, 0.03, 5, 0}, {432, 2.7, 0.1, 5, 0}, {500, 2.7, 0.1, 5, 0}};

	private static double[] at(int t) {
		int i = 0;
		while (i < WAY.length - 2 && t >= WAY[i + 1][0]) i++;
		double f = Math.min(1, (t - WAY[i][0]) / (WAY[i + 1][0] - WAY[i][0]));
		double[] out = new double[4];
		for (int k = 0; k < 4; k++) out[k] = WAY[i][k + 1] + f * (WAY[i + 1][k + 1] - WAY[i][k + 1]);
		return out;
	}

	private static UUID voiced(Voice voice, int from) {
		for (int n = from; ; n++) if (Voice.of(new UUID(0, n)) == voice) return new UUID(0, n);
	}

	private static String villager(UUID id, double x, int y, double z, String job, float yaw) {
		return "summon minecraft:villager " + x + " " + y + " " + z + " {UUID:[I;0,0,0," + id.getLeastSignificantBits() + "],Xp:10,Rotation:[" + yaw
				+ "f,0f],attributes:[{id:\"minecraft:movement_speed\",base:0.0}],VillagerData:{profession:\"minecraft:" + job + "\",level:2,type:\"minecraft:plains\"}}";
	}

	static void film(ClientGameTestContext context) {
		context.waitFor(mc -> mc.getOverlay() == null && mc.getResourcePackRepository().getSelectedIds().stream().anyMatch(s -> s.contains("FreshAnimations")), 2400);
		System.out.println("[film] packs on: " + context.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds()));
		UUID a = voiced(Voice.MALE, 10), b = voiced(Voice.FEMALE, 40), c = voiced(Voice.MALE, 70), d = voiced(Voice.FEMALE, 100);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			for (String s : new String[] {"time set 5000", "gamerule advance_time false", "weather clear", "difficulty peaceful", "gamemode creative @a", "kill @e[type=!player]",
					"fill -16 " + (y - 1) + " -18 18 " + (y - 1) + " 16 minecraft:grass_block", "fill -16 " + y + " -18 18 " + (y + 9) + " 16 minecraft:air",
					"fill -1 " + (y - 1) + " -3 1 " + (y - 1) + " 14 minecraft:dirt_path", "fill 1 " + (y - 1) + " -1 6 " + (y - 1) + " 1 minecraft:dirt_path",
					"place template minecraft:village/plains/houses/plains_small_house_1 -4 " + (y - 1) + " -13",
					"place template minecraft:village/plains/houses/plains_small_house_3 -12 " + (y - 1) + " 0",
					"place template minecraft:village/plains/houses/plains_small_house_4 8 " + (y - 1) + " -4",
					"fill -16 " + (y - 1) + " -18 18 " + (y - 1) + " 16 minecraft:grass_block replace minecraft:jigsaw",
					"fill -16 " + y + " -18 18 " + (y + 9) + " 16 minecraft:air replace minecraft:jigsaw",
					"setblock -4 " + y + " 9 minecraft:bell", "setblock 4 " + y + " 8 villageheart:village_heart",
					"setblock -3 " + y + " 3 minecraft:composter", "setblock 3 " + y + " -4 minecraft:barrel", "setblock 6 " + y + " -2 minecraft:poppy", "setblock 5 " + y + " 3 minecraft:dandelion",
					"kill @e[type=!player]",
					villager(a, -1.6, y, 4.6, "farmer", 0), villager(b, -0.8, y, -3, "librarian", -70), villager(c, 0.8, y, -3, "mason", 70), villager(d, 5, y, 0, "butcher", 90),
					"tp @a 0 " + y + " 12 180 2"}) srv.runCommand(s);
			context.waitTicks(20);
			sp.getClientWorld().waitForChunksRender();
			context.takeScreenshot("film_pack_message");
			System.out.println("[film] claim " + srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(4, y, 8), server.getPlayerList().getPlayers().get(0)).name()));
			context.runOnClient(mc -> {
				mc.options.hideGui = true;
				mc.options.fov().set(60);
				mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
				mc.getWindow().setWindowed(1280, 720);
			});
			context.waitTicks(20);
			System.out.println("[sound] READY");
			context.waitTicks(100);
			context.runOnClient(mc -> TalkSettings.choose(TalkLevel.NORMAL));
			int n = 500;
			NativeImage[] shots = new NativeImage[n];
			Map<UUID, VoiceLine> last = new HashMap<>();
			System.out.println("[sound] START " + System.currentTimeMillis());
			long start = System.nanoTime();
			for (int t = 0; t < n; t++) {
				int now = t;
				if (t == 200) System.out.println("[film] conversation of " + srv.computeOnServer(server -> {
					var level = server.overworld();
					return Talks.converse((Villager) level.getEntity(b), (Villager) level.getEntity(c), level.getGameTime());
				}) + " ticks");
				// what a greeting does: the two face each other
				if (t >= 190 && t < 380 && t % 5 == 0) srv.runOnServer(server -> {
					Villager vb = (Villager) server.overworld().getEntity(b), vc = (Villager) server.overworld().getEntity(c);
					vb.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(vc, true));
					vc.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(vb, true));
				});
				context.waitTicks(1);
				context.runOnClient(mc -> {
					Screenshot.takeScreenshot(mc.getMainRenderTarget(), img -> shots[now] = img);
					for (UUID id : new UUID[] {a, b, c, d}) {
						VoiceLine l = ClientTalk.line(id);
						if (l != null && last.get(id) != l) System.out.println("[film] " + now / 20F + " s: " + l.id());
						last.put(id, l);
					}
					double[] w = at(now + 1);
					mc.player.setPos(w[0], y, w[1]);
					mc.player.setDeltaMovement(0, 0, 0);
					double dx = w[2] - w[0], dz = w[3] - w[1];
					mc.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
					mc.player.setXRot((float) Math.toDegrees(Math.atan2(0.12, Math.hypot(dx, dz))) + 2);
				});
				long wait = 50_000_000L * (t + 1) - (System.nanoTime() - start);
				if (wait > 0) java.util.concurrent.locks.LockSupport.parkNanos(wait);
			}
			System.out.println("[sound] " + n + " ticks took " + (System.nanoTime() - start) / 1_000_000 + " ms, fps " + context.computeOnClient(mc -> mc.getFps()));
			context.waitTicks(5);
			try {
				Files.createDirectories(Path.of("/tmp/shots"));
				java.util.stream.IntStream.range(0, n).parallel().forEach(t -> {
					if (shots[t] == null) throw new AssertionError("no frame " + t);
					try {
						shots[t].writeToFile(Path.of(String.format("/tmp/shots/%03d.png", t)));
					} catch (java.io.IOException e) {
						throw new AssertionError(e);
					}
					shots[t].close();
				});
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
		}
	}
}
