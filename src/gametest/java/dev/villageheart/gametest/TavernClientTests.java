package dev.villageheart.gametest;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Tier;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.tavern.TavernMusicSystem;
import dev.villageheart.tavern.Taverns;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.worker.WorkerSystem;
import dev.villageheart.worker.Workers;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 4 shot for the Tavern (#116). Called from VillageHeartClientTests; {@code -Dvillageheart.l4.only=tavern} runs it alone.
 * <ul>
 *   <li>{@code tavern_evening}: a tavern under a glass roof on a performer night; the goers stand round the tables, the performer plays
 *   the note block with notes over its head.
 * </ul>
 */
final class TavernClientTests {
	private TavernClientTests() {}

	/**
	 * A real claim at Village tier; a tavern (an oak room, its roof glass so the camera sees in): three tables, the note block in the
	 * south-west corner, the jukebox in the north-east, a hanging lantern. Five hired goers start outside the door at 10000 and walk in; at
	 * 11300 one of them is picked to perform. The shot is taken once the others stand at their tables and the performer has played a while.
	 */
	static void tavernEvening(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set 9000");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			srv.runCommand("fill -16 " + (y - 1) + " -4 16 " + (y - 1) + " 28 minecraft:grass_block");
			srv.runCommand("fill -16 " + y + " -4 16 " + (y + 10) + " 28 minecraft:air");
			srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
			srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
			context.waitTicks(10);
			final int fy = y;
			String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(),
					new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
			if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
			srv.computeOnServer(server -> {
				VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
				return null;
			});
			// the tavern: shell x -4..5, z 6..13, the door south at x 0, the marker over it; the roof glass
			HeartScreenClientTests.room(srv, -4, y, 8, 6, "tavern_marker");
			srv.runCommand("fill -3 " + (y + 3) + " 7 4 " + (y + 3) + " 12 minecraft:glass");
			int[][] tables = {{-1, 9}, {2, 9}, {2, 11}};
			for (int[] t : tables) {
				srv.runCommand("setblock " + t[0] + " " + y + " " + t[1] + " minecraft:oak_fence");
				srv.runCommand("setblock " + t[0] + " " + (y + 1) + " " + t[1] + " minecraft:oak_pressure_plate");
			}
			srv.runCommand("setblock -3 " + y + " 12 minecraft:note_block");
			srv.runCommand("setblock 4 " + y + " 7 minecraft:jukebox");
			srv.runCommand("setblock 0 " + (y + 2) + " 10 minecraft:lantern[hanging=true]");
			srv.runCommand("setblock -3 " + y + " 7 minecraft:barrel");
			BlockPos marker = new BlockPos(0, y + 2, 14);
			String status = "";
			for (int i = 0; i < 600 && !status.equals("VALID"); i++) {
				status = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), marker));
				context.waitTicks(1);
			}
			if (!status.equals("VALID")) throw new AssertionError("the Tavern plaque is " + status);

			List<UUID> ids = new ArrayList<>();
			for (int i = 0; i < 5; i++) ids.add(new UUID(0x7A7E, 116 + i));
			srv.computeOnServer(server -> {
				ServerLevel level = server.overworld();
				TavernMusicSystem.setPerformerNightForTest(true);
				for (int i = 0; i < ids.size(); i++) {
					Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
					v.snapTo(-2 + i + 0.5, fy, 17.5, 180.0F, 0.0F);
					v.setUUID(ids.get(i));
					v.setPersistenceRequired();
					level.addFreshEntity(v);
					HeartLocation block = VillageClaims.locate(level, new BlockPos(-2 + i, fy, 20));
					WorkerSystem.exemptFromOrphanSweepForTest(v.getUUID());
					Workers.install(level, v, WorkerData.hired(JobType.FARMER, block, block));
					Taverns.setGoesForTest(v.getUUID(), true);
				}
				return null;
			});
			srv.runCommand("time set " + Balance.TAVERN_MEET_END);
			int inside = 0;
			for (int i = 0; i < 1200 && inside < ids.size(); i++) {
				context.waitTicks(1);
				inside = srv.computeOnServer(server -> {
					int n = 0;
					for (UUID id : ids) {
						if (server.overworld().getEntity(id) instanceof Villager v && v.getBrain().isActive(WorkerBrain.TAVERN)
								&& v.getX() > -3 && v.getX() < 5 && v.getZ() > 7 && v.getZ() < 13) n++;
					}
					return n;
				});
			}
			if (inside < ids.size()) throw new AssertionError("only " + inside + " of " + ids.size() + " goers came into the tavern");
			srv.runCommand("time set " + Balance.TAVERN_PERFORM_START);
			BlockPos markerAbs = marker;
			int notes = 0;
			for (int i = 0; i < 1200 && notes < 12; i++) {
				context.waitTicks(1);
				notes = srv.computeOnServer(server -> TavernMusicSystem.notesPlayed(markerAbs));
			}
			if (notes < 12) throw new AssertionError("the performer played " + notes + " notes");
			System.out.println("[tavern] tavernEvening: " + inside + " goers in, " + notes + " notes played");
			// from above the glass roof, south of the room, looking down at the tables and the note block
			sp.getServer().computeOnServer(server -> {
				for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) {
					p.getAbilities().mayfly = true;
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
				}
				return null;
			});
			double eyeY = y + 9 + 1.62, targetY = y + 0.5, pz = 15.5, tz = 9.5;
			float pitch = (float) Math.toDegrees(Math.atan2(eyeY - targetY, pz - tz));
			srv.runCommand("tp @a 0.5 " + (y + 9) + " " + pz + " 180 " + pitch);
			boolean hideGui = context.computeOnClient(mc -> mc.options.hideGui);
			int fov = context.computeOnClient(mc -> mc.options.fov().get());
			context.runOnClient(mc -> { mc.options.hideGui = true; mc.options.fov().set(70); });
			context.waitTicks(20);
			sp.getClientWorld().waitForChunksRender();
			context.takeScreenshot("tavern_evening");
			context.runOnClient(mc -> { mc.options.hideGui = hideGui; mc.options.fov().set(fov); });
			srv.computeOnServer(server -> {
				Taverns.resetForTests();
				return null;
			});
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
			context.waitTicks(5);
		}
		WorkerSystem.clearOrphanExemptionsForTest();
	}
}
