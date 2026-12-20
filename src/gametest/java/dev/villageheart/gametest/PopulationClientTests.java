package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 4 for villager lives (#132): the Population tab's list ({@code population_list}), a villager's page with its traits, family,
 * friends and dislikes and its story ({@code population_detail}), and the building choice when hiring, with the team effect
 * ({@code hire_building_team}). A real claim, two Farmhouses and a hired farmer; the book (traits, scores, family, stories, one dead
 * villager) is written on the server so the shots are the same every run. Run alone with {@code -Dvillageheart.l4.only=population}.
 */
final class PopulationClientTests {
	private PopulationClientTests() {}

	static final UUID BRAM = new UUID(0x1320, 1), ADA = new UUID(0x1320, 2), MARA = new UUID(0x1320, 3), KID = new UUID(0x1320, 4),
			OS = new UUID(0x1320, 5), GONE = new UUID(0x1320, 6);

	/** A Farmhouse with {@code slots} composters and as many chests: shell x0..x0+6, z 6..11, its marker at (x0+3, y+2, 12). */
	private static void farmhouse(TestServerContext srv, int x0, int y, int slots) {
		HeartScreenClientTests.room(srv, x0, y, 5, 4, "farmhouse_marker");
		srv.runCommand("setblock " + (x0 + 1) + " " + y + " 7 minecraft:composter");
		srv.runCommand("setblock " + (x0 + 5) + " " + y + " 10 minecraft:chest");
		srv.runCommand("setblock " + (x0 + 3) + " " + y + " 10 minecraft:torch");
		if (slots >= 2) {
			srv.runCommand("setblock " + (x0 + 5) + " " + y + " 7 minecraft:composter");
			srv.runCommand("setblock " + (x0 + 1) + " " + y + " 10 minecraft:chest");
		}
	}

	private static void await(ClientGameTestContext context, String what, java.util.function.Predicate<HeartScreen> ok) {
		for (int i = 0; i < 200; i++) {
			if (context.computeOnClient(mc -> ok.test(HeartScreenClientTests.screen(mc)))) return;
			context.waitTicks(1);
		}
		throw new AssertionError("timed out waiting for " + what);
	}

	static void population(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set 3000");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			dev.villageheart.people.PeopleSwitch.live = true;
			HeartScreen.recordLayout = true;
			try {
				int[] size = context.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()});
				if (size[0] != 427 || size[1] != 240) throw new AssertionError("the layout is sized for 427 x 240, the window gives " + size[0] + " x " + size[1]);
				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				final int fy = y;
				String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0),
						server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);

				// Farmhouse A (x -3..3, two slots) and Farmhouse B (x 6..12, one slot)
				farmhouse(srv, -3, y, 2);
				farmhouse(srv, 6, y, 1);
				BlockPos[] markers = {new BlockPos(0, y + 2, 12), new BlockPos(9, y + 2, 12)};
				String state = "";
				for (int i = 0; i < 250; i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), markers[0]) + ","
							+ HeartScreenClientTests.marker(server.overworld(), markers[1]));
					if (state.equals("VALID,VALID")) break;
					context.waitTicks(1);
				}
				if (!state.equals("VALID,VALID")) throw new AssertionError("expected two green plaques, got " + state);

				HeartScreenClientTests.summon(srv, BRAM, "Bram", 0, y, 3);
				HeartScreenClientTests.summon(srv, ADA, "Ada", 2, y, 3);
				HeartScreenClientTests.summon(srv, MARA, "Mara", 4, y, 3);
				HeartScreenClientTests.summon(srv, OS, "Os", 5, y, 4);
				srv.runCommand("summon minecraft:villager 3 " + y + " 4 {NoAI:1b,PersistenceRequired:1b,Age:-24000,UUID:"
						+ HeartScreenClientTests.uuid(KID) + ",CustomName:\"Pip\"}");
				String hired = srv.computeOnServer(server -> dev.villageheart.worker.Workers.hire(server.overworld(),
						server.overworld().getEntity(BRAM), JobType.FARMER, Optional.empty()).toString());
				if (!hired.startsWith("Hired")) throw new AssertionError("the hire failed: " + hired);
				// the book: fixed traits, a family, a friend and a dislike with their scores, a story, one villager remembered
				srv.computeOnServer(server -> {
					long day = PeopleBook.day(server);
					PeopleBook.update(server, p -> {
						People b = p.start(day - 6);
						b = b.see(BRAM, "Bram", day - 6, true).see(ADA, "Ada", day - 6, true).see(MARA, "Mara", day - 6, true)
								.see(OS, "Os", day - 3, false).see(GONE, "Wil", day - 6, true);
						b = b.withTraits(BRAM, Traits.of(Trait.HARD_WORKER, Trait.CHATTY)).withTraits(ADA, Traits.of(Trait.QUICK_LEARNER, Trait.SHY))
								.withTraits(MARA, Traits.of(Trait.GLUTTON, Trait.BRAVE)).withTraits(OS, Traits.of(Trait.LAZY, Trait.NIGHT_OWL))
								.withTraits(GONE, Traits.of(Trait.STURDY, Trait.SOCIAL));
						b = b.born(KID, "Pip", List.of(ADA, BRAM), day - 2).withTraits(KID, Traits.of(Trait.EARLY_RISER, Trait.SOCIAL));
						b = b.withScore(ADA, BRAM, 42, day).withScore(ADA, MARA, 31, day).withScore(ADA, OS, -35, day).withScore(ADA, GONE, 38, day - 1);
						b = b.tell(ADA, StoryEntry.of(StoryKind.NEW_FRIEND, day - 5, "Bram"))
								.tell(ADA, StoryEntry.of(StoryKind.SURVIVED_RAID, day - 4))
								.tell(ADA, StoryEntry.of(StoryKind.NEW_DISLIKE, day - 3, "Os"))
								.tell(ADA, StoryEntry.of(StoryKind.TAVERN_PLAY, day - 1));
						return b.died(GONE, "lumberjack", "minecraft:zombie", day - 1);
					});
					return null;
				});
				context.waitTicks(20);

				double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
				float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
				srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
				context.waitTicks(10);
				sp.getClientWorld().waitForChunksRender();
				context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
				context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				context.waitTicks(5);

				// ---- the list
				HeartScreenClientTests.openTab(context, HeartScreen.TAB_POPULATION);
				await(context, "the five living villagers", s -> s.getMenu().people().living().size() == 5);
				var view = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).getMenu().people());
				if (view.remembered().size() != 1 || !view.remembered().get(0).name().equals("Wil")) throw new AssertionError("remembered: " + view.remembered());
				var ada = view.row(ADA).orElseThrow();
				if (ada.traitA() != Trait.QUICK_LEARNER.ordinal() || ada.traitB() != Trait.SHY.ordinal()) throw new AssertionError("Ada's traits: " + ada);
				context.waitTicks(3);
				HeartScreenClientTests.assertClean(context, "population list");
				HeartScreenClientTests.bookShot(context, "population_list");

				// ---- a villager's page
				int[] row = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).personRowCentre(ADA));
				HeartScreenClientTests.clickAt(context, row);
				await(context, "Ada's page", s -> s.shownPage() != null);
				var page = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).shownPage());
				if (page.friends().isEmpty() || page.friends().get(0).score() != 42 || page.dislikes().isEmpty() || page.dislikes().get(0).score() != -35
						|| page.family().size() != 1 || page.story().size() < 4) {
					throw new AssertionError("Ada's page: " + page);
				}
				context.waitTicks(3);
				HeartScreenClientTests.assertClean(context, "population page");
				HeartScreenClientTests.bookShot(context, "population_detail");

				// ---- hiring Ada: the building choice with the team effect (Farmhouse A has her friend Bram: Team +5%)
				HeartScreenClientTests.openTab(context, 1);
				context.runOnClient(mc -> {
					HeartScreenClientTests.screen(mc).selectVillager(ADA);
					HeartScreenClientTests.screen(mc).selectJob("farmer");
				});
				await(context, "the building choice", s -> s.actionLabels().stream().anyMatch(l -> l.contains("Team +5%")));
				List<String> bar = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).actionLabels());
				if (bar.size() != 3) throw new AssertionError("job, building and Assign: " + bar);
				context.waitTicks(3);
				HeartScreenClientTests.assertClean(context, "hire building choice");
				HeartScreenClientTests.bookShot(context, "hire_building_team");
				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(3);
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}
}
