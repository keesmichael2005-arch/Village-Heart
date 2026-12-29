package dev.villageheart.gametest;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.walk.WalkCosts;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.worker.MeetAtBell;
import dev.villageheart.worker.WorkerSystem;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 4 shots for livelier villagers (#92, #93, #94). Called from VillageHeartClientTests; {@code -Dvillageheart.l4.only=meeting},
 * {@code lanes} and {@code greet} run one of them alone.
 * <ul>
 *   <li>{@code meeting_mingle}: four hired workers milling about round a bell at the meeting hour;
 *   <li>{@code walk_lanes}: three walkers on a cobblestone road five wide, each on its own line across it;
 *   <li>{@code greet_pass}: two walkers on parallel paths stopped face to face, greeting.
 * </ul>
 */
final class LivelyClientTests {
	private LivelyClientTests() {}

	/**
	 * A flat grass yard round (0, 0), the time frozen at {@code time}, clear weather, creative with night vision. Returns the walk height. The
	 * player stands at its south edge, in the middle: the world spawns it anywhere within 10 blocks of (0, 0), and a player in a walker's way
	 * is pushed along at a fifth of the walker's pace, so the other walker had gone by before they could greet (#128).
	 */
	private static int yard(TestServerContext srv, long time, int x0, int z0, int x1, int z1) {
		int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
		srv.runCommand("time set " + time);
		srv.runCommand("gamerule advance_time false");
		srv.runCommand("weather clear");
		srv.runCommand("difficulty peaceful");
		srv.runCommand("gamemode creative @a");
		srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
		srv.runCommand("tp @a 0.5 " + y + " " + (z1 - 0.5) + " 180 0");
		srv.runCommand("fill " + x0 + " " + (y - 1) + " " + z0 + " " + x1 + " " + (y - 1) + " " + z1 + " minecraft:grass_block");
		srv.runCommand("fill " + x0 + " " + y + " " + z0 + " " + x1 + " " + (y + 8) + " " + z1 + " minecraft:air");
		return y;
	}

	/** A villager with a fixed id at the centre of (x, y, z), its own vanilla behaviours removed, to be walked by a {@link WalkTo}. */
	private static Villager walker(ServerLevel level, UUID id, int x, int y, int z, float yaw) {
		Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		v.snapTo(x + 0.5, y, z + 0.5, yaw, 0.0F);
		v.setUUID(id);
		v.setPersistenceRequired();
		level.addFreshEntity(v);
		v.getBrain().removeAllBehaviors();
		v.getNavigation().stop();
		return v;
	}

	/** Takes a shot from (x, y, z) looking (yaw, pitch), with the GUI hidden and the field of view at {@code fov}. */
	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, float yaw, float pitch, int fov) {
		// hover where the camera is put: a creative player who is not flying drops to the grass before the shot and frames only the ground
		sp.getServer().computeOnServer(server -> {
			for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) {
				p.getAbilities().mayfly = true;
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			}
			return null;
		});
		sp.getServer().runCommand("tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch);
		boolean hideGui = context.computeOnClient(mc -> mc.options.hideGui);
		int oldFov = context.computeOnClient(mc -> mc.options.fov().get());
		context.runOnClient(mc -> { mc.options.hideGui = true; mc.options.fov().set(fov); });
		context.waitTicks(20);
		sp.getClientWorld().waitForChunksRender();
		context.takeScreenshot(name);
		context.runOnClient(mc -> { mc.options.hideGui = hideGui; mc.options.fov().set(oldFov); });
	}

	/** Ticks the walks on the server, once per game tick, until {@code done} says so or {@code max} ticks have gone. */
	private static void walkUntil(ClientGameTestContext context, TestServerContext srv, List<Villager> vs, List<WalkTo> walks, int max,
			java.util.function.Predicate<MinecraftServer> done) {
		for (int i = 0; i < max; i++) {
			boolean stop = srv.computeOnServer(server -> {
				long now = server.overworld().getGameTime();
				for (int k = 0; k < vs.size(); k++) walks.get(k).tick(vs.get(k), now);
				return done.test(server);
			});
			if (stop) return;
			context.waitTicks(1);
		}
	}

	// ---- meeting_mingle -----------------------------------------------------------------------------------------------------------------

	/**
	 * A bell on open grass at the meeting hour (time frozen at 9600), four hired workers that started 10 blocks out. They walk to their spots
	 * round the bell, then mill about (stroll, walk up to each other, chat); the shot is taken once all four have arrived and a while
	 * after, from a little above, the bell in the middle.
	 */
	static void meetingMingle(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = yard(srv, 9600, -16, -16, 16, 16);
			srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
			context.waitTicks(5);
			final int fy = y;
			List<Integer> ids = srv.computeOnServer(server -> {
				ServerLevel level = server.overworld();
				List<Integer> out = new ArrayList<>();
				int[][] at = {{-10, -10}, {10, -10}, {-10, 10}, {10, 10}};
				for (int i = 0; i < 4; i++) {
					Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
					v.snapTo(at[i][0] + 0.5, fy, at[i][1] + 0.5, 0.0F, 0.0F);
					v.setPersistenceRequired();
					level.addFreshEntity(v);
					HeartLocation block = VillageClaims.locate(level, new BlockPos(at[i][0], fy, at[i][1]));
					WorkerSystem.exemptFromOrphanSweepForTest(v.getUUID());
					Workers.install(level, v, WorkerData.hired(JobType.FARMER, block, block));
					v.getInventory().addItem(new ItemStack(Items.BREAD, 2));
					v.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), new BlockPos(0, fy, 0)));
					v.getBrain().setActiveActivityIfPossible(Activity.MEET);
					out.add(v.getId());
				}
				return out;
			});
			int arrivedAt = -1;
			for (int i = 0; i < 1200 && arrivedAt < 0; i++) {
				context.waitTicks(1);
				boolean all = srv.computeOnServer(server -> {
					for (int id : ids) if (!(server.overworld().getEntity(id) instanceof Villager v) || !MeetAtBell.arrived(server.overworld(), v)) return false;
					return true;
				});
				if (all) arrivedAt = i;
			}
			if (arrivedAt < 0) throw new AssertionError("the four workers never all arrived at the bell");
			context.waitTicks(200); // milling about
			System.out.println("[lively] meeting_mingle: all arrived after " + arrivedAt + " ticks");
			double eyeY = y + 5 + 1.62;
			float pitch = (float) Math.toDegrees(Math.atan2(eyeY - y, 11));
			shot(context, sp, "meeting_mingle", 0.5, y + 5, 11.5, 180, pitch, 60);
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
		}
		WorkerSystem.clearOrphanExemptionsForTest();
	}

	// ---- walk_lanes ---------------------------------------------------------------------------------------------------------------------

	/** The first id (from a fixed list) whose own line lies between {@code lo} and {@code hi} thousandths across in every square x0..x1, z. */
	static UUID idWithLineBetween(int lo, int hi, int x0, int x1, int z, List<UUID> taken) {
		for (long i = 1; i < 100_000; i++) {
			UUID id = new UUID(0x1A4E_0000_0000_0000L + i, 0x0A11_0000_0000_0000L + i);
			if (taken.contains(id)) continue;
			WalkCosts c = WalkCosts.hired().forWalker(WalkCosts.seedOf(id));
			boolean ok = true;
			for (int x = x0 & ~15; x <= x1 && ok; x += 16) {
				int line = c.line(x, z);
				ok = line >= lo && line <= hi;
			}
			if (ok) return id;
		}
		throw new IllegalStateException("no id with its line between " + lo + " and " + hi);
	}

	/**
	 * A cobblestone road five wide (z -2..2) runs east from x -20 to 40 across grass. Three walkers start one behind the other in its middle
	 * lane at x -16, -14 and -12 and walk east to x 36; their ids are picked so their own lines are on the left, the middle and the right
	 * ({@link #idWithLineBetween}). The shot is taken from behind and above once the first has walked about 25 blocks: the three are spread
	 * across the road, not nose to tail.
	 */
	static void walkLanes(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = yard(srv, 6000, -24, -12, 44, 12);
			srv.runCommand("fill -20 " + (y - 1) + " -2 40 " + (y - 1) + " 2 minecraft:cobblestone");
			context.waitTicks(5);
			List<UUID> ids = new ArrayList<>();
			// walking east the left of the road is the north (z -2), the right the south (z 2)
			ids.add(idWithLineBetween(0, 200, -20, 40, 0, ids));
			ids.add(idWithLineBetween(400, 600, -20, 40, 0, ids));
			ids.add(idWithLineBetween(800, 1000, -20, 40, 0, ids));
			List<WalkTo> walks = new ArrayList<>();
			final int fy = y;
			List<Villager> vs = srv.computeOnServer(server -> {
				ServerLevel level = server.overworld();
				WalkTo.setRouteAllForTest(true);
				List<Villager> out = new ArrayList<>();
				for (int i = 0; i < 3; i++) {
					Villager v = walker(level, ids.get(i), -16 + 2 * i, fy, 0, -90.0F);
					WalkTo w = new WalkTo();
					w.begin(new BlockPos(36, fy, 0), 1.5, level.getGameTime());
					walks.add(w);
					out.add(v);
				}
				return out;
			});
			walkUntil(context, srv, vs, walks, 1200, server -> vs.get(2).getX() >= 12);
			String spread = srv.computeOnServer(server -> {
				StringBuilder b = new StringBuilder();
				for (Villager v : vs) b.append(String.format(" (%.1f, %.1f)", v.getX(), v.getZ()));
				return b.toString();
			});
			System.out.println("[lively] walk_lanes: walkers at" + spread);
			srv.computeOnServer(server -> {
				for (Villager v : vs) {
					v.getNavigation().stop();
					v.setNoAi(true);
				}
				return null;
			});
			double ex = srv.computeOnServer(server -> vs.get(0).getX() - 14);
			float pitch = (float) Math.toDegrees(Math.atan2(7 + 1.62, 14));
			shot(context, sp, "walk_lanes", ex, y + 7, 0.5, -90, pitch, 50);
			srv.computeOnServer(server -> {
				WalkTo.setRouteAllForTest(false);
				return null;
			});
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
		}
	}

	// ---- greet_pass ---------------------------------------------------------------------------------------------------------------------

	/**
	 * Two walkers go opposite ways on parallel paths two blocks apart over grass, the greeting forced ({@code WalkTo.setLivelyForTest},
	 * chance 1). The shot is taken while both stand greeting, face to face, from the side.
	 */
	static void greetPass(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = yard(srv, 6000, -24, -12, 24, 12);
			context.waitTicks(5);
			List<WalkTo> walks = new ArrayList<>();
			final int fy = y;
			List<Villager> vs = srv.computeOnServer(server -> {
				ServerLevel level = server.overworld();
				WalkTo.setRouteAllForTest(true);
				Villager a = walker(level, new UUID(0x6EE7_0000_0000_0001L, 1), -18, fy, -1, -90.0F);
				Villager b = walker(level, new UUID(0x6EE7_0000_0000_0002L, 2), 18, fy, 1, 90.0F);
				for (Villager v : List.of(a, b)) WalkTo.setLivelyForTest(v, 1.0, 1.0);
				WalkTo wa = new WalkTo(), wb = new WalkTo();
				wa.begin(new BlockPos(20, fy, -1), 1.5, level.getGameTime());
				wb.begin(new BlockPos(-20, fy, 1), 1.5, level.getGameTime());
				walks.add(wa);
				walks.add(wb);
				return List.of(a, b);
			});
			double playerZ = srv.computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getZ());
			if (playerZ < 6) throw new AssertionError("the player stands in or near the walkers' lanes (z -1 and 1), at z " + playerZ);
			// on until both have greeted for half a second (they face each other by then)
			int[] greeting = {0};
			walkUntil(context, srv, vs, walks, 1200, server -> {
				if (WalkTo.greeting(vs.get(0)) && WalkTo.greeting(vs.get(1))) greeting[0]++;
				return greeting[0] >= 10;
			});
			if (greeting[0] < 10) throw new AssertionError("the two walkers never greeted");
			double mx = srv.computeOnServer(server -> (vs.get(0).getX() + vs.get(1).getX()) / 2);
			System.out.println("[lively] greet_pass: greeting at x " + mx);
			srv.computeOnServer(server -> {
				for (Villager v : vs) v.setNoAi(true); // hold the pose for the shot
				return null;
			});
			float pitch = (float) Math.toDegrees(Math.atan2(2 + 1.62, 7));
			shot(context, sp, "greet_pass", mx, y + 2, 7.5, 180, pitch, 50);
			srv.computeOnServer(server -> {
				WalkTo.setRouteAllForTest(false);
				return null;
			});
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
		}
	}

	// ---- greet_video (probe, #162) ------------------------------------------------------------------------------------------------------

	/** Two frames a tick (40 a second) into build/video-frames. */
	private static void film(ClientGameTestContext context, int[] n) {
		for (float d : new float[] {0.0F, 0.5F}) {
			context.takeScreenshot(net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions.of(String.format("f%05d", n[0]++))
					.disableCounterPrefix().withTickDelta(d).withSize(1280, 720).withDestinationDir(FRAMES));
		}
	}

	private static final java.nio.file.Path FRAMES = java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "vh-frames");

	/** The greet_pass scene, filmed from the side: they walk up, stop, greet and walk on. */
	static void greetVideo(ClientGameTestContext context, int from) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = yard(srv, 6000, -24, -12, 24, 12);
			context.waitTicks(5);
			List<WalkTo> walks = new ArrayList<>();
			final int fy = y;
			List<Villager> vs = srv.computeOnServer(server -> {
				ServerLevel level = server.overworld();
				WalkTo.setRouteAllForTest(true);
				Villager a = walker(level, new UUID(0x6EE7_0000_0000_0001L, 1), -from, fy, -1, -90.0F);
				Villager b = walker(level, new UUID(0x6EE7_0000_0000_0002L, 2), from, fy, 1, 90.0F);
				for (Villager v : List.of(a, b)) WalkTo.setLivelyForTest(v, 1.0, 1.0);
				WalkTo wa = new WalkTo(), wb = new WalkTo();
				wa.begin(new BlockPos(20, fy, -1), 1.5, level.getGameTime());
				wb.begin(new BlockPos(-20, fy, 1), 1.5, level.getGameTime());
				walks.add(wa);
				walks.add(wb);
				for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) {
					p.getAbilities().mayfly = true;
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
				}
				return List.of(a, b);
			});
			walkUntil(context, srv, vs, walks, 600, server -> vs.get(1).getX() - vs.get(0).getX() < 9);
			double mx = srv.computeOnServer(server -> (vs.get(0).getX() + vs.get(1).getX()) / 2);
			context.runOnClient(mc -> { mc.options.hideGui = true; mc.options.fov().set(40); });
			srv.runCommand("tp @a " + mx + " " + (y + 0.6) + " 9.5 180 7");
			context.waitTicks(3);
			sp.getClientWorld().waitForChunksRender();
			int[] n = {0};
			int greeted = 0, after = 0;
			for (int t = 0; t < 240 && after < 40; t++) {
				boolean g = srv.computeOnServer(server -> {
					long now = server.overworld().getGameTime();
					WalkTo.State s0 = walks.get(0).tick(vs.get(0), now), s1 = walks.get(1).tick(vs.get(1), now);
					if (n[0] % 20 == 0) System.out.println(String.format("[video] frame %d time %d a (%.2f, %.2f) %s b (%.2f, %.2f) %s", n[0], now,
							vs.get(0).getX(), vs.get(0).getZ(), s0, vs.get(1).getX(), vs.get(1).getZ(), s1));
					return WalkTo.greeting(vs.get(0)) && WalkTo.greeting(vs.get(1));
				});
				if (g) greeted++;
				else if (greeted > 0) after++;
				context.waitTicks(1);
				film(context, n);
			}
			System.out.println("[video] frames " + n[0] + ", greeting ticks " + greeted);
			if (greeted == 0) throw new AssertionError("the two walkers never greeted on film");
			srv.computeOnServer(server -> { WalkTo.setRouteAllForTest(false); return null; });
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
		}
	}
}
