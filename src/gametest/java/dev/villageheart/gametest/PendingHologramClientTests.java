package dev.villageheart.gametest;

import dev.villageheart.build.BuildJobs;
import dev.villageheart.build.net.BuildNetwork;
import dev.villageheart.client.build.ClientPendingBuilds;
import dev.villageheart.core.Tier;
import dev.villageheart.core.blueprint.Blueprints;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.blueprint.Rotation4;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 4: a placed-but-unfinished village plan shows as a faint blue hologram while the Blueprint Book is held, and is gone when the book
 * is put away. One village plan (a small brick hut), one build of it with nothing built yet, the book in hand, the crosshair on the site.
 */
final class PendingHologramClientTests {
	private PendingHologramClientTests() {}

	static void pendingHolograms(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("fill -16 " + (y - 1) + " -4 24 " + (y - 1) + " 40 minecraft:grass_block");
			srv.runCommand("fill -16 " + y + " -4 24 " + (y + 14) + " 40 minecraft:air");
			srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
			srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
			context.waitTicks(10);
			final int fy = y;
			String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
			if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
			// one village plan, a 5 x 3 x 5 brick hut with a doorway, and one build of it, nothing built yet
			String planId = srv.computeOnServer(server -> {
				List<PlayerPlan.PlacedBlock> blocks = new ArrayList<>();
				for (int yy = 0; yy < 3; yy++) for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
					boolean wall = x == 0 || x == 4 || z == 0 || z == 4;
					boolean door = x == 2 && z == 0 && yy < 2;
					if (wall && !door) blocks.add(new PlayerPlan.PlacedBlock(x, yy, z, "minecraft:bricks"));
				}
				for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) blocks.add(new PlayerPlan.PlacedBlock(x, 3, z, "minecraft:stone_bricks"));
				var saved = PlayerBlueprintCapture.save(List.of(), "Pending Hut", blocks);
				VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE).withPlayerPlans(saved.plans()));
				BuildNetwork.broadcastPlans(server);
				var bp = Blueprints.placeable(saved.saved().id(), saved.plans()).orElseThrow();
				BuildJobs.start(server.overworld(), bp, new BlockPos(5, fy - 1, 10), Rotation4.NONE, server.getPlayerList().getPlayers().get(0).getUUID());
				return saved.saved().id();
			});
			// the book is in hand: the server tells the client, the client asks for the plan's blocks and draws them
			srv.runCommand("give @a villageheart:blueprint_book");
			boolean told = false;
			for (int i = 0; i < 100 && !told; i++) {
				context.waitTicks(1);
				told = context.computeOnClient(mc -> ClientPendingBuilds.all().size() == 1 && ClientPendingBuilds.all().get(0).planId().equals(planId));
			}
			if (!told) throw new AssertionError("the client was not told of the pending build: " + context.computeOnClient(mc -> ClientPendingBuilds.all().toString()));
			lookAt(context, srv, 7.5, y, 2.0, 7.5, y + 2.0, 12.5);
			context.waitTicks(20);
			sp.getClientWorld().waitForChunksRender();
			context.takeScreenshot("blueprint_pending_holograms");
			// put the book away: the list is emptied, nothing is drawn
			srv.runCommand("clear @a villageheart:blueprint_book");
			boolean emptied = false;
			for (int i = 0; i < 100 && !emptied; i++) {
				context.waitTicks(1);
				emptied = context.computeOnClient(mc -> ClientPendingBuilds.all().isEmpty());
			}
			if (!emptied) throw new AssertionError("the pending list stayed after the book was put away");
		}
	}

	private static void lookAt(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext srv,
			double px, double py, double pz, double tx, double ty, double tz) {
		double dx = tx - px, dz = tz - pz, horiz = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(ty - (py + 1.62), horiz));
		srv.runCommand("tp @a " + px + " " + py + " " + pz + " " + yaw + " " + pitch);
		context.waitTicks(10);
	}
}
