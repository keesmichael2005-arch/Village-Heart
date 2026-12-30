package dev.villageheart.gametest;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.level.levelgen.Heightmap;
import traben.entity_model_features.EMFAnimationApi;

/** Probe (#162, never merged): films two villagers talking, moved by the loudness of their clips on top of a resource pack's animation. */
final class TalkProbe {
	private static volatile float loudLeft, loudRight, time;
	private static boolean logged;

	private TalkProbe() {}

	private static final class Hook extends EMFAnimationApi.EMFAnimationHook {
		@Override
		public void onAnimationEnd(AnimationContext c, boolean cancelled) {
			try {
				if (c.activeState() == null || c.error() != null) return;
				Map<String, ModelPart> parts = new HashMap<>();
				collect(c.animatingModelRoot(), parts, 0);
				if (!logged) { logged = true; System.out.println("[talk] parts " + parts.keySet()); }
				float l = c.activeState().x() < 0 ? loudLeft : loudRight;
				float s = c.activeState().x() < 0 ? 1 : -1;
				move(parts, l, s);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}
	}

	private static void move(Map<String, ModelPart> p, float l, float s) {
		ModelPart head = p.get("head"), mouth = p.get("mouth"), brow = p.get("brow"), nose = p.get("nose2"), arms = p.get("arms"), body = p.get("body");
		float sway = (float) Math.sin(time * 5.0) * Math.min(1, l * 2);
		if (head != null) { head.xRot -= 0.22F * l; head.zRot += 0.10F * sway * s; head.yRot += 0.12F * sway; head.y -= 0.5F * l; }
		if (mouth != null) { mouth.yScale *= 1 + 2.2F * l; mouth.xScale *= 1 - 0.25F * l; }
		if (brow != null) brow.y -= 0.45F * l;
		if (nose != null) nose.zRot += 0.18F * sway * s;
		if (arms != null) { arms.xRot -= 0.35F * l; }
		if (body != null) body.zRot += 0.02F * sway;
	}

	@SuppressWarnings("unchecked")
	private static void collect(ModelPart part, Map<String, ModelPart> out, int depth) throws ReflectiveOperationException {
		Field f = ModelPart.class.getDeclaredField("children");
		f.setAccessible(true);
		for (Map.Entry<String, ModelPart> e : ((Map<String, ModelPart>) f.get(part)).entrySet()) {
			String k = e.getKey();
			try {
				Field id = e.getValue().getClass().getField("id");
				k = String.valueOf(id.get(e.getValue()));
			} catch (NoSuchFieldException x) {
				// a vanilla part: its key is its name
			}
			out.putIfAbsent(k.replaceFirst("^EMF_", ""), e.getValue());
			if (depth < 8) collect(e.getValue(), out, depth + 1);
		}
	}

	static void film(ClientGameTestContext context) {
		float[][] loud = new float[2][];
		try {
			var lines = Files.readAllLines(Path.of("/tmp/loud.txt"));
			for (int i = 0; i < 2; i++) {
				String[] w = lines.get(i).split(" ");
				loud[i] = new float[w.length];
				for (int k = 0; k < w.length; k++) loud[i][k] = Float.parseFloat(w[k]);
			}
			EMFAnimationApi.registerAnimationHook(new Hook());
		} catch (Exception e) {
			throw new AssertionError(e);
		}
		context.runOnClient(mc -> {
			try {
				Files.createDirectories(mc.getResourcePackDirectory());
				Files.copy(Path.of("/tmp/fa.zip"), mc.getResourcePackDirectory().resolve("fa.zip"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
			mc.getResourcePackRepository().reload();
			boolean ok = mc.getResourcePackRepository().addPack("file/fa.zip");
			System.out.println("[talk] packs " + mc.getResourcePackRepository().getAvailableIds() + " added " + ok);
			mc.reloadResourcePacks();
		});
		context.waitTicks(5);
		context.waitFor(mc -> mc.getOverlay() == null, 1200);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			for (String c : new String[] {"time set 6000", "gamerule advance_time false", "weather clear", "difficulty peaceful", "gamemode creative @a",
					"fill -12 " + (y - 1) + " -12 12 " + (y - 1) + " 12 minecraft:grass_block", "fill -12 " + y + " -12 12 " + (y + 8) + " 12 minecraft:air",
					"fill -5 " + y + " -4 5 " + (y + 4) + " -4 minecraft:oak_planks", "fill -5 " + y + " -4 -5 " + (y + 4) + " -4 minecraft:oak_log",
					"fill 5 " + y + " -4 5 " + (y + 4) + " -4 minecraft:oak_log", "fill -1 " + (y + 1) + " -4 1 " + (y + 2) + " -4 minecraft:glass",
					"setblock -3 " + y + " -3 minecraft:composter", "setblock 3 " + y + " -3 minecraft:barrel",
					"kill @e[type=!player]",
					"summon minecraft:villager -0.75 " + y + " 0.0 {NoAI:1b,Silent:1b,Rotation:[-25f,0f],VillagerData:{profession:\"minecraft:farmer\",level:2,type:\"minecraft:plains\"}}",
					"summon minecraft:villager 0.75 " + y + " 0.0 {NoAI:1b,Silent:1b,Rotation:[25f,0f],VillagerData:{profession:\"minecraft:mason\",level:2,type:\"minecraft:plains\"}}",
					"tp @a 0.0 " + y + " 3.3 180 4"}) srv.runCommand(c);
			context.runOnClient(mc -> { mc.options.hideGui = true; mc.options.fov().set(48); });
			context.waitTicks(30);
			sp.getClientWorld().waitForChunksRender();
			context.runOnClient(mc -> mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC).set(0.0));
			context.runOnClient(mc -> {
				long h = org.lwjgl.glfw.GLFW.glfwGetCurrentContext();
				int[] w = {0}, hh = {0}, x = {0}, yy = {0};
				org.lwjgl.glfw.GLFW.glfwGetWindowSize(h, w, hh);
				org.lwjgl.glfw.GLFW.glfwGetWindowPos(h, x, yy);
				System.out.println("[sound] window visible " + org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(h, org.lwjgl.glfw.GLFW.GLFW_VISIBLE) + " iconified "
						+ org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(h, org.lwjgl.glfw.GLFW.GLFW_ICONIFIED) + " platform " + org.lwjgl.glfw.GLFW.glfwGetPlatform()
						+ " size " + w[0] + "x" + hh[0] + " at " + x[0] + "," + yy[0] + " DISPLAY " + System.getenv("DISPLAY"));
				mc.getWindow().setWindowed(1280, 720);
				org.lwjgl.glfw.GLFW.glfwShowWindow(h);
			});
			System.out.println("[sound] READY");
			long n0 = System.nanoTime();
			context.waitTicks(100);
			System.out.println("[sound] 100 ticks unpaced took " + (System.nanoTime() - n0) / 1_000_000 + " ms");
			System.out.println("[sound] START " + System.currentTimeMillis());
			long start = System.nanoTime();
			com.mojang.blaze3d.platform.NativeImage[] shots = new com.mojang.blaze3d.platform.NativeImage[200];
			for (int t = 0; t < 200; t++) {
				if (t % 40 == 10) {
					srv.runCommand("playsound minecraft:entity.villager.ambient neutral @a " + (t % 80 == 10 ? "-2" : "2") + " " + y + " 1 1 1");
					System.out.println("[sound] played at ms " + (System.nanoTime() - start) / 1_000_000);
				}
				loudLeft = t % 80 >= 10 && t % 80 < 25 ? 1 : 0;
				loudRight = t % 80 >= 50 && t % 80 < 65 ? 1 : 0;
				time = t / 20F;
				context.waitTicks(1);
				int shot = t;
				context.runOnClient(mc -> net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget(), img -> shots[shot] = img));
				// real time: a tick every 50 ms, so the sound and the picture keep step
				long wait = 50_000_000L * (t + 1) - (System.nanoTime() - start);
				if (wait > 0) java.util.concurrent.locks.LockSupport.parkNanos(wait);
			}
			System.out.println("[sound] 200 ticks took " + (System.nanoTime() - start) / 1_000_000 + " ms, fps " + context.computeOnClient(mc -> mc.getFps()));
			context.waitTicks(5);
			try {
				Files.createDirectories(Path.of("/tmp/shots"));
				int saved = 0;
				for (int t = 0; t < 200; t++) if (shots[t] != null) { shots[t].writeToFile(Path.of(String.format("/tmp/shots/%03d.png", t))); shots[t].close(); saved++; }
				System.out.println("[sound] saved " + saved + " frames");
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
		}
	}
}
