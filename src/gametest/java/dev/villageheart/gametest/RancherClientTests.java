package dev.villageheart.gametest;

import dev.villageheart.core.Tier;
import dev.villageheart.core.worker.JobType;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Layer 4 test for the Rancher (#61). Called from VillageHeartClientTests; {@code -Dvillageheart.l4.only=rancher} runs it alone.
 */
final class RancherClientTests {
	private RancherClientTests() {}

	/**
	 * A real claim, a Barn with a wide open front (no door: an open site), a Feed Trough and a chest with a stone sword inside; a fenced
	 * cow pen in front of it with its Pen marker on the fence; a Storage with wheat; a hired rancher at work. Both plaques must be green
	 * before the shot; the shot waits (bounded) for the rancher's morning feeding to show (a cow in love or a calf).
	 */
	static void barnAndPens(ClientGameTestContext context) {
		UUID worker = new UUID(0, 61);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set 1000");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			srv.runCommand("fill -16 " + (y - 1) + " -4 20 " + (y - 1) + " 34 minecraft:grass_block");
			srv.runCommand("fill -16 " + y + " -4 20 " + (y + 8) + " 34 minecraft:air");
			srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
			srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
			context.waitTicks(10);
			final int fy = y;
			String claim = srv.computeOnServer(server -> dev.villageheart.world.VillageClaims.claim(server.overworld(),
					new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
			if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
			srv.computeOnServer(server -> {
				dev.villageheart.world.VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
				return null;
			});
			// Storage: a closed room west of the barn, wheat in a chest
			HeartScreenClientTests.room(srv, -12, y, 5, 4, "storage_marker");
			srv.runCommand("setblock -11 " + y + " 8 minecraft:chest");
			srv.runCommand("setblock -7 " + y + " 8 minecraft:chest");
			srv.runCommand("setblock -9 " + y + " 8 minecraft:torch");
			// the Barn: plank walls x 0..8, z 6..12, a roof, and a 4-wide open front (south) with no door
			srv.runCommand("fill 0 " + (y - 1) + " 6 8 " + (y + 4) + " 12 minecraft:oak_planks hollow");
			srv.runCommand("fill 0 " + (y + 4) + " 6 8 " + (y + 4) + " 12 minecraft:spruce_planks");
			srv.runCommand("fill 3 " + y + " 12 6 " + (y + 2) + " 12 minecraft:air");
			srv.runCommand("setblock 2 " + y + " 8 villageheart:feed_trough[facing=south]");
			srv.runCommand("setblock 6 " + y + " 8 minecraft:chest");
			srv.runCommand("setblock 4 " + (y + 2) + " 7 minecraft:lantern[hanging=false]");
			srv.runCommand("setblock 1 " + (y + 1) + " 13 villageheart:barn_marker[facing=south]");
			// the pen: an oak fence ring x 0..8, z 15..22 with a gate towards the barn; its marker on the south fence
			srv.runCommand("fill 0 " + y + " 15 8 " + y + " 22 minecraft:oak_fence hollow");
			srv.runCommand("fill 1 " + y + " 16 7 " + y + " 21 minecraft:air");
			srv.runCommand("setblock 4 " + y + " 15 minecraft:oak_fence_gate[facing=north]");
			srv.runCommand("setblock 6 " + y + " 23 villageheart:pen_marker[facing=south]");
			for (int i = 0; i < 4; i++) {
				srv.runCommand("summon minecraft:cow " + (2 + i) + " " + y + " " + (18 + (i % 2)) + " {PersistenceRequired:1b,Age:0}");
			}
			srv.computeOnServer(server -> {
				var level = server.overworld();
				var store = dev.villageheart.stock.StorageContainers.at(level, new BlockPos(-11, fy, 8));
				store.setItem(0, new ItemStack(Items.WHEAT, 16));
				store.setChanged();
				var barn = dev.villageheart.stock.StorageContainers.at(level, new BlockPos(6, fy, 8));
				barn.setItem(0, new ItemStack(Items.STONE_SWORD));
				barn.setItem(1, new ItemStack(Items.SHEARS));
				barn.setChanged();
				return null;
			});
			BlockPos barnMarker = new BlockPos(1, y + 1, 13), penMarker = new BlockPos(6, y, 23), storeMarker = new BlockPos(-9, y + 2, 12);
			String barn = "", pen = "", store = "";
			for (int i = 0; i < 600 && !(barn.equals("VALID") && pen.equals("VALID") && store.equals("VALID")); i++) {
				barn = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), barnMarker));
				pen = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), penMarker));
				store = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), storeMarker));
				context.waitTicks(1);
			}
			if (!barn.equals("VALID") || !pen.equals("VALID") || !store.equals("VALID")) {
				throw new AssertionError("the Barn plaque is " + barn + ", the Pen plaque " + pen + ", the Storage plaque " + store);
			}
			// the rancher: a villager with AI, hired at the Barn
			srv.runCommand("summon minecraft:villager 4 " + y + " 10 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(worker) + ",CustomName:\"Rosa\"}");
			String hired = srv.computeOnServer(server -> dev.villageheart.worker.Workers.hire(server.overworld(),
					server.overworld().getEntity(worker), JobType.RANCHER, Optional.empty()).toString());
			if (!hired.startsWith("Hired")) throw new AssertionError("the hire failed: " + hired);
			// the morning feeding, bounded: a cow in love or a calf born
			boolean feeding = false;
			for (int i = 0; i < 1200 && !feeding; i++) {
				context.waitTicks(1);
				feeding = srv.computeOnServer(server -> {
					AABB box = new AABB(new BlockPos(0, fy - 1, 15)).expandTowards(9, 4, 8);
					for (Animal a : server.overworld().getEntitiesOfClass(Animal.class, box, Animal::isAlive)) if (a.isInLove() || a.isBaby()) return true;
					return false;
				});
			}
			System.out.println("[rancher] barnAndPens: feeding seen " + feeding);
			// close and low, a narrow view: the open barn front, the trough inside, the pen with the rancher and the green plaques fill the frame
			double eyeY = y + 4 + 1.62, targetY = y + 1, pz = 29.5, tz = 14;
			float pitch = (float) Math.toDegrees(Math.atan2(eyeY - targetY, pz - tz));
			srv.runCommand("tp @a 4.5 " + (y + 4) + " " + pz + " 180 " + pitch);
			boolean hideGui = context.computeOnClient(mc -> mc.options.hideGui);
			int fov = context.computeOnClient(mc -> mc.options.fov().get());
			context.runOnClient(mc -> { mc.options.hideGui = true; mc.options.fov().set(50); });
			context.waitTicks(20);
			sp.getClientWorld().waitForChunksRender();
			context.takeScreenshot("rancher_barn_pens");
			context.runOnClient(mc -> { mc.options.hideGui = hideGui; mc.options.fov().set(fov); });
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
			srv.runCommand("kill @e[type=minecraft:cow]");
		}
		dev.villageheart.worker.WorkerSystem.clearOrphanExemptionsForTest();
	}
}
