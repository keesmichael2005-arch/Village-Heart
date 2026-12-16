package dev.villageheart.gametest;

import static dev.villageheart.gametest.MarketTestSupport.*;
import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;

import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.market.AwayVillager;
import dev.villageheart.core.market.CaravanClock;
import dev.villageheart.core.market.CaravanState;
import dev.villageheart.core.market.Listing;
import dev.villageheart.market.CaravanTestSwitch;
import dev.villageheart.market.Caravans;
import dev.villageheart.world.VillageCensus;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.Workers;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Layer 2: the merchants' caravan in the world (#91, step 6). The {@code MarketTestSupport} scene (a Market with a chest per stall, a
 * Storage), own {@code caravan_<name>} environment. Days are jumped with the day clock: the next morning's start of work is a step of
 * the caravan (prep, departure, return after 3 days away). {@link CaravanTestSwitch#instantLeave} skips the walk out where the walk is not
 * the point, and {@link CaravanTestSwitch#forceRobbery} decides the robbery roll.
 */
public class MarketCaravanGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	private static void finish(GameTestHelper h) {
		CaravanTestSwitch.reset();
		VillageTestSupport.done(h);
		end(h);
	}

	private static void log(String s) { System.out.println("[caravan] " + s); }

	private static long day(GameTestHelper h) { return Math.floorDiv(h.getLevel().getDayTime(), 24000L); }

	private static CaravanState cs(GameTestHelper h) { return Caravans.state(h.getLevel().getServer()); }

	private static WorkerRecord record(GameTestHelper h, Villager v) {
		return VillageClaims.current(h.getLevel().getServer()).orElseThrow().worker(v.getUUID()).orElseThrow(() -> new AssertionError("no worker record for " + v.getUUID()));
	}

	private static List<Container> chest(GameTestHelper h, Villager v) {
		WorkerRecord r = record(h, v);
		h.assertTrue(r.chest().isPresent(), "the merchant has its own chest");
		BlockPos at = new BlockPos(r.chest().get().x(), r.chest().get().y(), r.chest().get().z());
		h.assertTrue(h.getLevel().getBlockEntity(at) instanceof Container, "the chest is there");
		return List.of((Container) h.getLevel().getBlockEntity(at));
	}

	private static long inChest(GameTestHelper h, Villager v, Item item) {
		long n = 0;
		for (Container c : chest(h, v)) for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
		return n;
	}

	private static boolean inWorld(GameTestHelper h, UUID id) { return Workers.findLoaded(h.getLevel().getServer(), id).isPresent(); }

	/** The next morning's start of work, a few ticks in. */
	private static void morning(GameTestHelper h, long d) { h.getLevel().setDayTime(d * 24000L + 1005); }

	/** Prep day tomorrow morning; returns the prep day's index in {@code out[0]}. */
	private static GameTestSequence toPrep(GameTestSequence seq, GameTestHelper h, long[] prepDay) {
		return seq.thenExecute(() -> {
			prepDay[0] = day(h) + 1;
			morning(h, prepDay[0]);
		}).thenWaitUntil(() -> h.assertValueEqual(CaravanClock.Phase.PREP, cs(h).clock().phase(), "prep day"));
	}

	private static GameTestSequence toDepart(GameTestSequence seq, GameTestHelper h, long[] prepDay) {
		return seq.thenExecute(() -> morning(h, prepDay[0] + 1))
				.thenWaitUntil(() -> h.assertValueEqual(CaravanClock.Phase.AWAY, cs(h).clock().phase(), "the caravan left"));
	}

	private static GameTestSequence toReturn(GameTestSequence seq, GameTestHelper h, long[] prepDay) {
		return seq.thenExecute(() -> morning(h, prepDay[0] + 2)).thenIdle(25).thenExecute(() -> morning(h, prepDay[0] + 3)).thenIdle(25)
				.thenExecute(() -> {
					h.assertValueEqual(CaravanClock.Phase.AWAY, cs(h).clock().phase(), "still away on the third day");
					morning(h, prepDay[0] + 4);
				})
				.thenWaitUntil(() -> {
					h.assertValueEqual(CaravanClock.Phase.PREP, cs(h).clock().phase(), "back on the 4th morning");
					h.assertTrue(cs(h).trip().isEmpty(), "the trip is settled");
				});
	}

	/** The cheapest listing that one chest takes, put on the shopping list. */
	private static Listing buyOne(GameTestHelper h) {
		Listing best = null;
		for (Listing l : cs(h).listings().listings()) if (best == null || l.price() < best.price()) best = l;
		h.assertTrue(best != null, "the towns list goods on prep day: " + cs(h).listings());
		h.assertTrue(Caravans.toggleListing(h.getLevel().getServer(), best.id()), "the listing goes on the shopping list");
		h.assertValueEqual(List.of(best.id()), cs(h).shopping(), "the shopping list");
		return best;
	}

	private static Item item(String id) { return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id)); }

	// ---------------------------------------------------------------------------------------------------------------------------------

	/** Prep day: the merchant's surplus goes from Storage into its own Market chest (Keep 64 by default; gear and small stocks stay). */
	@GameTest(environment = "villageheart-gametest:caravan_prep", structure = YARD, skyAccess = true, maxTicks = 2000)
	public void prepDayFillsTheChest(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			stock(h, Items.COBBLESTONE, 200);
			put(h, new ItemStack(Items.SAND, 30));
			put(h, new ItemStack(Items.IRON_SWORD));
			put(h, new ItemStack(Items.IRON_SWORD));
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
		});
		seq = toPrep(seq, h, d).thenWaitUntil(() -> h.assertValueEqual(136L, inChest(h, v[0], Items.COBBLESTONE), "200 - 64 kept"));
		seq.thenExecute(() -> {
			h.assertValueEqual(64L, count(h, Items.COBBLESTONE), "Storage keeps 64");
			h.assertValueEqual(0L, inChest(h, v[0], Items.SAND), "30 sand is under the reserve");
			h.assertValueEqual(0L, inChest(h, v[0], Items.IRON_SWORD), "gear is never sold by default");
			h.assertValueEqual(2L, count(h, Items.IRON_SWORD), "the swords stay in Storage");
			h.assertValueEqual(1L, cs(h).clock().nextTrip(), "trip 1 leaves tomorrow");
			h.assertTrue(cs(h).listings().listings().size() >= 24, "the towns' listings for trip 1: " + cs(h).listings().listings().size());
			h.assertValueEqual(1L, cs(h).prices().cycle(), "the prices' cycle");
			finish(h);
		});
	}

	/** Departure: the chest's goods are loaded and sold at today's prices; the merchant walks out and leaves the world; it is still hired and counted. */
	@GameTest(environment = "villageheart-gametest:caravan_depart", structure = YARD, skyAccess = true, maxTicks = 6000)
	public void departureTakesTheGoodsAndLeaves(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		long[] left = new long[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			setTreasury(h, 0);
		});
		seq = toPrep(seq, h, d).thenWaitUntil(() -> h.assertValueEqual(136L, inChest(h, v[0], Items.COBBLESTONE), "prep"));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			left[0] = h.getLevel().getGameTime();
			var trip = cs(h).trip().orElseThrow();
			h.assertValueEqual(136L, Caravans.cargoByItem(trip).getOrDefault("minecraft:cobblestone", 0L), "the cargo");
			h.assertValueEqual(0L, inChest(h, v[0], Items.COBBLESTONE), "the chest is loaded out");
			h.assertTrue(trip.emeralds() >= 1, "136 cobblestone sells for emeralds: " + trip.emeralds());
			h.assertValueEqual(0, treasury(h), "the emeralds come home with the caravan");
			h.assertTrue(cs(h).prices().pressureOf("minecraft:cobblestone") < 0, "the village's selling floods cobblestone");
			h.assertValueEqual(1, cs(h).away().size(), "the merchant travels");
			log("trip 1: " + trip.itemsSold() + " items for " + trip.emeralds() + " emeralds, spot " + trip.spot());
		});
		seq = seq.thenWaitUntil(() -> {
			h.assertTrue(!inWorld(h, v[0].getUUID()), "the merchant left the world");
			h.assertTrue(cs(h).away().get(0).gone(), "its data is saved with the claim");
		});
		seq.thenExecute(() -> {
			log("the merchant left after " + (h.getLevel().getGameTime() - left[0]) + " ticks");
			h.assertTrue(h.getLevel().getGameTime() - left[0] <= dev.villageheart.core.Balance.CARAVAN_LEAVE_TICKS + 60, "within the leaving time");
			h.assertValueEqual(v[0].getUUID(), record(h, v[0]).villager(), "still hired while away");
			var village = VillageClaims.current(h.getLevel().getServer()).orElseThrow();
			h.assertValueEqual(1, VillageCensus.headcount(h.getLevel().getServer(), village).adults(), "counted in the population while away");
			h.assertTrue(VillageCensus.of(h.getLevel().getServer(), village).stream().noneMatch(x -> x.getUUID().equals(v[0].getUUID())), "not a dinner eater while away");
			h.assertTrue(v[0].isRemoved() && v[0].getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.DISCARDED, "discarded, never killed");
			finish(h);
		});
	}

	/** The return: the merchant comes back with the same UUID, the emeralds go to the treasury and the bought goods into its chest. */
	@GameTest(environment = "villageheart-gametest:caravan_return", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void returnBringsEmeraldsAndImports(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		Listing[] bought = new Listing[1];
		int[] emeralds = new int[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = false;
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			setTreasury(h, 50);
		});
		seq = toPrep(seq, h, d).thenExecute(() -> bought[0] = buyOne(h));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertValueEqual(50 - bought[0].price(), treasury(h), "the shopping list is paid at departure");
			h.assertTrue(!inWorld(h, v[0].getUUID()), "away");
			emeralds[0] = cs(h).trip().orElseThrow().emeralds();
			h.assertTrue(cs(h).listings().byId(bought[0].id()).isEmpty(), "a bought listing is gone");
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back"));
		seq.thenExecute(() -> {
			h.assertValueEqual(50 - bought[0].price() + emeralds[0], treasury(h), "the sale's emeralds are in the treasury");
			Item item = item(bought[0].item());
			h.assertTrue(inChest(h, v[0], item) >= bought[0].count(), bought[0].count() + " " + bought[0].item() + " in the chest: " + inChest(h, v[0], item));
			Villager back = Workers.findLoaded(h.getLevel().getServer(), v[0].getUUID()).orElseThrow();
			h.assertTrue(back != v[0], "a new entity with the same UUID");
			h.assertValueEqual("merchant", data(back).job().id(), "still a merchant");
			var r = cs(h).lastResult().orElseThrow();
			h.assertTrue(!r.robbed(), "not robbed");
			h.assertValueEqual(emeralds[0], r.emeralds(), "the trip result");
			h.assertTrue(cs(h).away().isEmpty(), "nobody is away");
			finish(h);
		});
	}

	private static final BlockPos BARRACKS = new BlockPos(8, 0, 16);

	/** A Barracks south of the Market, with one guard slot. */
	private static void barracks(GameTestHelper h) {
		BuildingTestSupport.room(h, BARRACKS, 5, 4);
		h.setBlock(BuildingTestSupport.inside(BARRACKS, 0, 0, 0), Blocks.GRINDSTONE);
		WorkerTestSupport.bed(h, BuildingTestSupport.inside(BARRACKS, 0, 0, 2));
		h.setBlock(BuildingTestSupport.inside(BARRACKS, 4, 0, 0), Blocks.CHEST);
		h.setBlock(BuildingTestSupport.inside(BARRACKS, 4, 0, 1), Blocks.TORCH);
		BuildingTestSupport.placeMarker(h, BuildingType.BARRACKS, BuildingTestSupport.markerPos(BARRACKS, 5), Direction.NORTH);
	}

	/** One guard goes with the caravan (never robbed), is away for the 3 days and comes back with the same UUID, still a guard. */
	@GameTest(environment = "villageheart-gametest:caravan_guard", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void guardGoesAndComesBack(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[2];
		long[] d = new long[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> barracks(h))
				.thenWaitUntil(() -> BuildingTestSupport.assertStatus(h, BuildingTestSupport.markerPos(BARRACKS, 5), dev.villageheart.block.MarkerStatus.VALID))
				.thenExecute(() -> {
					CaravanTestSwitch.instantLeave = true;
					stock(h, Items.COBBLESTONE, 200);
					h.getLevel().setDayTime(day(h) * 24000L + 500);
					v[0] = hire(h, 0);
					v[1] = GuardTestSupport.hireGuard(h, BuildingTestSupport.inside(BARRACKS, 2, 0, 1), Optional.empty());
				});
		seq = toPrep(seq, h, d);
		seq = toDepart(seq, h, d).thenExecute(() -> {
			var trip = cs(h).trip().orElseThrow();
			h.assertValueEqual(1, trip.guards(), "one guard goes");
			h.assertTrue(!trip.robbed(), "a guarded caravan is never robbed");
			h.assertTrue(cs(h).away().stream().anyMatch(a -> a.role() == AwayVillager.Role.GUARD && a.villager().equals(v[1].getUUID()) && a.gone()), "the guard left");
			h.assertTrue(!inWorld(h, v[1].getUUID()), "the guard is away");
			h.assertValueEqual("guard", record(h, v[1]).jobId(), "still hired");
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[1].getUUID()), "the guard is back"));
		seq.thenExecute(() -> {
			Villager g = Workers.findLoaded(h.getLevel().getServer(), v[1].getUUID()).orElseThrow();
			h.assertTrue(dev.villageheart.worker.guard.Guards.isGuard(g), "still a guard");
			h.assertTrue(cs(h).lastResult().orElseThrow().guarded(), "the result says guarded");
			finish(h);
		});
	}

	/** With no guard and the roll forced: the goods sold and bought are lost, the merchant comes home safely with nothing. */
	@GameTest(environment = "villageheart-gametest:caravan_robbed", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void unguardedCaravanRobbed(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		Listing[] bought = new Listing[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = true;
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			setTreasury(h, 50);
			Caravans.setSendGuard(h.getLevel().getServer(), false);
		});
		seq = toPrep(seq, h, d).thenExecute(() -> bought[0] = buyOne(h));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertTrue(cs(h).trip().orElseThrow().robbed(), "robbed (forced)");
			h.assertValueEqual(0, cs(h).trip().orElseThrow().guards(), "no guard");
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back safe"));
		seq.thenExecute(() -> {
			h.assertValueEqual(50 - bought[0].price(), treasury(h), "no emeralds, and the orders' money is gone");
			h.assertValueEqual(0L, inChest(h, v[0], item(bought[0].item())), "the imports are lost");
			h.assertValueEqual(0L, inChest(h, v[0], Items.COBBLESTONE), "and the goods sold");
			h.assertTrue(cs(h).lastResult().orElseThrow().robbed(), "the result says robbed");
			finish(h);
		});
	}

	/** A merchant shut in a glass box cannot walk out: it leaves from where it is once the leaving time is up. */
	@GameTest(environment = "villageheart-gametest:caravan_stuck", structure = YARD, skyAccess = true, maxTicks = 6000)
	public void stuckMerchantStillLeaves(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		long[] left = new long[1];
		BlockPos cell = new BlockPos(3, 0, 28);
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
		});
		seq = toPrep(seq, h, d).thenExecute(() -> {
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y <= 2; y++) {
				BlockPos p = cell.offset(x, y, z);
				h.setBlock(p, (x == 0 && z == 0 && y < 2) ? Blocks.AIR : Blocks.GLASS);
			}
			h.setBlock(cell.below(), Blocks.STONE);
			BlockPos abs = h.absolutePos(cell);
			v[0].teleportTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
		});
		seq = toDepart(seq, h, d).thenExecute(() -> left[0] = h.getLevel().getGameTime());
		seq = seq.thenWaitUntil(() -> h.assertTrue(!inWorld(h, v[0].getUUID()), "the merchant left"));
		seq.thenExecute(() -> {
			long waited = h.getLevel().getGameTime() - left[0];
			log("the boxed merchant left after " + waited + " ticks");
			h.assertTrue(waited >= dev.villageheart.core.Balance.CARAVAN_LEAVE_TICKS - 40, "it tried for the leaving time first: " + waited);
			h.assertTrue(cs(h).away().get(0).gone(), "it is saved with the claim");
			finish(h);
		});
	}

	/** Breaking the Heart mid-trip: the merchant comes home at once, the goods go back into its chest and the shopping money into the treasury (which drops). */
	@GameTest(environment = "villageheart-gametest:caravan_broken", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void brokenHeartBringsCaravanHome(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = false;
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			setTreasury(h, 50);
		});
		seq = toPrep(seq, h, d).thenExecute(() -> buyOne(h));
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertTrue(!inWorld(h, v[0].getUUID()), "away");
			h.assertValueEqual(0L, inChest(h, v[0], Items.COBBLESTONE), "loaded");
			List<Container> c = chest(h, v[0]);
			var heart = VillageClaims.current(h.getLevel().getServer()).orElseThrow().heart();
			VillageClaims.releaseAt(h.getLevel(), new BlockPos(heart.x(), heart.y(), heart.z()));
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).isEmpty(), "released");
			h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is home at once");
			long cobble = 0;
			for (Container x : c) for (int i = 0; i < x.getContainerSize(); i++) if (x.getItem(i).is(Items.COBBLESTONE)) cobble += x.getItem(i).getCount();
			h.assertValueEqual(136L, cobble, "the unsold goods are back in the chest");
			var heartRel = VillageTestSupport.rel(h, new BlockPos(heart.x(), heart.y(), heart.z()));
			h.assertValueEqual(50, VillageTestSupport.emeralds(h, heartRel, 4), "the refund is in the dropped treasury");
			finish(h);
		});
	}

	/** Two merchants travel together, each with its own chest; both come back. */
	@GameTest(environment = "villageheart-gametest:caravan_two", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void twoMerchantsTravelTogether(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[2];
		long[] d = new long[1];
		GameTestSequence seq = scene(h, 2).thenExecute(() -> {
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = false;
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			v[1] = hire(h, 1);
			h.assertTrue(!record(h, v[0]).chest().equals(record(h, v[1]).chest()), "a chest each");
		});
		seq = toPrep(seq, h, d).thenExecute(() -> {
			// the player adds logs to the second merchant's chest by hand
			Caravans.insert(chest(h, v[1]), new ItemStack(Items.OAK_LOG, 64));
		});
		seq = toDepart(seq, h, d).thenExecute(() -> {
			var trip = cs(h).trip().orElseThrow();
			h.assertValueEqual(2, cs(h).away().size(), "both merchants travel");
			h.assertTrue(cs(h).away().stream().allMatch(AwayVillager::gone), "both left");
			h.assertValueEqual(64L, Caravans.cargoByItem(trip).getOrDefault("minecraft:oak_log", 0L), "the hand-added logs travel");
			h.assertValueEqual(136L, Caravans.cargoByItem(trip).getOrDefault("minecraft:cobblestone", 0L), "with the surplus");
			h.assertValueEqual(2L, trip.cargo().stream().map(c -> c.chest()).distinct().count(), "from both chests");
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()) && inWorld(h, v[1].getUUID()), "both are back"));
		seq.thenExecute(() -> finish(h));
	}

	/** The away villager's data survives a save and reload of the claim mid-trip, and it comes back with its name and level. */
	@GameTest(environment = "villageheart-gametest:caravan_restart", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void awayVillagersSurviveARestart(GameTestHelper h) {
		begin(h);
		Villager[] v = new Villager[1];
		long[] d = new long[1];
		CaravanState[] saved = new CaravanState[1];
		GameTestSequence seq = scene(h, 1).thenExecute(() -> {
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = false;
			stock(h, Items.COBBLESTONE, 200);
			h.getLevel().setDayTime(day(h) * 24000L + 500);
			v[0] = hire(h, 0);
			v[0].setCustomName(net.minecraft.network.chat.Component.literal("Mara"));
			LevelTestSupport.put(v[0], 2, 7);
		});
		seq = toPrep(seq, h, d);
		seq = toDepart(seq, h, d).thenExecute(() -> {
			h.assertTrue(!inWorld(h, v[0].getUUID()), "away");
			saved[0] = cs(h);
			CaravanState read;
			try {
				read = VillageTestSupport.reload(h.getLevel().getServer()).caravan(); // the copy read back from disk
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
			h.assertValueEqual(saved[0], read, "the caravan after a reload");
			// a restart: the live state is the copy from disk, the runtime is empty
			VillageClaims.data(h.getLevel().getServer()).setCaravan(CaravanState.initial());
			dev.villageheart.market.Markets.clearRuntime();
			CaravanTestSwitch.instantLeave = true;
			CaravanTestSwitch.forceRobbery = false;
			VillageClaims.data(h.getLevel().getServer()).setCaravan(read);
		});
		seq = toReturn(seq, h, d).thenWaitUntil(() -> h.assertTrue(inWorld(h, v[0].getUUID()), "the merchant is back after the restart"));
		seq.thenExecute(() -> {
			Villager back = Workers.findLoaded(h.getLevel().getServer(), v[0].getUUID()).orElseThrow();
			h.assertValueEqual("Mara", back.getCustomName() == null ? "" : back.getCustomName().getString(), "its name");
			h.assertTrue(data(back).level() >= 2, "its level: " + data(back).level());
			h.assertValueEqual(data(v[0]).xp(), data(back).xp(), "its xp as it left");
			h.assertValueEqual("merchant", record(h, back).jobId(), "its job");
			finish(h);
		});
	}
}
