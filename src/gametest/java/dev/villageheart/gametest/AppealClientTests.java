package dev.villageheart.gametest;

import dev.villageheart.appeal.VillageAppeal;
import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.appeal.AppealBook;
import dev.villageheart.core.heart.AppealLines;
import dev.villageheart.core.heart.AppealRow;
import dev.villageheart.core.heart.AppealView;
import dev.villageheart.core.heart.BuildingRow;
import dev.villageheart.core.heart.CaravanLines;
import dev.villageheart.core.heart.HeartBook;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.RowStatus;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.walk.WalkMaps;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 4 for the appeal lines of the Heart book (#134): a claimed Heart, a House with windows and some decoration, and a Storage joined to it
 * by a lit cobblestone path with flowers. The Village page before the first survey ("not scored yet"), after one ({@code appeal_village}), the
 * House's page ({@code appeal_house}); then both buildings turn invalid: the House's page has no score, and the alerts keep their room while
 * the village's score moves beside the word Today ({@code appeal_village_alerts}). Every number written is the server's. Run alone with
 * {@code -Dvillageheart.l4.only=appeal}.
 */
final class AppealClientTests {
	private AppealClientTests() {}

	static void appeal(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			TestServerContext srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set 3000");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			HeartScreen.recordLayout = true;
			try {
				build(context, srv, y);
				BlockPos storage = storage(y), house = house(y);
				openHeart(context, srv, y);

				// ---- the Village before the first survey: the House counts already, the village has no score
				await(context, "the House's average", s -> s.overview().appeal().houses() != AppealView.NOT_SCORED);
				AppealView before = HeartScreenClientTests.snapshot(context).overview().appeal();
				if (before.scored()) throw new AssertionError("the village should not be scored before a survey: " + before);
				written(context, "Appeal: not scored yet", true);
				written(context, "Scored at the next dawn", true);
				HeartScreenClientTests.assertClean(context, "the Village before the first survey");

				// ---- the survey a dawn would start, once the walk map is there
				survey(context, srv);
				AppealView view = HeartScreenClientTests.snapshot(context).overview().appeal();
				AppealView server = srv.computeOnServer(sv -> AppealView.of(book(sv)));
				if (!view.equals(server)) throw new AssertionError("the client shows " + view + ", the server has " + server);
				if (view.roads() != 100 || view.light() <= 0 || view.greenery() <= 0 || view.houses() <= 0) {
					throw new AssertionError("both buildings are on a lit path with flowers: " + view);
				}
				written(context, AppealLines.village(view).english(), true);
				for (CaravanLines.Text part : AppealLines.villageParts(view)) written(context, part.english(), true);
				HeartScreenClientTests.assertClean(context, "the Village with its appeal");
				HeartScreenClientTests.bookShot(context, "appeal_village");

				// ---- the House's page: its score, its band and its hint
				HeartScreenClientTests.openTab(context, HeartBook.TAB_BUILDINGS);
				HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).buildingRowCentre(house)));
				BuildingRow row = row(HeartScreenClientTests.snapshot(context), house);
				Optional<AppealRow> want = srv.computeOnServer(sv -> book(sv).house(at(sv, house)).map(AppealRow::of));
				if (want.isEmpty() || !row.appeal().equals(want)) throw new AssertionError("the House's appeal is " + row.appeal() + ", the server has " + want);
				List<CaravanLines.Text> lines = AppealLines.house(row);
				if (lines.size() != 2) throw new AssertionError("a score and a hint: " + lines);
				for (CaravanLines.Text l : lines) written(context, l.english(), true);
				HeartScreenClientTests.assertClean(context, "the House's page");
				HeartScreenClientTests.bookShot(context, "appeal_house");

				// ---- no torch: the House is invalid and its page has no score; a chest gone: the Storage is invalid too
				srv.runCommand("setblock 2 " + y + " 10 minecraft:air");
				srv.runCommand("setblock -8 " + y + " 7 minecraft:air");
				await(context, "two invalid buildings", s -> row(s, house).status() == RowStatus.INVALID && row(s, storage).status() == RowStatus.INVALID
						&& s.overview().appeal().houses() == AppealView.NOT_SCORED && s.overview().alerts().size() == 2);
				written(context, "Appeal", false);
				HeartScreenClientTests.assertClean(context, "the page of an invalid House");

				// ---- the Village with two alerts: both whole, the score beside Today
				HeartScreenClientTests.openTab(context, HeartBook.TAB_OVERVIEW);
				context.waitTicks(3);
				HeartSnapshot now = HeartScreenClientTests.snapshot(context);
				for (var alert : now.overview().alerts()) written(context, alert.text().english(), true);
				written(context, "more)", false);
				written(context, "Appeal " + now.overview().appeal().village(), true);
				written(context, "Roads", false);
				HeartScreenClientTests.assertClean(context, "the Village with two alerts");
				HeartScreenClientTests.bookShot(context, "appeal_village_alerts");

				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(5);
				srv.runCommand("gamerule advance_time true");
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}

	/** The markers of the Storage and the House of {@link #build}. */
	static BlockPos storage(int y) { return new BlockPos(-7, y + 2, 11); }

	static BlockPos house(int y) { return new BlockPos(0, y + 2, 12); }

	/** The scene, also of {@link MoodClientTests}: a claimed Heart, a valid Storage and a valid, scored House, joined by a lit path with flowers. */
	static void build(ClientGameTestContext context, TestServerContext srv, int y) {
		srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
		srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
		context.waitTicks(10);
		String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, y, 0),
				server.getPlayerList().getPlayers().get(0)).name());
		if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);

		// Storage: shell x -9..-5, two chests (it needs both). House: shell x -3..3, a bed, a torch, two windows, two flower pots.
		HeartScreenClientTests.room(srv, -9, y, 3, 3, "storage_marker");
		srv.runCommand("setblock -8 " + y + " 7 minecraft:chest");
		srv.runCommand("setblock -6 " + y + " 7 minecraft:chest");
		HeartScreenClientTests.room(srv, -3, y, 5, 4, "house_marker");
		srv.runCommand("setblock -2 " + y + " 7 minecraft:red_bed[facing=south,part=foot]");
		srv.runCommand("setblock -2 " + y + " 8 minecraft:red_bed[facing=south,part=head]");
		srv.runCommand("setblock 2 " + y + " 10 minecraft:torch");
		srv.runCommand("setblock 2 " + y + " 7 minecraft:flower_pot");
		srv.runCommand("setblock 1 " + y + " 7 minecraft:potted_poppy");
		srv.runCommand("setblock -3 " + (y + 1) + " 9 minecraft:glass");
		srv.runCommand("setblock 3 " + (y + 1) + " 9 minecraft:glass");
		// a cobblestone path from door to door, a torch and flowers beside it
		srv.runCommand("fill -7 " + (y - 1) + " 11 -7 " + (y - 1) + " 13 minecraft:cobblestone");
		srv.runCommand("fill -7 " + (y - 1) + " 13 0 " + (y - 1) + " 13 minecraft:cobblestone");
		srv.runCommand("fill 0 " + (y - 1) + " 12 0 " + (y - 1) + " 13 minecraft:cobblestone");
		srv.runCommand("setblock -4 " + y + " 14 minecraft:torch");
		srv.runCommand("fill -3 " + (y - 1) + " 14 0 " + (y - 1) + " 14 minecraft:grass_block");
		srv.runCommand("fill -3 " + y + " 14 0 " + y + " 14 minecraft:poppy");

		BlockPos storage = storage(y), house = house(y);
		String state = "";
		for (int i = 0; i < 200; i++) {
			state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), storage) + ","
					+ HeartScreenClientTests.marker(server.overworld(), house) + "," + book(server).house(at(server, house)).isPresent());
			if (state.equals("VALID,VALID,true")) break;
			context.waitTicks(1);
		}
		if (!state.equals("VALID,VALID,true")) throw new AssertionError("expected two green plaques and a scored House, got " + state);
	}

	/** Opens the Heart of {@link #build} with a real right-click. */
	static void openHeart(ClientGameTestContext context, TestServerContext srv, int y) {
		// stand south of the Heart, looking at it, and open it with a real right-click
		double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
		float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
		srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
		context.waitTicks(10);
		context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		context.waitForScreen(HeartScreen.class);
	}

	/** Runs the survey a dawn would start and waits until the open Heart screen has the village's score. */
	static void survey(ClientGameTestContext context, TestServerContext srv) {
		boolean mapped = false;
		int r = Balance.CLAIM_RADIUS / 4;
		for (int i = 0; i < 400 && !mapped; i++) {
			mapped = srv.computeOnServer(server -> WalkMaps.ensure(server.overworld(), -r, -r, r, r));
			context.waitTicks(1);
		}
		if (!mapped) throw new AssertionError("the walk map around the Heart was not built");
		srv.computeOnServer(server -> {
			VillageAppeal.start(server, VillageClaims.current(server).orElseThrow(), 0);
			return null;
		});
		await(context, "the village's score", s -> s.overview().appeal().scored());
	}

	static AppealBook book(net.minecraft.server.MinecraftServer server) { return VillageClaims.current(server).orElseThrow().appeal(); }

	static HeartLocation at(net.minecraft.server.MinecraftServer server, BlockPos pos) { return VillageClaims.locate(server.overworld(), pos); }

	private static BuildingRow row(HeartSnapshot s, BlockPos marker) {
		return s.buildings().stream().filter(b -> b.x() == marker.getX() && b.y() == marker.getY() && b.z() == marker.getZ()).findFirst()
				.orElseThrow(() -> new AssertionError("no building at " + marker + ": " + s.buildings()));
	}

	/** Waits until the client's snapshot passes, then three ticks more, so the page is drawn from it. */
	static void await(ClientGameTestContext context, String what, Predicate<HeartSnapshot> ok) {
		for (int i = 0; i < 400; i++) {
			if (ok.test(HeartScreenClientTests.snapshot(context))) {
				context.waitTicks(3);
				return;
			}
			context.waitTicks(1);
		}
		throw new AssertionError("timed out waiting for " + what + ": " + HeartScreenClientTests.snapshot(context).overview());
	}

	/** Whether the page has {@code text} on it: its lines joined, so a wrapped text is found whole. */
	static void written(ClientGameTestContext context, String text, boolean expected) {
		List<String> shown = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).textsShown());
		String page = String.join(" ", shown.stream().map(String::strip).toList());
		if (page.contains(text) != expected) throw new AssertionError("\"" + text + "\" should " + (expected ? "" : "not ") + "be on the page: " + shown);
	}
}
