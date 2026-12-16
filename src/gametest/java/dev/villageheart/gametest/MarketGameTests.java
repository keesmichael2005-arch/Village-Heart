package dev.villageheart.gametest;

import static dev.villageheart.gametest.MarketTestSupport.*;
import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;

import dev.villageheart.core.market.Reserves;
import dev.villageheart.market.Markets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;

/**
 * Layer 2: the merchant and the market settings (M22). The M22 stall sales (one lot every 30 s, fixed prices, daily caps) were replaced by
 * the caravans (#91): their GameTests went with that rule, and the caravan's own are in {@link MarketCaravanGameTests}. What stays: a hired
 * merchant has no vanilla trades and the unemployed keep theirs; the reserves (now the default export rules) on the screen. Rules
 * (docs/TESTING.md, "Market GameTests"): own {@code market_<name>} environment, the {@code yard} structure with {@code skyAccess},
 * {@code MarketTestSupport.scene} first, {@code VillageTestSupport.done} + {@code WorkerTestSupport.end} last.
 */
public class MarketGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	private static void finish(GameTestHelper h) {
		VillageTestSupport.done(h);
		end(h);
	}

	@GameTest(environment = "villageheart-gametest:market_trades", structure = YARD, skyAccess = true, maxTicks = 5000)
	public void unemployedKeepVanillaTrades(GameTestHelper h) {
		begin(h);
		Villager[] lib = new Villager[1], v = new Villager[1];
		List<String> before = new ArrayList<>();
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			lib[0] = WorkerTestSupport.spawnVillager(h, BuildingTestSupport.inside(STORE, 2, 0, 0));
			lib[0].setVillagerData(lib[0].getVillagerData().withProfession(h.getLevel().registryAccess()
					.lookupOrThrow(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION).getOrThrow(net.minecraft.world.entity.npc.villager.VillagerProfession.LIBRARIAN)).withLevel(2));
			lib[0].setNoAi(true);
			lib[0].getOffers();
			h.assertTrue(!lib[0].getOffers().isEmpty(), "the librarian has offers");
			lib[0].getOffers().forEach(o -> before.add(sig(o)));
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(1000);
			v[0] = hire(h, 0);
		});
		seq = seq.thenIdle(200);
		seq.thenExecute(() -> {
			List<String> after = new ArrayList<>();
			lib[0].getOffers().forEach(o -> after.add(sig(o)));
			h.assertValueEqual(before, after, "vanilla offers (cost A, cost B, result)");
			h.assertTrue(v[0].getOffers().isEmpty(), "the hired merchant has no trades");
			finish(h);
		});
	}

	private static String sig(net.minecraft.world.item.trading.MerchantOffer o) {
		return o.getBaseCostA() + "|" + o.getCostB() + "|" + o.getResult();
	}

	private static void act(net.minecraft.server.level.ServerPlayer p, dev.villageheart.core.heart.HeartAction a) {
		dev.villageheart.heart.HeartActions.RATE.forget(p.getUUID());
		dev.villageheart.heart.HeartActions.handle(p, p.containerMenu.containerId, a);
	}

	private static dev.villageheart.core.heart.Stock lastStock(List<HeartTestSupport.Sent> sent, net.minecraft.server.level.ServerPlayer p) {
		var all = HeartTestSupport.snapshotsTo(sent, p);
		return all.get(all.size() - 1).snapshot().stock();
	}

	/** A Steward sets the reserves and every open screen shows them; a Resident cannot; a crafted value is refused; they survive a reload. */
	@GameTest(environment = "villageheart-gametest:market_ui", structure = YARD, skyAccess = true, maxTicks = 5000)
	public void reserveSettingsOnTheScreen(GameTestHelper h) {
		begin(h);
		net.minecraft.server.level.ServerPlayer[] p = new net.minecraft.server.level.ServerPlayer[3]; // owner, steward, resident
		List<HeartTestSupport.Sent>[] sent = new List[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			sent[0] = HeartTestSupport.recorder();
			p[0] = BuildingTestSupport.owner();
			p[1] = HeartTestSupport.player(h, "stew", dev.villageheart.core.Rank.STEWARD);
			p[2] = HeartTestSupport.player(h, "res", dev.villageheart.core.Rank.RESIDENT);
			for (var q : p) HeartTestSupport.open(h, q);
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(Math.floorDiv(h.getLevel().getDayTime(), 24000L) * 24000L + 500); // before work: no prep day moves the surplus (#91)
			hire(h, 0);
			act(p[1], new dev.villageheart.core.heart.HeartAction.SetReserves(3, 128));
			h.assertValueEqual(new Reserves(3, 128), Markets.state(h.getLevel().getServer()).reserves(), "the Steward's setting is saved");
		});
		seq = seq.thenIdle(25).thenExecute(() -> {
			for (var q : p) {
				var st = lastStock(sent[0], q);
				h.assertValueEqual(new Reserves(3, 128), st.reserves(), q.getName().getString() + " sees the reserves");
				long cobble = st.items().stream().filter(l -> l.itemId().equals("minecraft:cobblestone")).mapToLong(l -> l.forSale()).sum();
				h.assertValueEqual(72L, cobble, q.getName().getString() + " sees what is for sale");
				h.assertValueEqual(1, st.merchants(), "merchants");
			}
			act(p[2], new dev.villageheart.core.heart.HeartAction.SetReserves(3, 0));
			h.assertValueEqual(dev.villageheart.core.heart.Rejection.NO_PERMISSION.langKey(), HeartTestSupport.lastResult(sent[0], p[2]).key(), "a Resident cannot");
			act(p[0], new dev.villageheart.core.heart.HeartAction.SetReserves(31, 64));
			h.assertValueEqual(dev.villageheart.core.heart.Rejection.BAD_RESERVE.langKey(), HeartTestSupport.lastResult(sent[0], p[0]).key(), "out of range");
			h.assertValueEqual(new Reserves(3, 128), Markets.state(h.getLevel().getServer()).reserves(), "unchanged");
		});
		seq = seq.thenExecute(() -> {
			dev.villageheart.core.market.MarketState read;
			try {
				read = VillageTestSupport.reload(h.getLevel().getServer()).market(); // the copy read back from disk
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
			h.assertValueEqual(new Reserves(3, 128), read.reserves(), "reserves after a reload");
			HeartTestSupport.done(h);
		});
	}
}
