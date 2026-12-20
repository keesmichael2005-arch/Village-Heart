package dev.villageheart.gametest;

import dev.villageheart.client.heart.HeartScreen;
import dev.villageheart.core.Tier;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.StockLine;
import dev.villageheart.core.market.Reserves;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.market.Markets;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Layer 4 for the market (M22, T-L4-1; #91): the Stockpile tab with a merchant and the last caravan's emeralds. A real claim at the VILLAGE tier, a real Market
 * with a stall and a Storage with cobblestone, cooked beef and wheat, a real hire; the shot is taken after the first sale. The reserve
 * buttons are used through the UI.
 */
final class MarketClientTests {
	private MarketClientTests() {}

	private static final UUID MERCHANT = new UUID(0, 22);

	/** The last caravan's result, as a return would leave it (#91: the merchant sells on caravan trips, not at the stall). */
	static void lastTrip(TestServerContext srv, int emeralds) {
		srv.computeOnServer(server -> {
			var s = dev.villageheart.market.Caravans.state(server);
			VillageClaims.data(server).setCaravan(s.withLastResult(Optional.of(new dev.villageheart.core.market.TripResult(1, 64, emeralds, List.of(), 0, false, true, List.of()))));
			return null;
		});
	}

	private static StockLine line(HeartSnapshot s, String id) {
		return s.stock().items().stream().filter(l -> l.itemId().equals(id)).findFirst().orElse(null);
	}

	static void stockpileReserves(ClientGameTestContext context) {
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
				srv.computeOnServer(server -> {
					VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
					return null;
				});

				// Storage (x -9..-5, two chests): 200 cobblestone, 40 cooked beef, 30 wheat
				HeartScreenClientTests.room(srv, -9, y, 3, 3, "storage_marker");
				srv.runCommand("setblock -8 " + y + " 7 minecraft:chest");
				srv.runCommand("setblock -6 " + y + " 7 minecraft:chest");
				// Market (x -3..3): one stall, a chest, a torch
				HeartScreenClientTests.room(srv, -3, y, 5, 4, "market_marker");
				srv.runCommand("setblock -2 " + y + " 7 villageheart:market_stall");
				srv.runCommand("setblock 2 " + y + " 10 minecraft:chest");
				srv.runCommand("setblock 0 " + y + " 10 minecraft:torch");
				context.waitTicks(2);
				srv.runCommand("item replace block -8 " + y + " 7 container.0 with minecraft:cobblestone 64");
				srv.runCommand("item replace block -8 " + y + " 7 container.1 with minecraft:cobblestone 64");
				srv.runCommand("item replace block -8 " + y + " 7 container.2 with minecraft:cobblestone 64");
				srv.runCommand("item replace block -8 " + y + " 7 container.3 with minecraft:cobblestone 8");
				srv.runCommand("item replace block -8 " + y + " 7 container.4 with minecraft:cooked_beef 40");
				srv.runCommand("item replace block -8 " + y + " 7 container.5 with minecraft:wheat 30");

				BlockPos[] markers = {new BlockPos(-7, y + 2, 11), new BlockPos(0, y + 2, 12)};
				String state = "";
				for (int i = 0; i < 250; i++) {
					state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), markers[0]) + ","
							+ HeartScreenClientTests.marker(server.overworld(), markers[1]));
					if (state.equals("VALID,VALID")) break;
					context.waitTicks(1);
				}
				if (!state.equals("VALID,VALID")) throw new AssertionError("expected two green plaques, got " + state);

				// #91: the caravan clock already counts today, so hiring does not start a prep day that moves the surplus into the Market
				// chest; the tab shows what the next caravan would take (time does not advance in this test)
				srv.computeOnServer(server -> {
					var c = dev.villageheart.market.Caravans.state(server);
					long day = Math.floorDiv(server.overworld().getDayTime(), (long) dev.villageheart.core.Balance.DAY_TICKS);
					VillageClaims.data(server).setCaravan(c.withClock(new dev.villageheart.core.market.CaravanClock(
							dev.villageheart.core.market.CaravanClock.Phase.IDLE, day, 0, 0)));
					return null;
				});
				srv.runCommand("summon minecraft:villager -1 " + y + " 8 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(MERCHANT) + ",CustomName:\"Mara\"}");
				String hired = srv.computeOnServer(server -> dev.villageheart.worker.Workers.hire(server.overworld(),
						server.overworld().getEntity(MERCHANT), JobType.MERCHANT, Optional.empty()).toString());
				if (!hired.startsWith("Hired")) throw new AssertionError("the hire failed: " + hired);
				srv.computeOnServer(server -> dev.villageheart.economy.Treasury.set(server, 5));

				lastTrip(srv, 7);
				context.waitTicks(20);

				double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
				float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
				srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
				context.waitTicks(10);
				sp.getClientWorld().waitForChunksRender();
				context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				HeartScreenClientTests.openTab(context, 3);
				HeartSnapshot s = null;
				for (int i = 0; i < 100; i++) {
					context.waitTicks(1);
					s = HeartScreenClientTests.snapshot(context);
					StockLine cobble = line(s, "minecraft:cobblestone");
					if (s.stock().soldToday() >= 1 && cobble != null && cobble.forSale() > 0) break;
				}
				StockLine cobble = line(s, "minecraft:cobblestone"), wheat = line(s, "minecraft:wheat"), beef = line(s, "minecraft:cooked_beef");
				if (s.stock().soldToday() < 1 || cobble == null || cobble.forSale() <= 0) throw new AssertionError("the tab shows no sale: " + s.stock());
				if (wheat == null || wheat.forSale() != 0) throw new AssertionError("wheat is below the item reserve: " + wheat);
				if (beef == null || beef.forSale() <= 0) throw new AssertionError("cooked beef is above the food reserve: " + beef);
				if (s.stock().merchants() != 1) throw new AssertionError("one merchant: " + s.stock().merchants());
				context.waitTicks(3);
				HeartScreenClientTests.assertClean(context, "stockpile tab with a market");
				List<String> bar = context.computeOnClient(mc -> HeartScreenClientTests.screen(mc).actionLabels());
				if (!bar.equals(List.of("-", "+", "-16", "+16"))) throw new AssertionError("the reserve bar should have four buttons: " + bar);
				HeartScreenClientTests.bookShot(context, "market_stockpile");

				// the buttons: items +16 -> 80, food -1 -> 2 days
				context.clickScreenButton("gui.villageheart.heart.reserve.items_more");
				boolean set = false;
				for (int i = 0; i < 200 && !set; i++) {
					context.waitTicks(1);
					set = srv.computeOnServer(server -> Markets.state(server).reserves().itemReserve() == 80);
				}
				if (!set) throw new AssertionError("the item reserve did not become 80: " + srv.computeOnServer(server -> Markets.state(server).reserves()));
				for (int i = 0; i < 60; i++) {
					context.waitTicks(1);
					s = HeartScreenClientTests.snapshot(context);
					if (s.stock().reserves().itemReserve() == 80) break;
				}
				if (s.stock().reserves().itemReserve() != 80) throw new AssertionError("the screen did not get the new reserve: " + s.stock().reserves());
				cobble = line(s, "minecraft:cobblestone");
				long expect = Math.max(0, cobble.count() - 80);
				if (cobble.forSale() != expect) throw new AssertionError("cobblestone for sale " + cobble.forSale() + ", expected " + expect + " of " + cobble.count() + " in the same snapshot");
				context.clickScreenButton("gui.villageheart.heart.reserve.food_less");
				set = false;
				for (int i = 0; i < 200 && !set; i++) {
					context.waitTicks(1);
					set = srv.computeOnServer(server -> Markets.state(server).reserves().equals(new Reserves(2, 80)));
				}
				if (!set) throw new AssertionError("the food reserve did not become 2 days");
				context.waitTicks(5);
				HeartScreenClientTests.assertClean(context, "stockpile tab after the buttons");
				context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
				context.waitTicks(3);
				srv.runCommand("gamerule advance_time true");
				srv.runCommand("kill @e[type=minecraft:villager]");
			} finally {
				HeartScreen.recordLayout = false;
			}
		}
		dev.villageheart.worker.WorkerSystem.clearOrphanExemptionsForTest();
	}

	/**
	 * The Trade tab (#91, step 7): a real Market and Storage, a hired merchant and a prep day (the caravan clock runs at the first tick after
	 * work start), one export rule and one order set through the server; the screenshot {@code trade_tab}. Run alone with
	 * {@code -Dvillageheart.l4.only=trade}.
	 */
	static void tradeTab(ClientGameTestContext context) { tradeTab(context, false); }

	/**
	 * The contracts on the Trade tab (#91, phase 2, step 10): the same scene, one town's contract accepted and one posted (wheat at today's
	 * price) through the server, the right column switched to the contracts; the screenshot {@code trade_contracts}. Run alone with
	 * {@code -Dvillageheart.l4.only=contracts}.
	 */
	static void tradeContracts(ClientGameTestContext context) { tradeTab(context, true); }

	/**
	 * This cycle's town events, set after the prep day rolled its own: a glut of cobblestone (in Storage: Sale, ▼), a shortage of oak logs
	 * (In demand, ▲) and a glut of one listed good, whose listing is priced at the sale the way the prep day prices a listing (the cost at the
	 * living price), so both shots show the living-price signs whatever the seed rolled.
	 */
	private static void livingPriceSigns(TestServerContext srv) {
		String done = srv.computeOnServer(server -> {
			var s = dev.villageheart.market.Caravans.state(server);
			var listings = s.listings().listings();
			dev.villageheart.core.market.Listing pick = null;
			for (int i = 1; i < Math.min(5, listings.size()) && pick == null; i++) {
				if (!listings.get(i).item().equals("minecraft:oak_log")) pick = listings.get(i);
			}
			if (pick == null) return "no listing to put on sale: " + listings;
			double glut = dev.villageheart.core.Balance.CARAVAN_GLUT_MIN, shortage = dev.villageheart.core.Balance.CARAVAN_SHORTAGE_MIN;
			var glutKind = dev.villageheart.core.market.TownEvent.Kind.GLUT;
			List<dev.villageheart.core.market.TownEvent> events = new java.util.ArrayList<>(List.of(
					new dev.villageheart.core.market.TownEvent("Saltmere", "minecraft:cobblestone", glutKind, glut),
					new dev.villageheart.core.market.TownEvent("Ironvale", "minecraft:oak_log", dev.villageheart.core.market.TownEvent.Kind.SHORTAGE, shortage)));
			if (!pick.item().equals("minecraft:cobblestone")) events.add(new dev.villageheart.core.market.TownEvent(pick.town(), pick.item(), glutKind, glut));
			var before = s.prices();
			var sale = new dev.villageheart.core.market.LivingPrices(before.cycle(), before.pressure(), before.pressureThen(), events, List.of());
			final var target = pick;
			int price = (int) Math.max(1, Math.ceil(target.price() * sale.townFactor(target.item()) / before.townFactor(target.item()) - 1e-9));
			var relisted = listings.stream().map(l -> l.id() == target.id() ? new dev.villageheart.core.market.Listing(l.id(), l.town(), l.item(), l.count(), price) : l).toList();
			VillageClaims.data(server).setCaravan(s.withPrices(sale).withListings(new dev.villageheart.core.market.TownListings(s.listings().cycle(), relisted)));
			return "ok";
		});
		if (!done.equals("ok")) throw new AssertionError(done);
	}

	private static void tradeTab(ClientGameTestContext context, boolean contracts) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			var srv = sp.getServer();
			int y = srv.computeOnServer(server -> server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
			srv.runCommand("time set 500");
			srv.runCommand("gamerule advance_time false");
			srv.runCommand("weather clear");
			srv.runCommand("difficulty peaceful");
			srv.runCommand("gamemode creative @a");
			srv.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			srv.runCommand("setblock 0 " + y + " 0 minecraft:bell");
			srv.runCommand("setblock -2 " + y + " 0 villageheart:village_heart");
			context.waitTicks(10);
			final int fy = y;
			String claim = srv.computeOnServer(server -> VillageClaims.claim(server.overworld(), new BlockPos(-2, fy, 0),
					server.getPlayerList().getPlayers().get(0)).name());
			if (!claim.equals("CLAIMED")) throw new AssertionError("the claim failed: " + claim);
			srv.computeOnServer(server -> {
				VillageClaims.data(server).update(v -> v.withTier(Tier.VILLAGE));
				return null;
			});
			HeartScreenClientTests.room(srv, -9, y, 3, 3, "storage_marker");
			srv.runCommand("setblock -8 " + y + " 7 minecraft:chest");
			srv.runCommand("setblock -6 " + y + " 7 minecraft:chest");
			HeartScreenClientTests.room(srv, -3, y, 5, 4, "market_marker");
			srv.runCommand("setblock -2 " + y + " 7 villageheart:market_stall");
			srv.runCommand("setblock 2 " + y + " 10 minecraft:chest");
			srv.runCommand("setblock 0 " + y + " 10 minecraft:torch");
			context.waitTicks(2);
			String[] goods = {"cobblestone 64", "cobblestone 64", "cobblestone 64", "oak_log 64", "oak_log 40", "wheat 50", "sand 30", "iron_ingot 12",
					"cooked_beef 40", "glass 20", "iron_sword 1"};
			for (int i = 0; i < goods.length; i++) srv.runCommand("item replace block -8 " + y + " 7 container." + i + " with minecraft:" + goods[i]);
			BlockPos[] markers = {new BlockPos(-7, y + 2, 11), new BlockPos(0, y + 2, 12)};
			String state = "";
			for (int i = 0; i < 250; i++) {
				state = srv.computeOnServer(server -> HeartScreenClientTests.marker(server.overworld(), markers[0]) + ","
						+ HeartScreenClientTests.marker(server.overworld(), markers[1]));
				if (state.equals("VALID,VALID")) break;
				context.waitTicks(1);
			}
			if (!state.equals("VALID,VALID")) throw new AssertionError("expected two green plaques, got " + state);
			srv.runCommand("summon minecraft:villager -1 " + y + " 8 {PersistenceRequired:1b,UUID:" + HeartScreenClientTests.uuid(MERCHANT) + ",CustomName:\"Mara\"}");
			String hired = srv.computeOnServer(server -> dev.villageheart.worker.Workers.hire(server.overworld(),
					server.overworld().getEntity(MERCHANT), JobType.MERCHANT, Optional.empty()).toString());
			if (!hired.startsWith("Hired")) throw new AssertionError("the hire failed: " + hired);
			srv.computeOnServer(server -> dev.villageheart.economy.Treasury.set(server, 40));
			// the start of work: the caravan has its prep day (the chest fills, the towns list their goods)
			srv.runCommand("time set 1500");
			boolean prep = false;
			for (int i = 0; i < 100 && !prep; i++) {
				context.waitTicks(1);
				prep = srv.computeOnServer(server -> dev.villageheart.market.Caravans.state(server).clock().phase() == dev.villageheart.core.market.CaravanClock.Phase.PREP
						&& !dev.villageheart.market.Caravans.state(server).listings().listings().isEmpty());
			}
			if (!prep) throw new AssertionError("no prep day");
			livingPriceSigns(srv);
			srv.computeOnServer(server -> {
				dev.villageheart.market.Caravans.setRule(server, "minecraft:sand", dev.villageheart.core.market.ExportRule.NEVER);
				var first = dev.villageheart.market.Caravans.state(server).listings().listings().get(0);
				dev.villageheart.market.Caravans.toggleListing(server, first.id());
				return null;
			});
			srv.computeOnServer(server -> {
				var s = dev.villageheart.market.Caravans.state(server);
				VillageClaims.data(server).setCaravan(s.withLastResult(Optional.of(new dev.villageheart.core.market.TripResult(3, 136, 6, List.of(
						new dev.villageheart.core.market.Listing(9, "Ashford", "minecraft:glass", 32, 2)), 2, false, true, List.of(), contracts ? 12 : 0, 0,
						contracts ? 24 : 0))));
				return null;
			});
			if (contracts) {
				String done = srv.computeOnServer(server -> {
					var offers = dev.villageheart.market.Caravans.state(server).contracts().offers();
					if (offers.size() != 3) return "offers: " + offers.size();
					if (!dev.villageheart.market.Caravans.acceptContract(server, offers.get(0).id())) return "accept failed";
					double price = dev.villageheart.market.Caravans.priceNow(server, "minecraft:wheat");
					int held = (int) Math.max(1, Math.ceil(32 * price));
					if (!dev.villageheart.market.Caravans.postContract(server, "minecraft:wheat", 32, held, 2)) return "post wheat failed";
					if (!dev.villageheart.market.Caravans.postContract(server, "minecraft:diamond", 3, 12, 3)) return "post diamonds failed";
					return "ok";
				});
				if (!done.equals("ok")) throw new AssertionError("the contracts: " + done);
			}
			double eyeY = y + 1.62, targetY = y + 0.5, pz = 3.5;
			float pitch = (float) -Math.toDegrees(Math.atan2(targetY - eyeY, pz - 0.5));
			srv.runCommand("tp @a -1.5 " + y + " " + pz + " 180 " + pitch);
			context.waitTicks(10);
			sp.getClientWorld().waitForChunksRender();
			HeartScreen.recordLayout = true;
			try {
				context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				context.waitForScreen(HeartScreen.class);
				HeartScreenClientTests.openTab(context, HeartScreen.TAB_TRADE);
				HeartSnapshot s = null;
				for (int i = 0; i < 100; i++) {
					context.waitTicks(1);
					s = HeartScreenClientTests.snapshot(context);
					if (!s.trade().prices().isEmpty() && !s.trade().offers().isEmpty() && s.trade().last().trip() == 3) break;
				}
				if (s.trade().prices().isEmpty() || s.trade().offers().isEmpty()) throw new AssertionError("the Trade tab is empty: " + s.trade());
				if (s.trade().phase() != 1) throw new AssertionError("prep day on the tab: " + s.trade().phase());
				if (s.trade().offers().stream().noneMatch(o -> o.onList())) throw new AssertionError("the order is on the shopping list");
				// the living-price signs the shots show: a Sale with its down arrow, In demand with its up arrow, a listing on Sale
				if (s.trade().prices().stream().noneMatch(p -> p.tag() == 1 && p.arrow() == 2)) throw new AssertionError("a Sale row with ▼: " + s.trade().prices());
				if (s.trade().prices().stream().noneMatch(p -> p.tag() == 3 && p.arrow() == 1)) throw new AssertionError("an In demand row with ▲: " + s.trade().prices());
				if (s.trade().offers().stream().noneMatch(o -> o.tag() == 1)) throw new AssertionError("a listing on Sale: " + s.trade().offers());
				if (contracts) {
					for (int i = 0; i < 100; i++) {
						s = HeartScreenClientTests.snapshot(context);
						if (s.trade().contracts().size() == 3 && s.trade().posted().size() == 2) break;
						context.waitTicks(1);
					}
					if (s.trade().contracts().stream().noneMatch(c -> c.accepted())) throw new AssertionError("an accepted contract on the tab: " + s.trade().contracts());
					if (s.trade().contracts().stream().filter(c -> !c.accepted()).count() != 2) throw new AssertionError("two still on offer: " + s.trade().contracts());
					if (s.trade().posted().size() != 2) throw new AssertionError("two posted contracts on the tab: " + s.trade().posted());
					context.runOnClient(mc -> {
						HeartScreen screen = (HeartScreen) mc.screen;
						screen.showTradeContracts(true);
						screen.selectTradeItem("minecraft:wheat");
					});
					context.waitTicks(3);
					int rows = context.computeOnClient(mc -> ((HeartScreen) mc.screen).contractRowsShown());
					if (rows != 5) throw new AssertionError("three town contracts and two posted ones in the column: " + rows);
					// the column scrolls: show its end, so the posted rows are whole in the shot
					context.runOnClient(mc -> ((HeartScreen) mc.screen).scrollTradeColumnToEnd());
					context.waitTicks(2);
					int[] col = context.computeOnClient(mc -> ((HeartScreen) mc.screen).tradeColumnScroll());
					if (col[0] != col[1]) throw new AssertionError("the contracts column scrolled to its end: " + col[0] + " of " + col[1]);
					// the densest spread: nothing cut off, no label wider than its button, the search box's placeholder whole
					HeartScreenClientTests.assertClean(context, "the Market spread with contracts");
					HeartScreenClientTests.bookShot(context, "trade_contracts");
				} else {
					context.waitTicks(3);
					HeartScreenClientTests.assertClean(context, "the Market spread");
					HeartScreenClientTests.bookShot(context, "trade_tab");
				}
			} finally {
				HeartScreen.recordLayout = false;
			}
			context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
			context.waitTicks(3);
			srv.runCommand("gamerule advance_time true");
			srv.runCommand("kill @e[type=minecraft:villager]");
		}
		dev.villageheart.worker.WorkerSystem.clearOrphanExemptionsForTest();
	}
}
