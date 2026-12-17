package dev.villageheart.gametest;

import static dev.villageheart.gametest.BuildingTestSupport.*;
import static dev.villageheart.gametest.HeartTestSupport.*;

import dev.villageheart.core.Rank;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.heart.ActivityKind;
import dev.villageheart.core.heart.BuildingRow;
import dev.villageheart.core.heart.DetailKind;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.RowStatus;
import dev.villageheart.core.heart.StockLine;
import dev.villageheart.core.heart.VillagerRow;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.worker.HireResult;
import dev.villageheart.worker.Workers;
import dev.villageheart.block.ModBlocks;
import dev.villageheart.core.Balance;
import dev.villageheart.heart.HeartFacts;
import dev.villageheart.heart.HeartMenu;
import dev.villageheart.heart.net.HeartSnapshotPayload;
import dev.villageheart.heart.HeartActions;
import dev.villageheart.heart.net.OpenHeartPayload;
import dev.villageheart.heart.net.TreasuryActionPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Layer 2: the Heart screen (M8). Rules as for the building tests: own environment per test, the yard structure, skyAccess,
 * {@link HeartTestSupport#seed} first and {@link HeartTestSupport#done} last, measured waits.
 */
public class HeartScreenGameTests {
	private static MinecraftServer server(GameTestHelper h) { return h.getLevel().getServer(); }

	// ---- T-L2-3 ---------------------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:heart_visitor", structure = YARD, skyAccess = true, maxTicks = 600)
	public void visitorOnlyGetsOverview(GameTestHelper h) {
		Villager[] v = new Villager[1];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			recorder();
			v[0] = villager(h);
			h.assertTrue(Workers.hire(h.getLevel(), v[0], JobType.FARMER, Optional.empty()) instanceof HireResult.Hired, "hired");
		});
		seq.thenIdle(3).thenExecute(() -> {
			HeartSnapshot vis = open(h, player(h, "vis", Rank.VISITOR)).snapshot();
			h.assertValueEqual(Rank.VISITOR, vis.viewerRank(), "visitor rank");
			h.assertTrue(vis.villagers().isEmpty() && vis.buildings().isEmpty() && vis.stock().items().isEmpty()
					&& vis.jobChoices().isEmpty(), "no details for a Visitor");
			h.assertTrue(vis.overview().population() >= 1, "overview population");
			h.assertValueEqual(1, vis.overview().workers(), "overview workers");

			HeartSnapshot res = open(h, player(h, "res", Rank.RESIDENT)).snapshot();
			h.assertValueEqual(Rank.RESIDENT, res.viewerRank(), "resident rank");
			h.assertValueEqual(1, res.villagers().size(), "resident sees the villager");
			h.assertValueEqual(2, res.buildings().size(), "resident sees both buildings");
			h.assertTrue(res.stock().items().stream().anyMatch(i -> i.itemId().equals("minecraft:oak_log") && i.count() == 64), "64 logs");
			h.assertTrue(res.jobChoices().isEmpty(), "a Resident cannot hire");

			HeartSnapshot st = open(h, player(h, "stew", Rank.STEWARD)).snapshot();
			h.assertValueEqual(Rank.STEWARD, st.viewerRank(), "steward rank");
			h.assertValueEqual(0, st.jobChoices().stream().filter(c -> c.jobId().equals("farmer")).findFirst().orElseThrow().freeSlots(),
					"farmer has no free slot");
			done(h);
		});
	}

	// ---- T-L2-4 (rank part) ------------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:heart_rank", structure = YARD, skyAccess = true, maxTicks = 600)
	public void rankChangeWhileOpen(GameTestHelper h) {
		ServerPlayer[] s = new ServerPlayer[1];
		List<Sent>[] sent = new List[1];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			sent[0] = recorder();
			villager(h);
			s[0] = player(h, "stew", Rank.STEWARD);
			open(h, s[0]);
			VillageClaims.setRank(server(h), s[0].getUUID(), Rank.VISITOR);
		});
		seq = awaitWithin(h, seq, Balance.HEART_REFRESH_TICKS + 1, "the demotion reaches the open screen", () -> {
			List<HeartSnapshotPayload> got = snapshotsTo(sent[0], s[0]);
			h.assertFalse(got.isEmpty(), "a snapshot was sent");
			HeartSnapshot last = got.get(got.size() - 1).snapshot();
			h.assertValueEqual(Rank.VISITOR, last.viewerRank(), "viewer rank");
			h.assertTrue(last.villagers().isEmpty() && last.buildings().isEmpty() && last.jobChoices().isEmpty(), "no rows");
		});
		seq = seq.thenExecute(() -> VillageClaims.setRank(server(h), s[0].getUUID(), Rank.STEWARD));
		awaitWithin(h, seq, Balance.HEART_REFRESH_TICKS + 1, "the promotion reaches the open screen", () -> {
			List<HeartSnapshotPayload> got = snapshotsTo(sent[0], s[0]);
			HeartSnapshot last = got.get(got.size() - 1).snapshot();
			h.assertValueEqual(Rank.STEWARD, last.viewerRank(), "viewer rank");
			h.assertFalse(last.villagers().isEmpty() || last.buildings().isEmpty() || last.jobChoices().isEmpty(), "rows and choices back");
		}).thenExecute(() -> done(h));
	}

	// ---- T-L2-6 ---------------------------------------------------------------------------------

	/**
	 * heart-key: walking away no longer closes the screen (it works from anywhere). Breaking the Heart still does: that releases
	 * the village, and the menu closes on the epoch check.
	 */
	@GameTest(environment = "villageheart-gametest:heart_close", structure = YARD, skyAccess = true, maxTicks = 600)
	public void menuStaysOpenWhenFarClosesWhenHeartGone(GameTestHelper h) {
		ServerPlayer[] s = new ServerPlayer[1];
		HeartMenu[] menu = new HeartMenu[1];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			recorder();
			s[0] = player(h, "stew", Rank.STEWARD);
			menu[0] = open(h, s[0]);
			BlockPos hp = heartPos(h);
			s[0].setPos(hp.getX() + 0.5, hp.getY(), hp.getZ() + 12.5);
		});
		seq = seq.thenIdle(2).thenExecute(() -> {
			h.assertTrue(s[0].containerMenu == menu[0], "walking away keeps the screen open");
			h.assertTrue(menu[0].stillValid(s[0]), "the menu is still valid out of reach");
			h.getLevel().setBlock(heartPos(h), Blocks.AIR.defaultBlockState(), 3);
		});
		seq.thenIdle(2).thenExecute(() -> {
			h.assertTrue(s[0].containerMenu == s[0].inventoryMenu, "breaking the Heart closed the screen");
			done(h);
		});
	}

	// ---- heart-key ------------------------------------------------------------------------------

	/** Sends the J key's payload the way the client does. */
	private static void pressJ(ServerPlayer p) {
		send(p, OpenHeartPayload.CODEC, OpenHeartPayload.INSTANCE);
	}

	/**
	 * heart-key: a Steward 200 blocks away and one in the Nether press J. Each gets the Heart menu of the world's village (the
	 * Heart's own position), it stays open, and emeralds go in and come out from there.
	 */
	@GameTest(environment = "villageheart-gametest:heart_remote", structure = YARD, skyAccess = true, maxTicks = 700)
	public void openHeartFromAfar(GameTestHelper h) {
		ServerPlayer[] p = new ServerPlayer[2];
		List<Sent>[] sent = new List[1];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			sent[0] = recorder();
			BlockPos hp = heartPos(h);
			p[0] = player(h, "far", Rank.STEWARD);
			p[0].setPos(hp.getX() + 200.5, hp.getY(), hp.getZ() + 0.5);
			p[1] = player(h, "nether", Rank.STEWARD);
			ServerLevel nether = server(h).getLevel(Level.NETHER);
			h.assertTrue(nether != null, "the Nether exists");
			p[1] = p[1].teleport(new TeleportTransition(nether, new Vec3(hp.getX() + 0.5, 70, hp.getZ() + 0.5), Vec3.ZERO, 0, 0,
					TeleportTransition.DO_NOTHING));
			h.assertTrue(p[1] != null && p[1].level() == nether, "the second player is in the Nether");
			h.assertTrue(p[0].distanceToSqr(hp.getX() + 0.5, hp.getY(), hp.getZ() + 0.5) > 190 * 190, "the first player is far away");
			for (ServerPlayer s : p) {
				String who = s.getName().getString();
				h.assertTrue(s.containerMenu == s.inventoryMenu, who + ": nothing open yet");
				pressJ(s);
				h.assertTrue(s.containerMenu instanceof HeartMenu, who + " has the Heart menu open");
				HeartMenu m = (HeartMenu) s.containerMenu;
				h.assertValueEqual(hp, m.heartPos(), who + ": the menu names the Heart's own position");
				h.assertValueEqual(Rank.STEWARD, m.snapshot().viewerRank(), who + ": the full Steward screen");
				h.assertFalse(m.snapshot().buildings().isEmpty(), who + ": the building rows are there");
				s.getInventory().add(new ItemStack(Items.EMERALD, 5));
			}
		});
		seq = seq.thenIdle(5).thenExecute(() -> {
			for (ServerPlayer s : p) {
				String who = s.getName().getString();
				h.assertTrue(s.containerMenu instanceof HeartMenu m && m.stillValid(s), who + ": the Heart menu stayed open");
				send(s, TreasuryActionPayload.CODEC, new TreasuryActionPayload(s.containerMenu.containerId, false, 0));
				var r = lastResult(sent[0], s);
				h.assertTrue(r.ok(), who + ": the deposit worked, got " + r);
				h.assertValueEqual("message.villageheart.treasury.deposited", r.key(), who + ": deposit reply");
				h.assertValueEqual(0, s.getInventory().countItem(Items.EMERALD), who + ": the emeralds left the pocket");
			}
			h.assertValueEqual(10, VillageClaims.current(server(h)).orElseThrow().treasury(), "both deposits are in the treasury");
			ServerPlayer nether = p[1];
			send(nether, TreasuryActionPayload.CODEC, new TreasuryActionPayload(nether.containerMenu.containerId, true, 4));
			h.assertTrue(lastResult(sent[0], nether).ok(), "the withdraw from the Nether worked");
			h.assertValueEqual(4, nether.getInventory().countItem(Items.EMERALD), "4 emeralds back in the pocket");
			h.assertValueEqual(6, VillageClaims.current(server(h)).orElseThrow().treasury(), "6 left in the treasury");
			done(h);
		});
	}

	/** heart-key: J with no village in the world opens nothing and says so on the action bar. */
	@GameTest(environment = "villageheart-gametest:heart_remote_none", structure = YARD, skyAccess = true, maxTicks = 100)
	public void openHeartWithNoVillage(GameTestHelper h) {
		VillageTestSupport.reset(h);
		h.assertTrue(VillageClaims.current(server(h)).isEmpty(), "no village");
		OverlayPlayer p = (OverlayPlayer) VillageTestSupport.player(h, "lost", GameType.SURVIVAL, OverlayPlayer::new);
		pressJ(p);
		h.assertTrue(p.containerMenu == p.inventoryMenu, "no menu opened");
		h.assertTrue(p.overlays.size() == 1 && translatable(p.overlays.get(0)).getKey().equals("message.villageheart.heart.no_village_yet"),
				"the action bar says so: " + p.overlays);
		HeartActions.reset();
		VillageTestSupport.done(h);
	}

	// ---- T-L2-8 ---------------------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:heart_refresh", structure = YARD, skyAccess = true, maxTicks = 800)
	public void refreshOnlyWhenChanged(GameTestHelper h) {
		ServerPlayer[] p = new ServerPlayer[2];
		List<Sent>[] sent = new List[1];
		int[] countBefore = new int[1];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			sent[0] = recorder();
			p[0] = player(h, "stew", Rank.STEWARD);
			open(h, p[0]);
		});
		// Opening the Heart latches the guide once. Wait that snapshot out, then require silence.
		seq = seq.thenIdle(Balance.HEART_REFRESH_TICKS * 2).thenExecute(() -> sent[0].clear());
		seq = seq.thenExecuteFor(40, () -> h.assertTrue(snapshotsTo(sent[0], p[0]).isEmpty(), "nothing changed, nothing sent"));
		seq = seq.thenExecute(() -> StockpileTestSupport.fill(h, chest2(), new ItemStack(Items.BREAD, 21)));
		seq = awaitWithin(h, seq, Balance.HEART_REFRESH_TICKS + 1, "the bread change reaches the screen", () -> {
			List<HeartSnapshotPayload> got = snapshotsTo(sent[0], p[0]);
			h.assertValueEqual(1, got.size(), "exactly one snapshot");
			h.assertTrue(got.get(0).snapshot().stock().items().stream()
					.anyMatch(i -> i.itemId().equals("minecraft:bread") && i.count() == 21), "bread 21");
		});
		seq = seq.thenExecute(() -> {
			p[1] = player(h, "owner2", Rank.STEWARD);
			open(h, p[1]);
			HeartMenu.markAllDirty(server(h));
			HeartFacts.invalidate();
			countBefore[0] = HeartFacts.collectCount;
		});
		seq.thenIdle(3).thenExecute(() -> {
			h.assertValueEqual(countBefore[0] + 1, HeartFacts.collectCount, "two open screens refreshed in one tick, one collect");
			done(h);
		});
	}

	// ---- T-L2-11 --------------------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:heart_unclaimed", structure = YARD, skyAccess = true, maxTicks = 300)
	public void unclaimedHeartSaysSo(GameTestHelper h) {
		BlockPos other = new BlockPos(20, 1, 20);
		GameTestSequence seq = seed(h).thenExecute(() -> {
			recorder();
			h.setBlock(other, ModBlocks.VILLAGE_HEART);
			OverlayPlayer p = (OverlayPlayer) VillageTestSupport.player(h, "visitor", GameType.SURVIVAL, OverlayPlayer::new);
			BlockPos abs = h.absolutePos(other);
			p.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
			rightClickAbs(h.getLevel(), p, abs, Direction.UP, ItemStack.EMPTY);
			h.assertTrue(p.containerMenu == p.inventoryMenu, "no menu opened");
			h.assertTrue(p.overlays.size() == 1 && translatable(p.overlays.get(0)).getKey().equals("message.villageheart.heart.not_this_village"),
					"action bar says so: " + p.overlays);
			h.setBlock(other, Blocks.AIR);
			done(h);
		});
	}

	// ---- T-L2-7 ---------------------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:heart_facts", structure = YARD, skyAccess = true, maxTicks = 600)
	public void snapshotOfSeededVillage(GameTestHelper h) {
		Villager[] v = new Villager[3];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			h.getLevel().setDayTime(2000);
			for (int i = 0; i < 3; i++) v[i] = villager(h);
			h.assertTrue(Workers.hire(h.getLevel(), v[0], JobType.FARMER, Optional.empty()) instanceof HireResult.Hired, "hired");
		});
		seq.thenIdle(5).thenExecute(() -> {
			HeartSnapshot s = snapshot(h, Rank.OWNER);
			h.assertValueEqual(3, s.overview().population(), "population");
			h.assertValueEqual(3, s.overview().adults(), "adults");
			h.assertValueEqual(0, s.overview().babies(), "babies");
			h.assertValueEqual(0, s.overview().beds(), "beds");
			h.assertValueEqual(1, s.overview().workers(), "workers");
			h.assertValueEqual(1, s.overview().workerSlots(), "worker slots");
			h.assertValueEqual(33, s.overview().foodDaysTenths(), "food days (20 bread x 5 = 100 / 30)");
			h.assertValueEqual(0, s.overview().treasury(), "treasury");
			h.assertValueEqual(1, s.overview().wageBill(), "wage bill: one level 1 worker (M12)");
			// M12: the one worker costs 1 emerald a day and the treasury is empty, so the only alert is the short-treasury warning
			h.assertValueEqual(java.util.List.of(dev.villageheart.core.heart.AlertCode.TREASURY_SHORT),
					s.overview().alerts().stream().map(dev.villageheart.core.heart.AlertLine::code).toList(), "alerts: " + s.overview().alerts());

			h.assertValueEqual(3, s.villagers().size(), "villager rows");
			VillagerRow w = s.villagers().get(0);
			h.assertValueEqual(v[0].getUUID(), w.id(), "the worker is first");
			h.assertValueEqual("farmer", w.jobId(), "job");
			h.assertValueEqual(1, w.level(), "level");
			h.assertValueEqual(0, w.xp(), "xp");
			h.assertValueEqual(100, w.xpForNext(), "xp for next");
			h.assertTrue(w.needs().known() && w.needs().fed() && w.needs().housed() && w.needs().paid(), "needs known and met");
			h.assertTrue(w.loaded(), "loaded");
			h.assertTrue(w.activity() != ActivityKind.AWAY, "a known activity, got " + w.activity());
			System.out.println("heart facts: worker activity " + w.activity());
			h.assertTrue(!s.villagers().get(1).isWorker() && !s.villagers().get(2).isWorker(), "the others are unemployed");

			h.assertValueEqual(2, s.buildings().size(), "building rows");
			BuildingRow farm = s.buildings().stream().filter(b -> b.typeId().equals(BuildingType.FARMHOUSE.id())).findFirst().orElseThrow();
			h.assertValueEqual(RowStatus.VALID, farm.status(), "farmhouse status");
			h.assertValueEqual(DetailKind.WORKER_SLOTS, farm.detail(), "farmhouse detail");
			h.assertValueEqual(1, farm.detailCount(), "farmhouse slots");
			h.assertValueEqual(1, farm.workersHere(), "workers at the farmhouse");
			BuildingRow store = s.buildings().stream().filter(b -> b.typeId().equals(BuildingType.STORAGE.id())).findFirst().orElseThrow();
			h.assertValueEqual(RowStatus.VALID, store.status(), "storage status");
			h.assertValueEqual(DetailKind.CONTAINERS, store.detail(), "storage detail");
			h.assertValueEqual(2, store.detailCount(), "containers");

			h.assertValueEqual(2, s.stock().items().size(), "stock kinds");
			StockLine logs = s.stock().items().get(0);
			h.assertValueEqual("minecraft:oak_log", logs.itemId(), "most plentiful first");
			h.assertValueEqual(64L, logs.count(), "logs");
			StockLine bread = s.stock().items().get(1);
			h.assertValueEqual(20L, bread.count(), "bread");
			h.assertValueEqual(5, bread.nutritionEach(), "bread nutrition");
			h.assertValueEqual(100L, s.stock().nutrition(), "nutrition");
			h.assertValueEqual(0, s.jobChoices().stream().filter(c -> c.jobId().equals("farmer")).findFirst().orElseThrow().freeSlots(), "farmer has no free slot");

			int before = dev.villageheart.heart.HeartFacts.collectCount;
			dev.villageheart.heart.HeartFacts.invalidate();
			dev.villageheart.heart.HeartFacts.cached(h.getLevel().getServer());
			dev.villageheart.heart.HeartFacts.cached(h.getLevel().getServer());
			h.assertValueEqual(before + 1, dev.villageheart.heart.HeartFacts.collectCount, "two viewers in one tick, one collect");
			done(h);
		});
	}
	// ---- #55 ------------------------------------------------------------------------------------

	/** A connection that records what the server sends the player. */
	private static final class Capture extends net.minecraft.network.Connection {
		final List<net.minecraft.network.protocol.Packet<?>> sent = new java.util.ArrayList<>();

		Capture() { super(net.minecraft.network.protocol.PacketFlow.SERVERBOUND); }

		@Override
		public void send(net.minecraft.network.protocol.Packet<?> packet, io.netty.channel.ChannelFutureListener listener, boolean flush) {
			sent.add(packet);
			super.send(packet, listener, flush);
		}
	}

	/** The bread the server told the client its inventory holds, from the packets in {@code sent} (-1: none told). */
	private static int breadTold(List<net.minecraft.network.protocol.Packet<?>> sent) {
		int told = -1;
		for (var packet : sent) {
			if (packet instanceof net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket s && s.getContainerId() == 0 && s.getItem().is(Items.BREAD)) {
				told = Math.max(told, s.getItem().getCount());
			} else if (packet instanceof net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket c && c.containerId() == 0) {
				int n = 0;
				for (ItemStack i : c.items()) if (i.is(Items.BREAD)) n += i.getCount();
				told = Math.max(told, n);
			} else if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket i && i.contents().is(Items.BREAD)) {
				told = Math.max(told, i.contents().getCount());
			}
		}
		return told;
	}

	/**
	 * #55: while a survival player has the Heart screen open (a menu with no slots), a change to their inventory made by the server (here
	 * {@code /give}, as for a pickup or a villager's gift) reaches their client at once. Vanilla only syncs the open menu's slots, so before
	 * it showed only once the screen closed.
	 */
	@GameTest(environment = "villageheart-gametest:heart_inventory_sync", structure = YARD, skyAccess = true, maxTicks = 600)
	public void inventoryChangeShowsWhileOpen(GameTestHelper h) {
		Capture capture = new Capture();
		ServerPlayer[] p = new ServerPlayer[1];
		GameTestSequence seq = seed(h).thenExecute(() -> {
			recorder();
			p[0] = VillageTestSupport.player(h, "carrier", GameType.SURVIVAL,
					(server, level, profile) -> new ServerPlayer(server, level, profile, net.minecraft.server.level.ClientInformation.createDefault()), capture);
			open(h, p[0]);
			h.assertFalse(p[0].isCreative(), "a survival player");
		});
		seq = seq.thenIdle(3).thenExecute(() -> {
			capture.sent.clear();
			var server = server(h);
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "give carrier minecraft:bread 5");
			h.assertValueEqual(5, p[0].getInventory().countItem(Items.BREAD), "the server gave the bread");
		});
		seq = awaitWithin(h, seq, 3, "the client is told about the bread while the Heart screen is open", () -> {
			h.assertTrue(p[0].containerMenu instanceof HeartMenu, "the Heart screen is still open");
			h.assertValueEqual(5, breadTold(capture.sent), "the bread the client was told about");
		});
		seq.thenExecute(() -> done(h));
	}
}
