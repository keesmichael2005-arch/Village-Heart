package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.Balance;
import dev.villageheart.core.Tier;
import dev.villageheart.core.guard.Shift;
import dev.villageheart.core.heart.GuardShiftView;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.Workers;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/** Layer 4 tests for guards (M18). Called from VillageHeartClientTests; both screenshots must be looked at. */
final class GuardClientTests {
	private GuardClientTests() {}

	/** A Barracks as commands build it: a room with {@code n} grindstones, beds and a chest. Its marker is at the south door. */
	private static void barracks(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext srv, int y, int n) {
		HeartScreenClientTests.room(srv, -3, y, 5, 4, "barracks_marker");
		for (int i = 0; i < n; i++) {
			srv.runCommand("setblock " + (-2 + i) + " " + y + " 7 minecraft:grindstone[face=floor,facing=north]");
			srv.runCommand("setblock " + (-2 + i) + " " + y + " 9 minecraft:red_bed[facing=south,part=head]");
			srv.runCommand("setblock " + (-2 + i) + " " + y + " 8 minecraft:red_bed[facing=south,part=foot]");
		}
		srv.runCommand("setblock 1 " + y + " 7 minecraft:chest");
		if (n >= 2) srv.runCommand("setblock 2 " + y + " 10 minecraft:chest");
		srv.runCommand("setblock 1 " + y + " 10 minecraft:torch");
	}

	/**
	 * T-L4-1: a day guard with an iron sword at noon in front of the camera and a night guard asleep in its bed (the room's wall is open on the
	 * camera side). Before the shot the client is asked for the sword (main hand) and the sleeper's pose. Look at it: the sword is drawn.
	 */
	static void guardOnDuty(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			HeartScreen.recordLayout = true;
			try {
				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				final int fy = y;
				String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
				srv.computeOnServer(server -> {
					VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
					return null;
				});
				barracks(srv, y, 2);
				UUID day = new UUID(0, 41), night = new UUID(0, 42);
				srv.runCommand("summon minecraft:villager -1 " + y + " 12 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(day) + "}");
				srv.runCommand("summon minecraft:villager 1.5 " + y + " 8.5 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(night) + "}");
				BlockPos marker = new BlockPos(0, y + 2, 12);
				String state = "";
				for (int i = 0; i < 200 && !state.equals("VALID"); i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), marker));
					context.waitTicks(1);
				}
				if (!state.equals("VALID")) throw new AssertionError("the Barracks plaque is " + state);
				String hired = srv.computeOnServer(server -> {
					String a = Workers.hire(server.overworld(), server.overworld().getEntity(day), JobType.GUARD, Optional.empty()).toString();
					String b = Workers.hire(server.overworld(), server.overworld().getEntity(night), JobType.GUARD, Optional.empty()).toString();
					VillageClaims.data(server).update(v -> v.withGuardPin(day, Optional.of(Shift.DAY)).withGuardPin(night, Optional.of(Shift.NIGHT)));
					Villager d = (Villager) server.overworld().getEntity(day), n = (Villager) server.overworld().getEntity(night);
					// both have done their training day (a trainee is awake and never sleeps); the day guard keeps its starting wooden sword
					for (Villager g : new Villager[] {d, n}) dev.villageheart.worker.guard.GuardAttachments.set(g, dev.villageheart.worker.guard.GuardAttachments.get(g).withTrainingUntil(0));
					d.teleportTo(0.5, fy, 4.6);
					d.setYRot(180.0F);
					d.setYBodyRot(180.0F);
					d.setYHeadRot(180.0F);
					d.setNoAi(true);
					return a + " " + b;
				});
				if (hired.contains("Refused")) throw new AssertionError("a hire failed: " + hired);
				// the night guard goes to bed by itself (noon, night shift) and is frozen once it lies there: a teleported sleeper renders in the wrong place
				boolean asleep = false;
				for (int i = 0; i < 400 && !asleep; i++) {
					context.waitTicks(1);
					asleep = srv.computeOnServer(sv -> ((Villager) sv.overworld().getEntity(night)).isSleeping());
				}
				if (!asleep) throw new AssertionError("the night guard did not go to sleep");
				final BlockPos bed = srv.computeOnServer(sv -> dev.villageheart.worker.guard.GuardSystem.bedOf(night).orElseThrow());
				srv.computeOnServer(sv -> {
					((Villager) sv.overworld().getEntity(night)).setNoAi(true);
					return null;
				});
				srv.runCommand("fill -2 " + y + " 6 2 " + (y + 1) + " 6 minecraft:air"); // after the hires: an opening in the north wall, the camera looks in from there
				srv.runCommand("fill -2 " + y + " 7 -1 " + y + " 7 minecraft:air"); // the grindstones would hide the sleeper from the camera
				boolean hideGui = context.computeOnClient(mc -> mc.options.hideGui);
				context.runOnClient(mc -> mc.options.hideGui = true);
				srv.runCommand("tp @a -0.5 " + y + " 1.2 0 6");
				int dayEid = srv.computeOnServer(sv -> sv.overworld().getEntity(day).getId());
				int nightEid = srv.computeOnServer(sv -> sv.overworld().getEntity(night).getId());
				// #58. The guard lay down in the server tick that just ran, but the tracker broadcasts at the start of the next tick, so the client
				// still draws it walking. With that broadcast the client gets the move to the bed (it starts a 3-tick glide there) and then the
				// sleep data, which puts the client entity on the bed at once. Vanilla's glide adds that jump to its target, so the client ends a
				// bed's height too high and as far past the bed as it was short of it, and nothing corrects it until a forced update (up to 60
				// ticks later). A resync sent before the sleep data reaches the client is undone by it. So wait until the client has the sleep,
				// then send the position the server already holds, and wait for the client's glide to it to finish.
				final BlockPos sleptAt = srv.computeOnServer(sv -> ((Villager) sv.overworld().getEntity(night)).getSleepingPos().orElse(null));
				boolean clientAsleep = false;
				for (int i = 0; i < 100 && !clientAsleep; i++) {
					context.waitTicks(1);
					clientAsleep = context.computeOnClient(mc -> mc.level.getEntity(nightEid) instanceof Villager n && n.getPose() == Pose.SLEEPING
							&& n.getSleepingPos().filter(p -> p.equals(sleptAt)).isPresent());
				}
				if (!clientAsleep) throw new AssertionError("the client never got the night guard's sleep in " + sleptAt);
				srv.computeOnServer(sv -> {
					sv.getPlayerList().getPlayers().get(0).connection.send(
							net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket.of(sv.overworld().getEntity(night)));
					return null;
				});
				boolean settled = false;
				for (int i = 0; i < 100 && !settled; i++) {
					context.waitTicks(1);
					settled = context.computeOnClient(mc -> mc.level.getEntity(nightEid) instanceof Villager n && !n.isInterpolating());
				}
				if (!settled) throw new AssertionError("the client never finished moving the night guard to its bed");
				context.waitTicks(30);
				sp.getClientWorld().waitForChunksRender();
				String where = srv.computeOnServer(sv -> {
					Villager n = (Villager) sv.overworld().getEntity(night);
					double d = n.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(bed));
					boolean ownBed = n.getSleepingPos().filter(bed::equals).isPresent();
					return (d <= 1.5 && n.isSleeping() && ownBed ? "ok" : "bad") + " " + n.position() + " sleeping=" + n.isSleeping() + " pos=" + n.getSleepingPos() + " bed=" + bed + " d=" + d;
				});
				if (!where.startsWith("ok")) throw new AssertionError("the night guard is not in its bed: " + where);
				List<String> wrong = context.computeOnClient(mc -> {
					List<String> bad = new java.util.ArrayList<>();
					if (!(mc.level.getEntity(dayEid) instanceof Villager d)
							|| !d.getMainHandItem().is(Items.WOODEN_SWORD)) bad.add("the day guard does not hold the wooden sword on the client");
					if (!(mc.level.getEntity(nightEid) instanceof Villager n)
							|| n.getPose() != Pose.SLEEPING) bad.add("the night guard is not sleeping on the client");
					else if (n.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(bed)) > 1.5) bad.add("the night guard is not at its bed on the client: " + n.position() + " sleeping in " + n.getSleepingPos() + ", bed " + bed + ", gliding " + n.isInterpolating());
					return bad;
				});
				if (!wrong.isEmpty()) throw new AssertionError("client side differs: " + wrong);
				context.takeScreenshot("guard_on_duty");
				context.runOnClient(mc -> mc.options.hideGui = hideGui);
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
				context.waitTicks(10);
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}

	/**
	 * T-L4-2: the Villagers tab with a day guard (auto), a night guard (pinned) and an unemployed villager; the Shift button of the first guard
	 * is clicked once through the UI (auto -> Day: the row reads "Day shift"). The layout self-check must be clean.
	 */
	static void villagersTabGuards(ClientGameTestContext context) {
		UUID dayId = new UUID(0, 51), nightId = new UUID(0, 52), plain = new UUID(0, 53);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			HeartScreen.recordLayout = true;
			try {
				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				final int fy = y;
				String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
				srv.computeOnServer(server -> {
					VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
					return null;
				});
				barracks(srv, y, 2);
				srv.runCommand("summon minecraft:villager -1 " + y + " 12 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(dayId) + ",CustomName:\"Ada\"}");
				srv.runCommand("summon minecraft:villager 1 " + y + " 12 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(nightId) + ",CustomName:\"Bram\"}");
				srv.runCommand("summon minecraft:villager 3 " + y + " 12 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(plain) + ",CustomName:\"Cy\"}");
				BlockPos marker = new BlockPos(0, y + 2, 12);
				String state = "";
				for (int i = 0; i < 200 && !state.equals("VALID"); i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), marker));
					context.waitTicks(1);
				}
				if (!state.equals("VALID")) throw new AssertionError("the Barracks plaque is " + state);
				// two guards both work nights (owner rule); Bram is pinned to the night, Ada stays automatic (night) until the Shift button is clicked
				String hired = srv.computeOnServer(server -> {
					String a = Workers.hire(server.overworld(), server.overworld().getEntity(dayId), JobType.GUARD, Optional.empty()).toString();
					String b = Workers.hire(server.overworld(), server.overworld().getEntity(nightId), JobType.GUARD, Optional.empty()).toString();
					VillageClaims.data(server).update(v -> v.withGuardPin(nightId, Optional.of(Shift.NIGHT)));
					// Ada has done her training day (a patrolling day guard); Bram was hired just now and is still training: the row says "Training"
					var ada = (net.minecraft.world.entity.npc.villager.Villager) server.overworld().getEntity(dayId);
					dev.villageheart.worker.guard.GuardAttachments.set(ada, dev.villageheart.worker.guard.GuardAttachments.get(ada).withTrainingUntil(0));
					return a + " " + b;
				});
				if (hired.contains("Refused")) throw new AssertionError("a hire failed: " + hired);
				double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
				float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
				srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
				context.waitTicks(10);
				sp.getClientWorld().waitForChunksRender();
				// the Heart is at (-2, y, 0): open it with a real right-click
				context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				HeartScreenClientTests.openTab(context, 1);
				dev.villageheart.core.heart.VillagerRow a = null;
				for (int i = 0; i < 200 && (a == null || !a.shift().isGuard()); i++) {
					context.waitTicks(1);
					a = HeartScreenClientTests.snapshot(context).villagers().stream().filter(r -> r.id().equals(dayId)).findFirst().orElse(null);
				}
				if (a == null || a.shift() != GuardShiftView.NIGHT_AUTO) throw new AssertionError("Ada's row is " + a);
				int[] row = context.computeOnClient(mc -> ((HeartScreen) mc.screen).villagerRowCentre(dayId));
				HeartScreenClientTests.clickAt(context, row);
				context.waitTicks(5);
				int[] button = context.computeOnClient(mc -> ((HeartScreen) mc.screen).firstActionCentre());
				if (button == null) throw new AssertionError("no Shift button for the selected guard");
				HeartScreenClientTests.clickAt(context, button);
				for (int i = 0; i < 100 && (a == null || a.shift() != GuardShiftView.DAY_PINNED); i++) {
					context.waitTicks(1);
					a = HeartScreenClientTests.snapshot(context).villagers().stream().filter(r -> r.id().equals(dayId)).findFirst().orElse(null);
				}
				if (a == null || a.shift() != GuardShiftView.DAY_PINNED) throw new AssertionError("after one click Ada's row is " + a);
				context.waitTicks(5);
				dev.villageheart.core.heart.VillagerRow bram = HeartScreenClientTests.snapshot(context).villagers().stream().filter(r -> r.id().equals(nightId)).findFirst().orElse(null);
				if (bram == null || bram.activity() != dev.villageheart.core.heart.ActivityKind.TRAINING) throw new AssertionError("Bram's row should say Training: " + bram);
				HeartScreenClientTests.bookShot(context, "heart_villagers_guards");
				HeartScreenClientTests.assertClean(context, "villagers tab with guards");
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
				context.waitTicks(20);
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}

	/**
	 * #52: the Role button beside the Shift button on the Villagers tab. Ada is a qualified guard with the sword; one click on Role makes her
	 * an archer (the row and the village state both say Bow). Screenshot {@code guard_role_button}; {@code -Dvillageheart.l4.only=guard_role_button}.
	 */
	static void guardRoleButton(ClientGameTestContext context) {
		UUID adaId = new UUID(0, 61);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set noon");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			HeartScreen.recordLayout = true;
			try {
				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				final int fy = y;
				String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
				srv.computeOnServer(server -> {
					VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
					return null;
				});
				barracks(srv, y, 1);
				srv.runCommand("summon minecraft:villager -1 " + y + " 12 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(adaId) + ",CustomName:\"Ada\"}");
				BlockPos marker = new BlockPos(0, y + 2, 12);
				String state = "";
				for (int i = 0; i < 200 && !state.equals("VALID"); i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), marker));
					context.waitTicks(1);
				}
				if (!state.equals("VALID")) throw new AssertionError("the Barracks plaque is " + state);
				String hired = srv.computeOnServer(server -> {
					String a = Workers.hire(server.overworld(), server.overworld().getEntity(adaId), JobType.GUARD, Optional.empty()).toString();
					var ada = (Villager) server.overworld().getEntity(adaId);
					dev.villageheart.worker.guard.GuardAttachments.set(ada, dev.villageheart.worker.guard.GuardAttachments.get(ada).withTrainingUntil(0));
					return a;
				});
				if (hired.contains("Refused")) throw new AssertionError("the hire failed: " + hired);
				double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
				float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
				srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
				context.waitTicks(10);
				sp.getClientWorld().waitForChunksRender();
				context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				HeartScreenClientTests.openTab(context, 1);
				dev.villageheart.core.heart.VillagerRow a = null;
				for (int i = 0; i < 200 && (a == null || !a.shift().isGuard()); i++) {
					context.waitTicks(1);
					a = HeartScreenClientTests.snapshot(context).villagers().stream().filter(r -> r.id().equals(adaId)).findFirst().orElse(null);
				}
				if (a == null || a.role() != dev.villageheart.core.guard.GuardRole.SWORD) throw new AssertionError("Ada's row is " + a);
				int[] row = context.computeOnClient(mc -> ((HeartScreen) mc.screen).villagerRowCentre(adaId));
				HeartScreenClientTests.clickAt(context, row);
				context.waitTicks(5);
				List<String> labels = context.computeOnClient(mc -> ((HeartScreen) mc.screen).actionLabels());
				if (!labels.contains("Role: Sword")) throw new AssertionError("no Role button beside the Shift button: " + labels);
				int[] button = context.computeOnClient(mc -> ((HeartScreen) mc.screen).actionCentre(labels.indexOf("Role: Sword")));
				HeartScreenClientTests.clickAt(context, button);
				for (int i = 0; i < 100 && (a == null || a.role() != dev.villageheart.core.guard.GuardRole.BOW); i++) {
					context.waitTicks(1);
					a = HeartScreenClientTests.snapshot(context).villagers().stream().filter(r -> r.id().equals(adaId)).findFirst().orElse(null);
				}
				if (a == null || a.role() != dev.villageheart.core.guard.GuardRole.BOW) throw new AssertionError("after one click Ada's row is " + a);
				var saved = srv.computeOnServer(server -> VillageClaims.current(server).orElseThrow().guardRole(adaId));
				if (saved != dev.villageheart.core.guard.GuardRole.BOW) throw new AssertionError("the village says " + saved);
				context.waitTicks(5);
				List<String> after = context.computeOnClient(mc -> ((HeartScreen) mc.screen).actionLabels());
				if (!after.contains("Role: Bow")) throw new AssertionError("the button should read Role: Bow: " + after);
				HeartScreenClientTests.bookShot(context, "guard_role_button");
				HeartScreenClientTests.assertClean(context, "villagers tab with the Role button");
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
				context.waitTicks(20);
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}
}
