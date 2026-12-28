package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.heart.HeartBook;
import dev.villageheart.core.heart.HeartBook.Bookmark;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.Trait;
import dev.villageheart.core.people.Traits;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.worker.HireResult;
import dev.villageheart.worker.Workers;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.StreamSupport;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 4 for the Heart as a book (#148): a seeded village (a Storage with goods, a Farmhouse, a hired farmer and two villagers with a
 * page in the book), opened by a real right-click, and every bookmark opened by a real click on its ribbon. One frame per bookmark:
 * {@code heart_book_village}, {@code heart_book_people_empty} (nobody chosen: the bigger sketch, #155), {@code heart_book_people} (Ada's page open), {@code heart_book_buildings} (the Farmhouse chosen),
 * {@code heart_book_stores}, {@code heart_book_market}, {@code heart_book_members} (the Owner chosen), {@code heart_book_guide} (a task
 * chosen), {@code heart_book_charts} (before the first dawn). Each spread is checked for cut-off text, writing off its page or on its title row's art, and its title (#155). Ctrl+1 turns back to the Village. Run alone with
 * {@code -Dvillageheart.l4.only=book}.
 */
final class HeartBookClientTests {
	private HeartBookClientTests() {}

	private static final UUID FARMER = new UUID(0x1480, 1), ADA = new UUID(0x1480, 2), BOB = new UUID(0x1480, 3);

	static void bookmarks(ClientGameTestContext context) {
		boolean peopleLive = dev.villageheart.people.PeopleSwitch.live;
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
				if (size[0] != 427 || size[1] != 240) throw new AssertionError("the book is checked on a 427 x 240 GUI, the window gives " + size[0] + " x " + size[1]);

				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				final int fy = y;
				String claim = srv.computeOnServer(server -> dev.villageheart.world.VillageClaims.claim(server.overworld(),
						new BlockPos(-2, fy, 0), server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);

				// Storage: shell x -9..-5, two chests with goods. Farmhouse: shell x -3..3, composter, torch, chest.
				HeartScreenClientTests.room(srv, -9, y, 3, 3, "storage_marker");
				srv.runCommand("setblock -8 " + y + " 7 minecraft:chest");
				srv.runCommand("setblock -6 " + y + " 7 minecraft:chest");
				HeartScreenClientTests.room(srv, -3, y, 5, 4, "farmhouse_marker");
				srv.runCommand("setblock -2 " + y + " 7 minecraft:composter");
				srv.runCommand("setblock 0 " + y + " 10 minecraft:torch");
				srv.runCommand("setblock 2 " + y + " 10 minecraft:chest");
				context.waitTicks(2);
				srv.runCommand("item replace block -8 " + y + " 7 container.0 with minecraft:oak_log 64");
				srv.runCommand("item replace block -8 " + y + " 7 container.1 with minecraft:cobblestone 48");
				srv.runCommand("item replace block -6 " + y + " 7 container.0 with minecraft:bread 20");
				srv.runCommand("item replace block -6 " + y + " 7 container.1 with minecraft:wheat_seeds 12");
				srv.runCommand("item replace block -6 " + y + " 7 container.2 with minecraft:iron_ingot 5");

				HeartScreenClientTests.summon(srv, FARMER, "Bram", 4, y, 3);
				HeartScreenClientTests.summon(srv, ADA, "Ada", 5, y, 4);
				HeartScreenClientTests.summon(srv, BOB, "Bob", 6, y, 3);

				BlockPos storageMarker = new BlockPos(-7, y + 2, 11), farmMarker = new BlockPos(0, y + 2, 12);
				String state = "";
				for (int i = 0; i < 200; i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), storageMarker) + ","
							+ HeartScreenClientTests.marker(server.overworld(), farmMarker));
					if (state.equals("VALID,VALID")) break;
					context.waitTicks(1);
				}
				if (!state.equals("VALID,VALID")) throw new AssertionError("expected two green plaques, got " + state);
				String hired = srv.computeOnServer(server -> {
					HireResult r = Workers.hire(server.overworld(), server.overworld().getEntity(FARMER), JobType.FARMER, Optional.empty());
					return r.toString();
				});
				if (!hired.startsWith("Hired")) throw new AssertionError("the hire failed: " + hired);
				// Ada's page: traits, a friend and a dislike, a short story
				srv.computeOnServer(server -> {
					long day = PeopleBook.day(server);
					PeopleBook.update(server, p -> {
						People b = p.start(day - 4);
						b = b.see(FARMER, "Bram", day - 4, true).see(ADA, "Ada", day - 4, true).see(BOB, "Bob", day - 2, false);
						b = b.withTraits(FARMER, Traits.of(Trait.HARD_WORKER, Trait.CHATTY)).withTraits(ADA, Traits.of(Trait.QUICK_LEARNER, Trait.SHY))
								.withTraits(BOB, Traits.of(Trait.LAZY, Trait.NIGHT_OWL));
						b = b.withScore(ADA, FARMER, 42, day).withScore(ADA, BOB, -35, day);
						return b.tell(ADA, StoryEntry.of(StoryKind.NEW_FRIEND, day - 3, "Bram")).tell(ADA, StoryEntry.of(StoryKind.NEW_DISLIKE, day - 1, "Bob"));
					});
					return null;
				});
				context.waitTicks(20);

				// stand south of the Heart, looking at it, and open it with a real right-click
				double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
				float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
				srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
				context.waitTicks(10);
				sp.getClientWorld().waitForChunksRender();
				context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
				context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				context.waitTicks(5);

				// ---- Village: the book opens on it
				int open = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).currentTab());
				if (open != HeartBook.TAB_OVERVIEW) throw new AssertionError("the book should open on the Village, opened tab " + open);
				shot(context, Bookmark.VILLAGE);

				// ---- People: everyone on the left; with nobody chosen the right page shows the bigger sketch (#155), then Ada's page
				turnTo(context, Bookmark.PEOPLE);
				await(context, "Ada in the list", s -> s.personRowCentre(ADA) != null);
				context.waitTicks(3);
				if (!context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).bigSketchShown())) {
					throw new AssertionError("People with nobody chosen should show the bigger sketch on its right page");
				}
				HeartScreenClientTests.assertClean(context, "the people spread with nobody chosen");
				HeartScreenClientTests.bookShot(context, "heart_book_people_empty");
				HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).personRowCentre(ADA)));
				await(context, "Ada's page", s -> s.shownPage() != null && !s.shownPage().friends().isEmpty());
				shot(context, Bookmark.PEOPLE);

				// ---- Buildings: the Farmhouse chosen
				turnTo(context, Bookmark.BUILDINGS);
				BlockPos farm = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).getMenu().snapshot().buildings().stream()
						.filter(b -> b.typeId().equals("farmhouse")).map(b -> new BlockPos(b.x(), b.y(), b.z())).findFirst().orElseThrow());
				HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).buildingRowCentre(farm)));
				shot(context, Bookmark.BUILDINGS);

				// ---- Stores, Market
				turnTo(context, Bookmark.STORES);
				shot(context, Bookmark.STORES);
				turnTo(context, Bookmark.MARKET);
				shot(context, Bookmark.MARKET);
				// #155 (Kees, 2026-12-21: "the market one has words cut off"): the caravan's lines are written whole, in the forms chosen by
				// the default font's width table, and that table is the real font's, glyph by glyph
				String mismatch = context.computeOnClient(mc -> {
					for (char c = 32; c < 127; c++) {
						int real = mc.font.width(String.valueOf(c)), table = dev.villageheart.core.heart.BookFont.width(c);
						if (real != table) return "'" + c + "' is " + real + " px in the font, " + table + " in BookFont";
					}
					char x = dev.villageheart.core.heart.BookFont.TIMES;
					if (mc.font.width(String.valueOf(x)) != dev.villageheart.core.heart.BookFont.width(x)) {
						return "'×' is " + mc.font.width(String.valueOf(x)) + " px in the font, " + dev.villageheart.core.heart.BookFont.width(x) + " in BookFont";
					}
					return "";
				});
				if (!mismatch.isEmpty()) throw new AssertionError(mismatch);
				List<String> caravan = context.computeOnClient(mc -> {
					List<String> out = new java.util.ArrayList<>();
					for (var l : dev.villageheart.core.heart.CaravanLines.of(HeartScreenClientTests.screen(mc).getMenu().snapshot().trade())) {
						var form = dev.villageheart.core.heart.CaravanLines.choose(l.forms(), t -> dev.villageheart.core.heart.BookFont.width(t.english()),
								dev.villageheart.core.heart.CaravanLines.room());
						out.add(form.english());
					}
					return out;
				});
				List<String> written = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).textsShown());
				for (String line : caravan) if (!written.contains(line)) throw new AssertionError("the Market should write \"" + line + "\" whole: " + written);

				// ---- Members: the Owner chosen
				turnTo(context, Bookmark.MEMBERS);
				UUID me = context.computeOnClient(mc -> mc.player.getUUID());
				HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).memberRowCentre(me)));
				shot(context, Bookmark.MEMBERS);

				// ---- Guide: a task chosen, its steps and recipe on the right
				turnTo(context, Bookmark.GUIDE);
				HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).guideRowCentre("blank_marker")));
				String chosen = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).selectedGuide());
				if (!chosen.equals("blank_marker")) throw new AssertionError("the click chose " + chosen);
				shot(context, Bookmark.GUIDE);

				// ---- Charts (#139): no dawn yet, so its one line of text; the charts themselves are in ChartsClientTests
				turnTo(context, Bookmark.CHARTS);
				await(context, "the history", s -> s.chartDaysRecorded() == 0);
				shot(context, Bookmark.CHARTS);

				// ---- Ctrl+1 turns back to the Village; Ctrl+2 to People, where the page stays open
				context.getInput().holdControl();
				context.getInput().pressKey(GLFW.GLFW_KEY_1);
				context.getInput().releaseControl();
				context.waitTicks(2);
				int back = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).currentTab());
				if (back != HeartBook.TAB_OVERVIEW) throw new AssertionError("Ctrl+1 should open the Village, opened tab " + back);
				context.getInput().holdControl();
				context.getInput().pressKey(GLFW.GLFW_KEY_2);
				context.getInput().releaseControl();
				context.waitTicks(2);
				int people = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).currentTab());
				if (HeartBook.of(people) != Bookmark.PEOPLE) throw new AssertionError("Ctrl+2 should open People, opened tab " + people);
				if (context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).shownPage()) == null) throw new AssertionError("Ada's page should stay open");

				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(5);
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
				// Quiesce before the world closes (docs/TESTING.md, NetworkSynchronizer)
				boolean removed = false;
				for (int i = 0; i < 100 && !removed; i++) {
					context.waitTicks(1);
					boolean serverNone = srv.computeOnServer(server -> server.overworld().getEntities(EntityType.VILLAGER, e -> true).isEmpty());
					boolean clientNone = context.computeOnClient(mc -> StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
							.noneMatch(e -> e.getType() == EntityType.VILLAGER));
					removed = serverNone && clientNone;
				}
				if (!removed) throw new AssertionError("villagers were still present 100 ticks after the kill");
				context.waitTicks(2);
			} finally {
				HeartScreen.recordLayout = false;
				dev.villageheart.people.PeopleSwitch.live = peopleLive;
			}
		}
	}

	/** A real click on the bookmark's ribbon; the book must show that bookmark. */
	private static void turnTo(ClientGameTestContext context, Bookmark b) {
		HeartScreenClientTests.openTab(context, b.tab());
		int now = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).currentTab());
		if (HeartBook.of(now) != b) throw new AssertionError("the " + b + " ribbon opened tab " + now);
	}

	/**
	 * The spread is clean (nothing cut off, nothing off its page, nothing on its title row's art), its title row shows its title (#155: the
	 * village's name on the Village, the bookmark's name on the others), then its frame.
	 */
	private static void shot(ClientGameTestContext context, Bookmark b) {
		context.waitTicks(3);
		HeartScreenClientTests.assertClean(context, "the " + b.id() + " spread");
		String title = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).titleShown());
		String want = context.computeOnClient(mc -> b == Bookmark.VILLAGE
				? net.minecraft.network.chat.Component.translatable("gui.villageheart.heart.overview.title",
						HeartScreenClientTests.screen(mc).getMenu().snapshot().overview().ownerName()).getString()
				: net.minecraft.network.chat.Component.translatable("gui.villageheart.heart." + b.titleKey()).getString());
		String[] parts = HeartBook.initial(want); // the first letter is written upper case
		want = parts[0] + parts[1];
		if (!title.equals(want)) throw new AssertionError("the " + b.id() + " spread's title row reads \"" + title + "\", not \"" + want + "\"");
		// #155: the page's main action is a red ribbon banner, the other buttons stay parchment
		String main = switch (b) {
			case VILLAGE -> "deposit_all";
			case PEOPLE -> "assign";
			case BUILDINGS -> "check_now";
			case MARKET -> "trade.btn.order";
			default -> null;
		};
		java.util.List<String> banners = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).bannerLabels());
		java.util.List<String> wantBanners = main == null ? java.util.List.of()
				: java.util.List.of(net.minecraft.network.chat.Component.translatable("gui.villageheart.heart." + main).getString());
		if (!banners.equals(wantBanners)) throw new AssertionError("the " + b.id() + " spread's ribbon banners are " + banners + ", not " + wantBanners);
		HeartScreenClientTests.bookShot(context, "heart_book_" + b.id());
	}

	private static void await(ClientGameTestContext context, String what, java.util.function.Predicate<HeartScreen> ok) {
		for (int i = 0; i < 200; i++) {
			if (context.computeOnClient(mc -> ok.test(HeartScreenClientTests.screen(mc)))) return;
			context.waitTicks(1);
		}
		throw new AssertionError("timed out waiting for " + what);
	}
}
