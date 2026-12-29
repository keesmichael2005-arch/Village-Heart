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
			long t0 = srv.computeOnServer(server -> server.overworld().getGameTime());
			// a screenshot takes one game tick, so one frame a tick at 20 a second is real speed
			for (int f = 0; f * 2 < loud[0].length; f++) {
				loudLeft = loud[0][f * 2];
				loudRight = loud[1][f * 2];
				time = f / 20F;
				context.takeScreenshot(TestScreenshotOptions.of(String.format("t%05d", f)).disableCounterPrefix().withTickDelta(1.0F)
						.withSize(1280, 720).withDestinationDir(Path.of("/tmp/vh-talk")));
			}
			long t1 = srv.computeOnServer(server -> server.overworld().getGameTime());
			System.out.println("[talk] frames " + loud[0].length / 2 + " game ticks " + (t1 - t0));
		}
	}
}
