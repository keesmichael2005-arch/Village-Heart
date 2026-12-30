package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.Balance;
import dev.villageheart.core.heart.HeartBook;
import dev.villageheart.core.history.HistoryRow;
import dev.villageheart.core.history.Series;
import dev.villageheart.core.history.VillageHistory;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Layer 4 for the Charts bookmark (#139): a claimed Heart with 120 seeded days (days 41 to 43 skipped, food days recorded only since day 60,
 * a raid, a siege and a death near the end), opened by a real right-click and a real click on its ribbon. Frames: {@code heart_charts_empty}
 * (before the first dawn), {@code heart_charts} (the four charts shown first, 30 days), {@code heart_charts_hover} (the mouse on the raid's day),
 * {@code heart_charts_all} (every number ticked, all days, scrolled to the end). Each is checked for cut-off text and writing off its page. Run
 * alone with {@code -Dvillageheart.l4.only=charts}.
 */
final class ChartsClientTests {
	private ChartsClientTests() {}

	private static final int LAST_DAY = 130, RAID_DAY = 120, SIEGE_DAY = 111, DEATH_DAY = 125;

	private static VillageHistory seeded() {
		List<HistoryRow> rows = new ArrayList<>();
		for (int d = 1; d <= LAST_DAY; d++) {
			if (d >= 41 && d <= 43) continue;
			Map<Series, Integer> v = new EnumMap<>(Series.class);
			v.put(Series.POPULATION, 4 + d / 8);
			v.put(Series.WORKERS, 1 + d / 11);
			if (d >= 60) v.put(Series.FOOD_DAYS, 30 + d % 13 * 4);
			v.put(Series.TREASURY, 40 + d * 9 % 170 + d);
			v.put(Series.BABIES, d % 9 == 0 ? 2 : 0);
			v.put(Series.WAGES, 1 + d / 11);
			v.put(Series.BIRTHS, d % 9 == 0 ? 1 : 0);
			v.put(Series.DEATHS, d == DEATH_DAY || d == RAID_DAY ? 2 : 0);
			v.put(Series.SETTLERS, d % 20 == 0 ? 1 : 0);
			v.put(Series.CARAVAN, d % 6 == 0 ? 24 : 0);
			v.put(Series.APPEAL, Math.min(100, 20 + d / 2));
			if (d >= 100) v.put(Series.MOOD, 45 + d % 20);
			rows.add(new HistoryRow(d, d == RAID_DAY, d == SIEGE_DAY, v));
		}
		return new VillageHistory(rows, Optional.of(new VillageHistory.Marks(0, 0, -1, -1)));
	}

	static void charts(ClientGameTestContext context) {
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
				srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
				srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
				context.waitTicks(10);
				String claim = srv.computeOnServer(server -> dev.villageheart.world.VillageClaims.claim(server.overworld(),
						new BlockPos(-2, y, 0), server.getPlayerList().getPlayers().get(0)).name());
				if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);

				// ---- before the first dawn: a line of text, no charts
				openCharts(context, srv, y, 0);
				HeartScreenClientTests.assertClean(context, "the Charts before the first dawn");
				HeartScreenClientTests.bookShot(context, "heart_charts_empty");
				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(5);

				// ---- 120 days: the four numbers shown first, 30 days
				srv.computeOnServer(server -> {
					dev.villageheart.world.VillageClaims.data(server).setHistory(seeded());
					return null;
				});
				openCharts(context, srv, y, Balance.HISTORY_DAYS);
				List<Series> shown = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartsShown());
				if (!shown.equals(List.of(Series.POPULATION, Series.WORKERS, Series.FOOD_DAYS, Series.TREASURY))) throw new AssertionError("shown first: " + shown);
				expectDays(context, Balance.HISTORY_RANGE_MIDDLE);
				HeartScreenClientTests.assertClean(context, "the Charts spread");
				// #133: with the mood there are twelve names, and all of them show without scrolling
				if (context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).maxScrollAmount()) != 0) throw new AssertionError("the names should fit on the left page");
				List<String> names = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).textsShown());
				if (!names.contains("Mood") || !names.contains(Integer.toString(45 + LAST_DAY % 20))) throw new AssertionError("Mood and its number should be written: " + names);
				HeartScreenClientTests.bookShot(context, "heart_charts");

				// ---- the mouse on the raid's day: its number, and its values on the left page
				int raid = Balance.HISTORY_RANGE_MIDDLE - 1 - (LAST_DAY - RAID_DAY);
				move(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartDayPoint(raid)));
				long day = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartHoveredDay());
				if (day != RAID_DAY) throw new AssertionError("the mouse is on day " + RAID_DAY + ", the charts say " + day);
				String treasury = Integer.toString(40 + RAID_DAY * 9 % 170 + RAID_DAY);
				List<String> texts = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).textsShown());
				if (!texts.contains("Day " + RAID_DAY) || !texts.contains(treasury)) throw new AssertionError("day " + RAID_DAY + " and " + treasury + " should be written: " + texts);
				HeartScreenClientTests.assertClean(context, "the Charts with the mouse on a day");
				context.takeScreenshot("heart_charts_hover");

				// ---- a click on a name hides its chart, another shows it again
				clickName(context, Series.WORKERS);
				if (context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartsShown()).contains(Series.WORKERS)) throw new AssertionError("Workers should be hidden");
				clickName(context, Series.WORKERS);

				// ---- 7 days, then all of them
				pressRange(context, 0);
				expectDays(context, Balance.HISTORY_RANGE_SHORT);
				HeartScreenClientTests.assertClean(context, "the Charts over 7 days");
				pressRange(context, 2);
				expectDays(context, Balance.HISTORY_DAYS);

				// ---- every number ticked: more charts than fit, so the right page scrolls
				for (Series s : Series.values()) if (!s.shownFirst()) clickName(context, s);
				int n = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartsShown().size());
				if (n != Series.values().length) throw new AssertionError("every number should be shown, " + n + " are");
				move(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartDayPoint(60)));
				for (int i = 0; i < Series.values().length; i++) {
					HeartScreenClientTests.assertClean(context, "the Charts scrolled by " + i);
					context.getInput().scroll(-1);
					context.waitTicks(2);
				}
				HeartScreenClientTests.assertClean(context, "the Charts scrolled to the end");
				HeartScreenClientTests.bookShot(context, "heart_charts_all");

				context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(5);
				srv.runCommand("gamerule advance_time true");
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
	}

	/** Opens the Heart with a real right-click and the Charts with a real click on the ribbon, and waits for the server's {@code days} rows. */
	private static void openCharts(ClientGameTestContext context, TestServerContext srv, int y, int days) {
		double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
		float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
		srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
		context.waitTicks(10);
		context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		context.waitForScreen(HeartScreen.class);
		context.waitTicks(5);
		int early = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartDaysRecorded());
		if (early != -1) throw new AssertionError("no history should come before the Charts are opened, got " + early + " days");
		HeartScreenClientTests.openTab(context, HeartBook.TAB_CHARTS);
		int got = -1;
		for (int i = 0; i < 100 && got != days; i++) {
			context.waitTicks(1);
			got = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartDaysRecorded());
		}
		if (got != days) throw new AssertionError("expected " + days + " days of history, got " + got);
		context.waitTicks(3);
	}

	private static void expectDays(ClientGameTestContext context, int want) {
		int now = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartDaysShown());
		if (now != want) throw new AssertionError("the charts should show " + want + " days, they show " + now);
	}

	private static void move(ClientGameTestContext context, int[] gui) {
		int[] px = context.computeOnClient(mc -> {
			var w = mc.getWindow();
			return new int[] {gui[0] * w.getScreenWidth() / w.getGuiScaledWidth(), gui[1] * w.getScreenHeight() / w.getGuiScaledHeight()};
		});
		context.getInput().setCursorPos(px[0], px[1]);
		context.waitTicks(3);
	}

	/** A real click on the number's row, scrolled into view first. */
	private static void clickName(ClientGameTestContext context, Series s) {
		for (int i = 0; i < Series.values().length && !context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartNameVisible(s)); i++) {
			move(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartListCentre()));
			context.getInput().scroll(-1);
			context.waitTicks(2);
		}
		boolean before = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartsShown().contains(s));
		HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartNameCentre(s)));
		boolean after = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartsShown().contains(s));
		if (before == after) throw new AssertionError("the click on " + s + " changed nothing");
		if (!context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartNameVisible(Series.WORKERS))) scrollListUp(context);
	}

	private static void scrollListUp(ClientGameTestContext context) {
		move(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).chartListCentre()));
		context.getInput().scroll(Series.values().length);
		context.waitTicks(2);
	}

	/** A real click on the 7 days (0), 30 days (1) or All (2) button. */
	private static void pressRange(ClientGameTestContext context, int i) {
		HeartScreenClientTests.clickAt(context, context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).actionCentre(i)));
	}
}
