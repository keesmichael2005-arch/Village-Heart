package dev.villageheart.gametest;

import static dev.villageheart.gametest.MarketCaravanGameTests.*;
import static dev.villageheart.gametest.MarketTestSupport.*;
import static dev.villageheart.gametest.WorkerTestSupport.begin;

import dev.villageheart.core.market.Contract;
import dev.villageheart.core.market.PostedContract;
import dev.villageheart.market.CaravanTestSwitch;
import dev.villageheart.market.Caravans;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Layer 2: caravan contracts in the world (#91, phase 2, step 10). The {@code MarketTestSupport} scene with one merchant, own
 * {@code contract_<name>} environment, the caravan's helpers from {@link MarketCaravanGameTests}. Offered contracts are put on offer by hand
 * (known goods, due on the next caravan) and accepted through {@link Caravans#acceptContract}; their goods are taken from Storage at
 * departure. Posted contracts are posted through {@link Caravans#postContract} at a price set from today's price.
 */
public class ContractGameTests {
	private static final String YARD = BuildingTestSupport.YARD;
	private static final String LOG = "minecraft:oak_log", SAND = "minecraft:sand", IRON = "minecraft:iron_ingot", DIAMOND = "minecraft:diamond";

	private static void log(String s) { System.out.println("[contract] " + s); }

	/** A medium contract from Ashford due on the next caravan (trip 1). */
	private static Contract offer(int id, int reward, Contract.Good... goods) {
		return new Contract(id, "Ashford", Contract.Difficulty.MEDIUM, List.of(goods), reward, 1);
	}

	/** Puts the contract on offer (as the towns would on the prep day) and accepts it. */
	private static void acceptOffer(GameTestHelper h, Contract c) {
		var s = cs(h);
		VillageClaims.data(h.getLevel().getServer()).setCaravan(s.withContracts(s.contracts().withOffers(List.of(c))));
		h.assertTrue(Caravans.acceptContract(h.getLevel().getServer(), c.id()), "the contract is accepted");
		h.assertValueEqual(List.of(c.id()), cs(h).contracts().accepted().stream().map(Contract::id).toList(), "accepted");
		h.assertTrue(cs(h).contracts().offers().isEmpty(), "no longer on offer");
	}

	private static long delivered(GameTestHelper h, String item) {
		long n = 0;
		for (var c : cs(h).trip().orElseThrow().deliveries()) if (c.item().equals(item)) n += c.count();
		return n;
	}

	/** Start: one merchant, instant leaving, no robbery, the treasury set. */
	private static GameTestSequence start(GameTestHelper h, Villager[] v, int treasury, Runnable stock) {
		return scene(h, 1).thenExecute(() -> {
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = false;
			stock.run();
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			setTreasury(h, treasury);
		});
	}

	// ---- offered contracts ------------------------------------------------------------------------------------------------------------

	/** All the goods go with the caravan (taken from Storage, first) and the reward is paid at its return with the sale's emeralds. */
	@GameTest(environment = "villageheart-gametest:contract_full", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void deliveredInFull(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		int[] emeralds = new int[1];
		Contract c = offer(901, 8, new Contract.Good(LOG, 32, 3.2, 0), new Contract.Good(SAND, 16, 0.8, 0));
		GameTestSequence seq = start(h, v, 20, () -> {
			stock(h, Items.COBBLESTONE, 200);
			put(h, new ItemStack(Items.OAK_LOG, 40));
			put(h, new ItemStack(Items.SAND, 30));
		});
		seq = toPrep(seq, h, d).thenExecute(() -> acceptOffer(h, c));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertValueEqual(32L, delivered(h, LOG), "the logs travel for the contract");
			h.assertValueEqual(16L, delivered(h, SAND), "and the sand");
			h.assertValueEqual(8L, count(h, Items.OAK_LOG), "taken from Storage");
			h.assertValueEqual(14L, count(h, Items.SAND), "taken from Storage");
			h.assertValueEqual(0L, Caravans.cargoByItem(cs(h).trip().orElseThrow()).getOrDefault(LOG, 0L), "contract goods are not sold");
			h.assertValueEqual(136L, Caravans.cargoByItem(cs(h).trip().orElseThrow()).getOrDefault("minecraft:cobblestone", 0L), "the surplus is sold beside them");
			emeralds[0] = cs(h).trip().orElseThrow().emeralds();
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back"));
		seq.thenExecute(() -> {
			h.assertValueEqual(20 + emeralds[0] + 8, treasury(h), "the sale and the reward");
			h.assertTrue(cs(h).contracts().accepted().isEmpty(), "the contract is done");
			h.assertValueEqual(8, cs(h).lastResult().orElseThrow().contractRewards(), "the trip result shows the reward");
			h.assertValueEqual(0, cs(h).lastResult().orElseThrow().contractCharges(), "no charge");
			h.assertValueEqual(3, cs(h).contracts().offers().size(), "new offers at the return");
			finish(h);
		});
	}

	/** Part of the goods: half the reward rate for the share delivered, paid at the due caravan's return. */
	@GameTest(environment = "villageheart-gametest:contract_part", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void partDelivered(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		int[] emeralds = new int[1];
		Contract c = offer(902, 8, new Contract.Good(LOG, 32, 3, 0), new Contract.Good(SAND, 64, 1, 0));
		int pay = c.deliver(LOG, 32).deliver(SAND, 20).partPay();
		GameTestSequence seq = start(h, v, 20, () -> {
			stock(h, Items.COBBLESTONE, 200);
			put(h, new ItemStack(Items.OAK_LOG, 40));
			put(h, new ItemStack(Items.SAND, 20));
		});
		seq = toPrep(seq, h, d).thenExecute(() -> acceptOffer(h, c));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertValueEqual(32L, delivered(h, LOG), "all the logs");
			h.assertValueEqual(20L, delivered(h, SAND), "all the sand there is");
			emeralds[0] = cs(h).trip().orElseThrow().emeralds();
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back"));
		seq.thenExecute(() -> {
			log("part delivered pays " + pay + " of 8");
			h.assertTrue(pay > 0 && pay < 4, "less than half the reward: " + pay);
			h.assertValueEqual(20 + emeralds[0] + pay, treasury(h), "the sale and the part payment");
			h.assertTrue(cs(h).contracts().accepted().isEmpty(), "settled at its due caravan");
			h.assertValueEqual(pay, cs(h).lastResult().orElseThrow().contractRewards(), "the trip result");
			finish(h);
		});
	}

	/** Nothing delivered by the due caravan: a quarter of the reward is charged from the treasury. */
	@GameTest(environment = "villageheart-gametest:contract_missed", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void missedCharges(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		Contract c = offer(903, 40, new Contract.Good(DIAMOND, 16, 20, 0));
		GameTestSequence seq = start(h, v, 50, () -> {});
		seq = toPrep(seq, h, d).thenExecute(() -> acceptOffer(h, c));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertTrue(cs(h).trip().orElseThrow().deliveries().isEmpty(), "no diamonds to send");
			h.assertValueEqual(0, cs(h).trip().orElseThrow().emeralds(), "nothing to sell");
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back"));
		seq.thenExecute(() -> {
			h.assertValueEqual(40, treasury(h), "25% of 40 charged");
			h.assertTrue(cs(h).contracts().accepted().isEmpty(), "settled");
			h.assertValueEqual(10, cs(h).lastResult().orElseThrow().contractCharges(), "the trip result shows the charge");
			finish(h);
		});
	}

	// ---- posted contracts -------------------------------------------------------------------------------------------------------------

	private static PostedContract onlyPosted(GameTestHelper h) {
		h.assertValueEqual(1, cs(h).contracts().posted().size(), "one posted contract");
		return cs(h).contracts().posted().get(0);
	}

	/** Offered above today's price: filled in full by the next caravan; the goods come home in its chest; all the held money is spent. */
	@GameTest(environment = "villageheart-gametest:contract_posted_filled", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void postedContractFilled(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		int[] held = new int[1];
		GameTestSequence seq = start(h, v, 60, () -> {});
		seq = toPrep(seq, h, d).thenExecute(() -> {
			double price = Caravans.priceNow(h.getLevel().getServer(), IRON);
			h.assertTrue(price > 0, "iron has a price");
			held[0] = (int) Math.ceil(32 * price * 1.1);
			h.assertTrue(Caravans.postContract(h.getLevel().getServer(), IRON, 32, held[0], 1), "posted");
			h.assertValueEqual(60 - held[0], treasury(h), "the money is held at posting");
			PostedContract p = onlyPosted(h);
			h.assertValueEqual(1L, p.dueTrip(), "due on the next caravan");
			log("posted 32 iron for " + held[0] + " (price " + price + ")");
		});
		seq = toDepart(seq, h, d);
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back"));
		seq.thenExecute(() -> {
			h.assertTrue(inChest(h, v[0], Items.IRON_INGOT) + count(h, Items.IRON_INGOT) >= 32, "the iron came home");
			h.assertValueEqual(32L, inChest(h, v[0], Items.IRON_INGOT), "in the caravan chest");
			h.assertValueEqual(60 - held[0], treasury(h), "filled in full: nothing comes back");
			h.assertTrue(cs(h).contracts().posted().isEmpty(), "closed");
			h.assertValueEqual(32L, cs(h).lastResult().orElseThrow().postedItems(), "the trip result");
			h.assertTrue(cs(h).prices().pressureOf(IRON) > 0, "buying pushed the price up");
			finish(h);
		});
	}

	/** Offered at half today's price: only part fills; after the due caravan the money for the rest comes back. */
	@GameTest(environment = "villageheart-gametest:contract_posted_refund", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void postedContractRefundsTheRest(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		PostedContract[] p = new PostedContract[1];
		GameTestSequence seq = start(h, v, 60, () -> {});
		seq = toPrep(seq, h, d).thenExecute(() -> {
			double price = Caravans.priceNow(h.getLevel().getServer(), IRON);
			int held = Math.max(1, (int) Math.floor(64 * price * 0.5));
			h.assertTrue(Caravans.postContract(h.getLevel().getServer(), IRON, 64, held, 1), "posted");
			p[0] = onlyPosted(h);
			h.assertValueEqual(60 - held, treasury(h), "held");
		});
		seq = toDepart(seq, h, d);
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back"));
		seq.thenExecute(() -> {
			long filled = cs(h).lastResult().orElseThrow().postedItems();
			log("half price filled " + filled + " of 64 for " + p[0].held());
			h.assertTrue(filled > 0 && filled < 64, "part filled: " + filled);
			h.assertValueEqual(filled, inChest(h, v[0], Items.IRON_INGOT), "the filled goods came home");
			int spent = (int) ((long) p[0].held() * filled / 64);
			h.assertValueEqual(60 - spent, treasury(h), "the unfilled money came back");
			h.assertTrue(cs(h).contracts().posted().isEmpty(), "closed after its due caravan");
			finish(h);
		});
	}

	/** Cancelled before the caravan leaves: everything held comes back. Once a caravan has left, it can no longer be cancelled. */
	@GameTest(environment = "villageheart-gametest:contract_posted_cancel", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void postedContractCancelled(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		GameTestSequence seq = start(h, v, 60, () -> {});
		seq = toPrep(seq, h, d).thenExecute(() -> {
			var server = h.getLevel().getServer();
			h.assertTrue(Caravans.postContract(server, IRON, 16, 12, 2), "posted");
			h.assertValueEqual(48, treasury(h), "held");
			int id = onlyPosted(h).id();
			h.assertTrue(Caravans.cancelPosted(server, id), "cancelled");
			h.assertValueEqual(60, treasury(h), "all of it back");
			h.assertTrue(cs(h).contracts().posted().isEmpty(), "gone");
			h.assertTrue(Caravans.postContract(server, IRON, 16, 12, 2), "posted again");
		});
		seq = toDepart(seq, h, d).thenExecute(() -> {
			int id = onlyPosted(h).id();
			h.assertTrue(!Caravans.cancelPosted(h.getLevel().getServer(), id), "the caravan has left: too late to cancel");
			h.assertValueEqual(48, treasury(h), "still held");
			finish(h);
		});
	}

	/** Breaking the Heart: the posted contracts' held money goes back to the treasury (which drops); offered contracts lapse, no charge. */
	@GameTest(environment = "villageheart-gametest:contract_broken", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void brokenHeartGivesBackHeldMoney(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		GameTestSequence seq = start(h, v, 50, () -> put(h, new ItemStack(Items.OAK_LOG, 40)));
		seq = toPrep(seq, h, d).thenExecute(() -> {
			acceptOffer(h, offer(904, 8, new Contract.Good(LOG, 32, 3.2, 0)));
			h.assertTrue(Caravans.postContract(h.getLevel().getServer(), IRON, 16, 10, 2), "posted");
			h.assertValueEqual(40, treasury(h), "held");
		});
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertValueEqual(32L, delivered(h, LOG), "the logs travel");
			List<net.minecraft.world.Container> chest = chest(h, v[0]);
			var heart = VillageClaims.current(h.getLevel().getServer()).orElseThrow().heart();
			VillageClaims.releaseAt(h.getLevel(), new BlockPos(heart.x(), heart.y(), heart.z()));
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).isEmpty(), "released");
			long logs = 0;
			for (var x : chest) for (int i = 0; i < x.getContainerSize(); i++) if (x.getItem(i).is(Items.OAK_LOG)) logs += x.getItem(i).getCount();
			h.assertValueEqual(32L, logs, "the contract goods are back in the caravan chest");
			var heartRel = VillageTestSupport.rel(h, new BlockPos(heart.x(), heart.y(), heart.z()));
			h.assertValueEqual(50, VillageTestSupport.emeralds(h, heartRel, 4), "the held money is in the dropped treasury, no charge");
			finish(h);
		});
	}
}
