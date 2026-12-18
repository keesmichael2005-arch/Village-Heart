package dev.villageheart.market;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.guard.GuardShift;
import dev.villageheart.core.guard.Shift;
import dev.villageheart.core.job.WorkUnit;
import dev.villageheart.core.market.AwayVillager;
import dev.villageheart.core.market.CaravanClock;
import dev.villageheart.core.market.CaravanState;
import dev.villageheart.core.market.Cargo;
import dev.villageheart.core.market.ChestLoad;
import dev.villageheart.core.market.Contract;
import dev.villageheart.core.market.ContractBook;
import dev.villageheart.core.market.ContractCargo;
import dev.villageheart.core.market.Contracts;
import dev.villageheart.core.market.PostedContract;
import dev.villageheart.core.market.ExportRules;
import dev.villageheart.core.market.ItemValues;
import dev.villageheart.core.market.Listing;
import dev.villageheart.core.market.LivingPrices;
import dev.villageheart.core.market.Robbery;
import dev.villageheart.core.market.StockGood;
import dev.villageheart.core.market.TownListings;
import dev.villageheart.core.market.TradePool;
import dev.villageheart.core.market.Trip;
import dev.villageheart.core.market.TripResult;
import dev.villageheart.core.stock.Reservations;
import dev.villageheart.core.stock.StockSnapshot;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.economy.Treasury;
import dev.villageheart.food.FoodCatalog;
import dev.villageheart.stock.StackKey;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.world.VillageCensus;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageSystem;
import dev.villageheart.world.VillageSystems;
import dev.villageheart.world.VillageTicker;
import dev.villageheart.worker.WorkXp;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.WorkStats;
import dev.villageheart.worker.pocket.Pockets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * The merchants' caravan in the world (caravans #91, step 6). Every 20 ticks the {@link CaravanClock} runs on the overworld day: a PREP day
 * moves each merchant's share of the surplus from Storage into its own Market chest; DEPART loads the chests (plain goods with a value, at
 * most {@link Balance#CARAVAN_SLOTS_PER_MERCHANT} stacks each) and pays the shopping list from the treasury, settles the sale at today's
 * living prices, rolls the robbery, and sends the merchants (and one guard if the switch is on) walking out; each leaves the world when it
 * reaches the leaving spot, or after {@link Balance#CARAVAN_LEAVE_TICKS} wherever it is, saved whole with the claim (same UUID, never
 * killed). RETURN puts them back, pays the emeralds and puts the imports in the chests (nothing, if robbed). Phase 2: the towns offer
 * contracts on each prep day; an accepted contract's goods are loaded first at departure (from the caravan chests, then Storage), and a
 * return settles the contracts and fills the posted ones (their goods come home like the imports). Server thread only.
 */
public final class Caravans implements VillageSystem {
	public static final Caravans INSTANCE = new Caravans();
	private static final int INTERVAL = 20;

	private Caravans() {}

	/** When each leaving villager started its walk out (game time); not saved: a restart gives it the full time again. */
	private static final Map<UUID, Long> LEAVE_START = new HashMap<>();
	private static final Set<Villager> LOADED = new LinkedHashSet<>();

	public static void register() {
		VillageSystems.register("villageheart:caravan", INSTANCE);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager v) LOADED.add(v);
		});
		ServerTickEvents.END_SERVER_TICK.register(Caravans::processLoaded);
	}

	public static void clearRuntime() {
		cachedView = null;
		LEAVE_START.clear();
		LOADED.clear();
	}

	public static CaravanState state(MinecraftServer server) { return VillageClaims.data(server).caravan(); }

	static void set(MinecraftServer server, CaravanState s) {
		VillageClaims.data(server).setCaravan(s);
		dev.villageheart.heart.HeartMenu.markAllDirty(server);
	}

	public static ItemValues values(MinecraftServer server) { return ItemValueBook.values(server); }

	/** True while this villager is walking out with the caravan (still in the world). */
	public static boolean isLeaving(MinecraftServer server, UUID villager) {
		return state(server).awayEntry(villager).filter(a -> !a.gone()).isPresent();
	}

	/** True while this villager travels with the caravan (walking out or gone). */
	public static boolean isAway(MinecraftServer server, UUID villager) { return state(server).isAway(villager); }

	static List<WorkerRecord> merchants(VillageState v) {
		List<WorkerRecord> out = new ArrayList<>();
		for (WorkerRecord w : v.workers()) if (w.jobId().equals(JobType.MERCHANT.id())) out.add(w);
		return out;
	}

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		if (server.getTickCount() % INTERVAL != 0) return;
		ServerLevel level = server.overworld();
		CaravanState s = state(server);
		CaravanClock.Step step = s.clock().step(level.getDayTime(), !merchants(village).isEmpty());
		if (step.elapsedDays() > 0 || !step.next().equals(s.clock())) {
			s = s.withClock(step.next()).withPrices(s.prices().fade(step.elapsedDays()));
			set(server, s);
		}
		for (CaravanClock.Event e : step.events()) {
			switch (e) {
				case PREP -> prep(server);
				case DEPART -> depart(server);
				case RETURN -> comeHome(server, false);
			}
		}
		walkersTick(server);
	}

	// ---- prep day ----------------------------------------------------------------------------------

	/** A new cycle's prices and listings when they are not rolled yet, then each merchant's chest is filled and the village told. */
	static void prep(MinecraftServer server) {
		CaravanState s = state(server);
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null) return;
		long trip = s.clock().nextTrip();
		if (s.listings().cycle() != trip || s.prices().cycle() != trip) {
			LivingPrices prices = s.prices().nextCycle(server.overworld().getSeed(), TradePool.eventPool()).withCycle(trip);
			ItemValues values = values(server);
			int level = merchantLevel(server, village);
			TownListings listings = TownListings.roll(server.overworld().getSeed(), trip, village.tier(), level,
					(item, n) -> values.value(item).isPresent() ? java.util.OptionalDouble.of(prices.buy(item, values.value(item).getAsDouble(), n).emeralds())
							: java.util.OptionalDouble.empty());
			List<Contract> offers = Contracts.offers(server.overworld().getSeed(), trip, village.tier(),
					item -> values.value(item).isPresent() ? java.util.OptionalDouble.of(prices.price(item, values.value(item).getAsDouble()))
							: java.util.OptionalDouble.empty(), obscure(server));
			s = s.withPrices(prices).withListings(listings).withShopping(List.of()).withContracts(s.contracts().withOffers(offers));
			set(server, s);
		}
		int moved = 0;
		for (WorkerRecord m : merchants(village)) moved += fillChest(server, village, m);
		WorkStats.add("merchant", "prep_items", moved);
		tell(server, Component.translatable("message.villageheart.caravan.prep"));
		VillageHeart.LOG.info("[caravan] prep day for trip {}: {} items moved into the caravan chests", trip, moved);
	}

	static int merchantLevel(MinecraftServer server, VillageState village) {
		int best = 1;
		for (WorkerRecord m : merchants(village)) best = Math.max(best, m.level());
		return best;
	}

	/** The merchant's chest containers (both halves of a double chest), read from the record so an unloaded merchant still has its chest. */
	static List<Container> chestOf(MinecraftServer server, WorkerRecord m) {
		if (m.chest().isEmpty()) return List.of();
		ServerLevel level = Workers.levelOf(server, m.chest().get());
		if (level == null) return List.of();
		BlockPos at = pos(m.chest().get());
		if (level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) == null) return List.of();
		List<Container> out = new ArrayList<>();
		if (level.getBlockEntity(at) instanceof Container c) out.add(c);
		BlockPos other = Pockets.partner(level, at);
		if (other != null && level.getBlockEntity(other) instanceof Container c2) out.add(c2);
		return out;
	}

	static BlockPos pos(HeartLocation l) { return new BlockPos(l.x(), l.y(), l.z()); }

	private static int usedSlots(List<Container> chest) {
		int n = 0;
		for (Container c : chest) for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) n++;
		return n;
	}

	/** The stockpile as the caravan sees it: one entry per variant, claims of builds and cooks subtracted. */
	public static List<StockGood<StackKey>> stockGoods(MinecraftServer server) {
		StockSnapshot<StackKey> snap = Stockpiles.snapshot(server);
		Reservations<StackKey> reserved = Stockpiles.reservations(server);
		List<StockGood<StackKey>> out = new ArrayList<>();
		for (StockSnapshot.Total<StackKey> t : snap.totals()) {
			StackKey k = t.key();
			int nutrition = FoodCatalog.of(k).map(v -> v.nutrition()).orElse(0);
			ItemStack probe = k.toStack(1);
			out.add(new StockGood<>(k, k.id(), k.patch().isEmpty(), t.count(), Math.min(reserved.reserved(k), t.count()), nutrition,
					probe.isDamageableItem(), Math.max(1, k.maxStackSize())));
		}
		return out;
	}

	/** Moves this merchant's share of the surplus into its chest; what does not fit goes back to Storage. Returns the items moved. */
	static int fillChest(MinecraftServer server, VillageState village, WorkerRecord m) {
		List<Container> chest = chestOf(server, m);
		if (chest.isEmpty()) return 0;
		int free = Math.max(0, Balance.CARAVAN_SLOTS_PER_MERCHANT - usedSlots(chest));
		if (free == 0) return 0;
		ServerLevel level = Workers.levelOf(server, m.chest().get());
		BlockPos at = pos(m.chest().get());
		long demand = VillageCensus.headcount(server, village).demand();
		ItemValues values = values(server);
		List<ChestLoad<StackKey>> plan = ExportRules.surplus(stockGoods(server), state(server).rules(), VillageClaims.data(server).market().reserves(), demand,
				values::value, free);
		int moved = 0;
		for (ChestLoad<StackKey> load : plan) {
			long left = load.count();
			while (left > 0) {
				int ask = (int) Math.min(left, load.key().maxStackSize());
				ItemStack taken = Stockpiles.withdraw(level, at, load.key(), ask, m.villager());
				if (taken.isEmpty()) break;
				left -= taken.getCount();
				int count = taken.getCount();
				ItemStack rest = insert(chest, taken);
				moved += count - rest.getCount();
				if (!rest.isEmpty()) {
					Stockpiles.deposit(level, at, rest);
					if (!rest.isEmpty()) drop(level, at, rest);
					left = 0;
				}
			}
		}
		for (Container c : chest) c.setChanged();
		return moved;
	}

	/** Puts a stack into the first containers that take it (partial stacks first); returns what did not fit. */
	public static ItemStack insert(List<Container> containers, ItemStack stack) {
		ItemStack rest = stack.copy();
		for (Container c : containers) {
			for (int i = 0; i < c.getContainerSize() && !rest.isEmpty(); i++) {
				ItemStack in = c.getItem(i);
				if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, rest) && in.getCount() < in.getMaxStackSize()) {
					int n = Math.min(rest.getCount(), in.getMaxStackSize() - in.getCount());
					in.grow(n);
					rest.shrink(n);
					c.setChanged();
				}
			}
		}
		for (Container c : containers) {
			for (int i = 0; i < c.getContainerSize() && !rest.isEmpty(); i++) {
				if (c.getItem(i).isEmpty()) {
					int n = Math.min(rest.getCount(), rest.getMaxStackSize());
					c.setItem(i, rest.split(n));
					c.setChanged();
				}
			}
		}
		return rest;
	}

	static void drop(ServerLevel level, BlockPos at, ItemStack stack) {
		if (stack.isEmpty()) return;
		VillageHeart.LOG.warn("[caravan] {} x {} did not fit anywhere; dropped at {}", stack.getCount(), stack.getItem(), at.toShortString());
		level.addFreshEntity(new ItemEntity(level, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, stack.copy()));
		stack.setCount(0);
	}

	// ---- departure ---------------------------------------------------------------------------------

	static void depart(MinecraftServer server) {
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null) return;
		CaravanState s = state(server);
		long trip = s.clock().trip();
		ItemValues values = values(server);
		ServerLevel overworld = server.overworld();

		List<Villager> going = new ArrayList<>();
		for (WorkerRecord m : merchants(village)) {
			Villager v = Workers.findLoaded(server, m.villager()).orElse(null);
			if (v != null && !v.isRemoved()) going.add(v);
		}
		if (going.isEmpty()) {
			VillageHeart.LOG.info("[caravan] trip {}: no merchant is in the world; the caravan does not leave", trip);
			// the contracts due on this caravan close as if it came home with nothing
			Contracts.Settlement st = Contracts.settle(s.contracts(), trip, Contracts.Arrival.NONE, List.of(), s.prices(), values::value);
			set(server, s.withClock(s.clock().home()).withContracts(st.book()).withPrices(st.prices()));
			payContracts(server, st, false);
			return;
		}
		for (Villager v : going) dev.villageheart.people.PeopleBook.tell(v, dev.villageheart.core.people.StoryKind.CARAVAN_TRIP); // #132
		int level = 1;
		for (Villager v : going) level = Math.max(level, Optional.ofNullable(v.getAttached(WorkerAttachments.WORKER)).map(WorkerData::level).orElse(1));

		// load: the accepted contracts' goods first (from the chests, then Storage), then every plain stack with a value, at most one chest's
		// worth per merchant. Goods the last trip brought home are not sold back by accident: that many of each import stay in the chest.
		int budget = Balance.CARAVAN_SLOTS_PER_MERCHANT * going.size();
		List<WorkerRecord> goingRecords = new ArrayList<>();
		for (Villager v : going) village.worker(v.getUUID()).filter(r -> r.chest().isPresent()).ifPresent(goingRecords::add);
		List<ContractCargo> deliveries = loadContracts(server, goingRecords, s.contracts().needs(trip), budget);
		int saleSlots = budget - contractSlots(deliveries);
		Map<String, Long> keepBack = new HashMap<>();
		s.lastResult().filter(r -> r.trip() == trip - 1 && !r.robbed()).ifPresent(r -> {
			for (Listing l : r.imports()) keepBack.merge(l.item(), (long) l.count(), Long::sum);
		});
		List<Cargo> cargo = new ArrayList<>();
		int loaded = 0;
		for (Villager v : going) {
			WorkerRecord rec = village.worker(v.getUUID()).orElse(null);
			if (rec == null || rec.chest().isEmpty()) continue;
			List<Container> chest = chestOf(server, rec);
			int stacks = 0;
			for (Container c : chest) {
				for (int i = 0; i < c.getContainerSize() && stacks < Balance.CARAVAN_SLOTS_PER_MERCHANT && loaded < saleSlots; i++) {
					ItemStack st = c.getItem(i);
					if (st.isEmpty() || !st.getComponentsPatch().isEmpty()) continue;
					String id = ItemValueBook.id(st.getItem());
					if (values.value(id).isEmpty()) continue;
					long hold = keepBack.getOrDefault(id, 0L);
					int take = (int) Math.max(0, st.getCount() - hold);
					keepBack.put(id, Math.max(0, hold - st.getCount()));
					if (take <= 0) continue;
					st.shrink(take);
					c.setChanged();
					cargo.add(new Cargo(rec.chest().get(), id, take));
					stacks++;
					loaded++;
				}
			}
		}

		// the sale at today's prices, item by item in a fixed order
		Map<String, Long> byItem = new java.util.TreeMap<>();
		for (Cargo c : cargo) byItem.merge(c.item(), c.count(), Long::sum);
		LivingPrices prices = s.prices();
		double gross = 0;
		long sold = 0;
		for (var e : byItem.entrySet()) {
			LivingPrices.Trade t = prices.sell(e.getKey(), values.value(e.getKey()).orElse(0), e.getValue());
			gross += t.emeralds();
			prices = t.after();
			sold += e.getValue();
		}
		double net = LivingPrices.net(gross, level) + s.change();
		int emeralds = (int) Math.min(Integer.MAX_VALUE, Math.floor(net));
		double change = net - emeralds;

		// the shopping list, top first, while the treasury and the chests allow
		int treasury = village.treasury();
		int slots = budget - postedSlots(s, trip); // the posted contracts' goods come home in the chests too
		List<Listing> bought = new ArrayList<>(), dropped = new ArrayList<>();
		int paid = 0;
		for (int id : s.shopping()) {
			Listing l = s.listings().byId(id).orElse(null);
			if (l == null) continue;
			int need = slotsFor(l);
			if (l.price() > treasury - paid || need > slots) {
				dropped.add(l);
				continue;
			}
			paid += l.price();
			slots -= need;
			bought.add(l);
			prices = prices.buy(l.item(), values.value(l.item()).orElse(0), l.count()).after();
		}
		if (paid > 0) Treasury.spend(server, paid);

		// the guard
		Villager guard = s.sendGuard() ? pickGuard(server, village) : null;
		int guards = guard == null ? 0 : 1;
		Boolean forced = CaravanTestSwitch.forceRobbery;
		boolean robbed = forced != null ? forced : Robbery.robbed(server.overworld().getSeed(), trip, guards);

		BlockPos spot = leavingSpot(server, village);
		List<AwayVillager> away = new ArrayList<>();
		for (Villager v : going) away.add(new AwayVillager(v.getUUID(), AwayVillager.Role.MERCHANT, Optional.empty()));
		if (guard != null) away.add(new AwayVillager(guard.getUUID(), AwayVillager.Role.GUARD, Optional.empty()));
		Trip t = new Trip(trip, new HeartLocation(overworld.dimension().identifier().toString(), spot.getX(), spot.getY(), spot.getZ()), cargo, sold, emeralds,
				bought, paid, robbed, guards, deliveries);
		List<Integer> boughtIds = bought.stream().map(Listing::id).toList();
		s = s.withPrices(prices).withListings(s.listings().without(boughtIds)).withShopping(List.of()).withTrip(Optional.of(t)).withAway(away).withChange(change);
		if (!dropped.isEmpty()) tell(server, Component.translatable("message.villageheart.caravan.dropped", Integer.toString(dropped.size())));
		pendingDropped.put(trip, dropped);
		set(server, s);
		long now = overworld.getGameTime();
		for (AwayVillager a : away) LEAVE_START.put(a.villager(), now);
		// XP per emerald traded, shared by the merchants
		int traded = emeralds + paid;
		for (Villager v : going) WorkXp.award(v, WorkUnit.TRADE_MADE, Math.max(0, traded / going.size()));
		WorkStats.add("merchant", "trips", 1);
		WorkStats.add("merchant", "items_sold", sold);
		tell(server, Component.translatable("message.villageheart.caravan.departed", Long.toString(sold), Integer.toString(bought.size()),
				guards > 0 ? Component.translatable("message.villageheart.caravan.with_guard") : Component.translatable("message.villageheart.caravan.unguarded")));
		VillageHeart.LOG.info("[caravan] trip {} left: {} merchants, {} guard, {} items sold for {} emeralds (gross {}, fee level {}), {} listings bought for {}, {} dropped, robbed {}, contract goods {}",
				trip, going.size(), guards, sold, emeralds, String.format(java.util.Locale.ROOT, "%.2f", gross), level, bought.size(), paid, dropped.size(), robbed,
				deliveries.stream().mapToLong(ContractCargo::count).sum());
		if (CaravanTestSwitch.instantLeave) {
			for (Villager v : going) takeOut(server, v);
			if (guard != null) takeOut(server, guard);
		}
	}

	/** Listings the treasury or the chests could not take, by trip; shown in the trip result (not saved: a restart only loses the list). */
	private static final Map<Long, List<Listing>> pendingDropped = new HashMap<>();

	static int slotsFor(Listing l) {
		int max = TradePool.good(l.item()).map(TradePool.Good::maxStack).orElse(64);
		return (l.count() + max - 1) / max;
	}

	/** The item's stack size (64 for an unknown id). */
	static int maxStack(String id) {
		Identifier key = Identifier.tryParse(id);
		if (key == null) return 64;
		return Math.max(1, BuiltInRegistries.ITEM.getValue(key).getDefaultMaxStackSize());
	}

	/** Chest slots {@code count} of an item take. */
	public static int slotsFor(String item, long count) {
		int max = maxStack(item);
		return (int) Math.min(Integer.MAX_VALUE, (count + max - 1) / max);
	}

	/** Chest slots the goods of the posted contracts that the return of {@code trip} fills take (at most: all that is open). */
	public static int postedSlots(CaravanState s, long trip) {
		int n = 0;
		for (PostedContract p : s.contracts().fillingOn(trip)) n += slotsFor(p.item(), p.open());
		return n;
	}

	private static int contractSlots(List<ContractCargo> deliveries) {
		Map<String, Long> byItem = new LinkedHashMap<>();
		for (ContractCargo c : deliveries) byItem.merge(c.contract() + "|" + c.item(), c.count(), Long::sum);
		int n = 0;
		for (var e : byItem.entrySet()) n += slotsFor(e.getKey().substring(e.getKey().indexOf('|') + 1), e.getValue());
		return n;
	}

	/**
	 * Takes the accepted contracts' goods for this caravan: plain stacks from the merchants' chests first, then free goods from Storage (never
	 * what builds and cooks have claimed), within the caravan's slots. Goods taken from Storage are filed under the first merchant's chest.
	 */
	static List<ContractCargo> loadContracts(MinecraftServer server, List<WorkerRecord> merchants, List<ContractBook.Need> needs, int budget) {
		List<ContractCargo> out = new ArrayList<>();
		if (merchants.isEmpty() || needs.isEmpty()) return out;
		int used = 0;
		HeartLocation first = merchants.get(0).chest().orElseThrow();
		ServerLevel level = Workers.levelOf(server, first);
		Map<String, Long> freeInStorage = new HashMap<>();
		Map<String, StackKey> plainKey = new HashMap<>();
		for (StockGood<StackKey> g : stockGoods(server)) {
			if (!g.plain()) continue;
			freeInStorage.merge(g.id(), g.free(), Long::sum);
			plainKey.putIfAbsent(g.id(), g.key());
		}
		for (ContractBook.Need need : needs) {
			int stack = maxStack(need.item());
			long room = (long) Math.max(0, budget - used) * stack;
			long left = Math.min(need.count(), room);
			long taken = 0;
			// the caravan chests
			for (WorkerRecord m : merchants) {
				if (left <= 0) break;
				long fromHere = 0;
				for (Container c : chestOf(server, m)) {
					for (int i = 0; i < c.getContainerSize() && left > 0; i++) {
						ItemStack st = c.getItem(i);
						if (st.isEmpty() || !st.getComponentsPatch().isEmpty() || !ItemValueBook.id(st.getItem()).equals(need.item())) continue;
						int take = (int) Math.min(left, st.getCount());
						st.shrink(take);
						c.setChanged();
						left -= take;
						fromHere += take;
					}
				}
				if (fromHere > 0) out.add(new ContractCargo(need.contract(), m.chest().get(), need.item(), fromHere));
				taken += fromHere;
			}
			// then Storage
			StackKey key = plainKey.get(need.item());
			long free = freeInStorage.getOrDefault(need.item(), 0L);
			long fromStorage = 0;
			if (key != null && level != null) {
				BlockPos at = pos(first);
				while (left > 0 && free > 0) {
					ItemStack got = Stockpiles.withdraw(level, at, key, (int) Math.min(Math.min(left, free), key.maxStackSize()), merchants.get(0).villager());
					if (got.isEmpty()) break;
					left -= got.getCount();
					free -= got.getCount();
					fromStorage += got.getCount();
				}
				freeInStorage.put(need.item(), free);
			}
			if (fromStorage > 0) out.add(new ContractCargo(need.contract(), first, need.item(), fromStorage));
			taken += fromStorage;
			used += slotsFor(need.item(), taken);
		}
		return out;
	}

	/** The blocks a Town's hard contracts may ask for: valued, stackable to 64, not trade goods, sorted (cached per value table). */
	static List<String> obscure(MinecraftServer server) {
		ItemValues v = values(server);
		if (v != obscureFor) {
			List<String> out = new ArrayList<>();
			for (var e : new java.util.TreeMap<>(v.all()).entrySet()) {
				String id = e.getKey();
				if (TradePool.good(id).isPresent() || !(e.getValue() > 0) || e.getValue() > Balance.CARAVAN_CONTRACT_OBSCURE_VALUE_MAX) continue;
				Identifier key = Identifier.tryParse(id);
				if (key == null) continue;
				Item item = BuiltInRegistries.ITEM.getValue(key);
				if (!(item instanceof net.minecraft.world.item.BlockItem) || item.getDefaultMaxStackSize() != 64) continue;
				out.add(id);
			}
			obscureList = List.copyOf(out);
			obscureFor = v;
		}
		return obscureList;
	}

	@Nullable private static ItemValues obscureFor;
	private static List<String> obscureList = List.of();

	/** The lowest-level day-shift guard in the world, else the lowest-level night-shift guard; null when there is none. */
	@Nullable
	static Villager pickGuard(MinecraftServer server, VillageState village) {
		Villager best = null;
		int bestRank = Integer.MAX_VALUE;
		for (WorkerRecord w : village.workers()) {
			if (!w.jobId().equals(JobType.GUARD.id())) continue;
			Villager v = Workers.findLoaded(server, w.villager()).orElse(null);
			if (v == null || v.isRemoved()) continue;
			boolean night = village.guardShift(w.villager()).map(GuardShift::shift).orElse(Shift.DAY) == Shift.NIGHT;
			int rank = (night ? 100 : 0) + w.level();
			if (rank < bestRank) {
				bestRank = rank;
				best = v;
			}
		}
		return best;
	}

	/**
	 * About {@link Balance#CARAVAN_LEAVE_DISTANCE} blocks past the claim edge, out from the Heart: through the gate nearest the Market when the
	 * village has gates, else toward the Market.
	 */
	public static BlockPos leavingSpot(MinecraftServer server, VillageState village) {
		HeartLocation h = village.heart();
		double dx = 1, dz = 0;
		HeartLocation toward = exitOf(server, village);
		if (toward != null && (toward.x() != h.x() || toward.z() != h.z())) {
			dx = toward.x() - h.x();
			dz = toward.z() - h.z();
		}
		double len = Math.sqrt(dx * dx + dz * dz);
		double r = Balance.CLAIM_RADIUS + Balance.CARAVAN_LEAVE_DISTANCE;
		int x = (int) Math.round(h.x() + dx / len * r), z = (int) Math.round(h.z() + dz / len * r);
		ServerLevel level = Workers.levelOf(server, h);
		int y = h.y();
		if (level != null && level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null) y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		return new BlockPos(x, y, z);
	}

	/** The gate nearest the Market, else the Market itself, else null. */
	@Nullable
	public static HeartLocation exitOf(MinecraftServer server, VillageState village) {
		HeartLocation market = null;
		for (WorkerRecord m : merchants(village)) {
			market = m.building();
			break;
		}
		HeartLocation best = null;
		double bestD = Double.MAX_VALUE;
		for (var d : village.defences()) {
			if (!d.blueprintId().contains("gate")) continue;
			HeartLocation g = d.ground();
			HeartLocation ref = market != null ? market : village.heart();
			double dd = Math.pow(g.x() - ref.x(), 2) + Math.pow(g.z() - ref.z(), 2);
			if (dd < bestD) {
				bestD = dd;
				best = g;
			}
		}
		return best != null ? best : market;
	}

	// ---- the walk out and leaving the world --------------------------------------------------------

	private static void walkersTick(MinecraftServer server) {
		CaravanState s = state(server);
		if (s.trip().isEmpty() || s.away().isEmpty()) return;
		BlockPos spot = pos(s.trip().get().spot());
		long now = server.overworld().getGameTime();
		boolean merchantsWalking = false;
		for (AwayVillager a : s.away()) {
			if (a.gone() || a.role() != AwayVillager.Role.MERCHANT) continue;
			Villager v = Workers.findLoaded(server, a.villager()).orElse(null);
			if (v == null) continue; // unloaded: taken out when it loads
			merchantsWalking = true;
			long start = LEAVE_START.computeIfAbsent(a.villager(), k -> now);
			double flat = Math.hypot(v.getX() - spot.getX() - 0.5, v.getZ() - spot.getZ() - 0.5);
			boolean past = Math.hypot(v.getX() - s.trip().get().spot().x(), v.getZ() - s.trip().get().spot().z()) <= Balance.CARAVAN_LEAVE_REACH;
			if (past || flat <= Balance.CARAVAN_LEAVE_REACH || now - start >= Balance.CARAVAN_LEAVE_TICKS || !(v.level() instanceof ServerLevel)) {
				if (now - start >= Balance.CARAVAN_LEAVE_TICKS) VillageHeart.LOG.info("[caravan] merchant {} could not reach the leaving spot in time; it leaves from {}", v.getUUID(), v.blockPosition().toShortString());
				takeOut(server, v);
			}
		}
		if (merchantsWalking) return;
		// the merchants are gone (or not loaded): the guard goes with them
		for (AwayVillager a : state(server).away()) {
			if (a.gone() || a.role() != AwayVillager.Role.GUARD) continue;
			Workers.findLoaded(server, a.villager()).ifPresent(v -> takeOut(server, v));
		}
	}

	/** The villager leaves the world: its full entity data is saved with the claim, then the entity is discarded (not killed). */
	public static void takeOut(MinecraftServer server, Villager v) {
		CaravanState s = state(server);
		Optional<AwayVillager> entry = s.awayEntry(v.getUUID());
		if (entry.isEmpty() || entry.get().gone() || v.isRemoved()) return;
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, v.registryAccess());
		v.saveWithoutId(out);
		CompoundTag tag = out.buildResult();
		String snbt = tag.toString();
		MerchantJob.forget(v.getUUID());
		Workers.holdForCaravan(v, false);
		set(server, s.replaceAway(entry.get().left(snbt)));
		LEAVE_START.remove(v.getUUID());
		v.discard();
		VillageHeart.LOG.info("[caravan] {} {} left the world at {} ({} bytes saved)", entry.get().role(), v.getUUID(), v.blockPosition().toShortString(), snbt.length());
	}

	/** A villager loaded while it should be away: one still walking out leaves now; a stale copy of one already saved is removed. */
	private static void processLoaded(MinecraftServer server) {
		if (LOADED.isEmpty()) return;
		List<Villager> batch = new ArrayList<>(LOADED);
		LOADED.clear();
		if (VillageClaims.current(server).isEmpty()) return;
		try (var t = VillageTicker.section()) {
			CaravanState s = state(server);
			if (s.away().isEmpty()) return;
			for (Villager v : batch) {
				if (v.isRemoved()) continue;
				Optional<AwayVillager> a = s.awayEntry(v.getUUID());
				if (a.isEmpty()) continue;
				if (!a.get().gone()) {
					if (s.clock().phase() == CaravanClock.Phase.AWAY && (CaravanTestSwitch.instantLeave || !LEAVE_START.containsKey(v.getUUID()))) {
						LEAVE_START.putIfAbsent(v.getUUID(), server.overworld().getGameTime());
					}
				} else {
					VillageHeart.LOG.warn("[caravan] a stale copy of away villager {} loaded at {}; it is removed (its saved copy comes home)", v.getUUID(),
							v.blockPosition().toShortString());
					v.discard();
				}
			}
		}
	}

	// ---- the return --------------------------------------------------------------------------------

	/**
	 * The caravan comes home: the villagers come back, the emeralds go to the treasury and the imports into the chests. {@code broken}: the Heart
	 * is being broken mid-trip, so nothing was sold: the goods go back into their chests and the shopping money back to the treasury.
	 */
	public static void comeHome(MinecraftServer server, boolean broken) {
		CaravanState s = state(server);
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null) return;
		Optional<Trip> trip = s.trip();
		BlockPos spot = trip.map(t -> pos(t.spot())).orElse(pos(village.heart()));
		for (AwayVillager a : s.away()) {
			if (a.gone()) putBack(server, village, a, spot);
			LEAVE_START.remove(a.villager());
		}
		s = state(server).withAway(List.of()).withTrip(Optional.empty());
		if (broken) {
			// contracts lapse without a charge; the money the posted contracts hold goes back to the treasury
			int held = s.contracts().held();
			s = s.withContracts(ContractBook.EMPTY);
			set(server, trip.isPresent() ? s.withClock(s.clock().home()) : s);
			trip.ifPresent(t -> {
				pendingDropped.remove(t.number());
				for (Cargo c : t.cargo()) giveBack(server, c.chest(), c.item(), c.count());
				for (ContractCargo c : t.deliveries()) giveBack(server, c.chest(), c.item(), c.count());
				if (t.paid() > 0) Treasury.deposit(server, t.paid(), null);
				VillageHeart.LOG.info("[caravan] trip {} called home: {} cargo stacks and {} contract lots back, {} emeralds refunded", t.number(), t.cargo().size(),
						t.deliveries().size(), t.paid());
			});
			if (held > 0) {
				Treasury.deposit(server, held, null);
				VillageHeart.LOG.info("[caravan] the Heart is broken: {} emeralds held for posted contracts back to the treasury", held);
			}
			return;
		}
		if (trip.isEmpty()) {
			set(server, s);
			return;
		}
		Trip t = trip.get();
		List<Listing> dropped = pendingDropped.getOrDefault(t.number(), List.of());
		pendingDropped.remove(t.number());
		// the contracts: deliveries count (not if robbed), finished and due ones pay or charge, posted ones fill
		List<Contracts.Delivery> delivered = new ArrayList<>();
		for (ContractCargo c : t.deliveries()) delivered.add(new Contracts.Delivery(c.contract(), c.item(), c.count()));
		Contracts.Settlement st = Contracts.settle(s.contracts(), t.number(), t.robbed() ? Contracts.Arrival.ROBBED : Contracts.Arrival.ARRIVED, delivered,
				s.prices(), values(server)::value);
		s = s.withContracts(st.book()).withPrices(st.prices());
		long postedHome = 0;
		if (!t.robbed()) for (Contracts.Fill f : st.fills()) postedHome += f.count();
		if (t.robbed()) {
			s = s.withLastResult(Optional.of(new TripResult(t.number(), t.itemsSold(), 0, List.of(), t.paid(), true, t.guards() > 0, dropped, st.rewards(),
					st.charges(), 0)));
			set(server, s);
			payContracts(server, st, true);
			WorkStats.add("merchant", "robbed", 1);
			tell(server, Component.translatable("message.villageheart.caravan.robbed"));
			VillageHeart.LOG.info("[caravan] trip {} came home robbed: {} items, {} imports and {} contract lots lost", t.number(), t.itemsSold(), t.imports().size(),
					t.deliveries().size());
			return;
		}
		s = s.withLastResult(Optional.of(new TripResult(t.number(), t.itemsSold(), t.emeralds(), t.imports(), t.paid(), false, t.guards() > 0, dropped,
				st.rewards(), st.charges(), postedHome)));
		set(server, s);
		if (t.emeralds() > 0) Treasury.deposit(server, t.emeralds(), null);
		// imports and the posted contracts' goods into the chests of the merchants, in hiring order; what does not fit goes to Storage
		for (Listing l : t.imports()) bringHome(server, village, l.item(), l.count());
		for (Contracts.Fill f : st.fills()) bringHome(server, village, f.item(), f.count());
		payContracts(server, st, false);
		WorkStats.add("merchant", "emeralds", t.emeralds());
		tell(server, Component.translatable("message.villageheart.caravan.back", dev.villageheart.core.Plural.emeralds(t.emeralds()), Integer.toString(t.imports().size())));
		VillageHeart.LOG.info("[caravan] trip {} came home: {} emeralds, {} imports", t.number(), t.emeralds(), t.imports().size());
	}

	/** Goods the caravan brought home: into the merchants' chests in hiring order, then Storage, then the ground. */
	private static void bringHome(MinecraftServer server, VillageState village, String itemId, long count) {
		Identifier key = Identifier.tryParse(itemId);
		if (key == null) return;
		Item item = BuiltInRegistries.ITEM.getValue(key);
		List<WorkerRecord> ms = merchants(village);
		long left = count;
		while (left > 0) {
			ItemStack stack = new ItemStack(item, (int) Math.min(left, item.getDefaultMaxStackSize()));
			left -= stack.getCount();
			for (WorkerRecord m : ms) {
				if (stack.isEmpty()) break;
				stack = insert(chestOf(server, m), stack);
			}
			if (!stack.isEmpty()) {
				BlockPos at = ms.isEmpty() || ms.get(0).chest().isEmpty() ? pos(village.heart()) : pos(ms.get(0).chest().get());
				ServerLevel level = Workers.levelOf(server, village.heart());
				if (level != null) {
					Stockpiles.deposit(level, at, stack);
					drop(level, at, stack);
				}
			}
		}
	}

	/** The contracts' money after a return: rewards and the posted contracts' unfilled money in, charges out; a line for each outcome. */
	private static void payContracts(MinecraftServer server, Contracts.Settlement st, boolean robbed) {
		int in = st.rewards() + st.refunds();
		if (in > 0) Treasury.deposit(server, in, null);
		if (st.charges() > 0) Treasury.spend(server, st.charges());
		for (Contracts.Settled x : st.settled()) {
			String key = switch (x.outcome()) {
				case FULL -> "message.villageheart.caravan.contract_full";
				case PART -> "message.villageheart.caravan.contract_part";
				case MISSED -> "message.villageheart.caravan.contract_missed";
			};
			tell(server, Component.translatable(key, dev.villageheart.core.Plural.emeralds(x.emeralds())));
		}
		long filled = 0;
		for (Contracts.Fill f : st.fills()) filled += f.count();
		if (filled > 0 || st.refunds() > 0) {
			tell(server, Component.translatable(robbed ? "message.villageheart.caravan.posted_robbed" : "message.villageheart.caravan.posted_back",
					Long.toString(filled), dev.villageheart.core.Plural.emeralds(st.refunds())));
		}
		if (st.rewards() > 0) WorkStats.add("merchant", "contract_rewards", st.rewards());
		if (st.charges() > 0) WorkStats.add("merchant", "contract_charges", st.charges());
		if (!st.settled().isEmpty() || !st.fills().isEmpty() || st.refunds() > 0) {
			VillageHeart.LOG.info("[caravan] contracts: {} settled {}, rewards {}, charges {}, posted filled {}, refunded {}", st.settled().size(), st.settled(),
					st.rewards(), st.charges(), st.fills(), st.refunds());
		}
	}

	/** Goods that did not travel go back into the chest they came from, else Storage, else the ground. */
	private static void giveBack(MinecraftServer server, HeartLocation chestAt, String itemId, long count) {
		ServerLevel level = Workers.levelOf(server, chestAt);
		if (level == null) return;
		BlockPos at = pos(chestAt);
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId));
		List<Container> chest = new ArrayList<>();
		if (level.getBlockEntity(at) instanceof Container c) chest.add(c);
		BlockPos other = Pockets.partner(level, at);
		if (other != null && level.getBlockEntity(other) instanceof Container c2) chest.add(c2);
		long left = count;
		while (left > 0) {
			ItemStack stack = new ItemStack(item, (int) Math.min(left, item.getDefaultMaxStackSize()));
			left -= stack.getCount();
			stack = insert(chest, stack);
			if (!stack.isEmpty()) Stockpiles.deposit(level, at, stack);
			drop(level, at, stack);
		}
	}

	/** Back into the world with the same UUID and everything it had: at the spot it left from when that is ticking, else at its workplace. */
	static void putBack(MinecraftServer server, VillageState village, AwayVillager a, BlockPos spot) {
		ServerLevel level = server.overworld();
		CompoundTag tag;
		try {
			tag = TagParser.parseCompoundFully(a.data().orElseThrow());
		} catch (Exception e) {
			VillageHeart.LOG.error("[caravan] the saved data of away villager {} could not be read: {}", a.villager(), e.toString());
			return;
		}
		if (Workers.findLoaded(server, a.villager()).isPresent()) {
			VillageHeart.LOG.warn("[caravan] away villager {} is already in the world; the saved copy is not added", a.villager());
			return;
		}
		Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.LOAD);
		if (v == null) return;
		v.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
		BlockPos at = spot;
		if (!level.isPositionEntityTicking(at)) {
			Optional<WorkerRecord> rec = village.worker(a.villager());
			at = rec.map(r -> pos(r.jobBlock()).above()).orElse(pos(village.heart()).above());
		}
		v.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, v.getYRot(), v.getXRot());
		v.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		v.fallDistance = 0;
		if (!level.addFreshEntity(v)) {
			VillageHeart.LOG.error("[caravan] away villager {} could not be put back at {}", a.villager(), at.toShortString());
			return;
		}
		VillageHeart.LOG.info("[caravan] {} {} is back at {}", a.role(), a.villager(), at.toShortString());
	}

	// ---- the player's settings ---------------------------------------------------------------------

	public static void setRule(MinecraftServer server, String item, @Nullable dev.villageheart.core.market.ExportRule rule) {
		CaravanState s = state(server);
		set(server, s.withRules(s.rules().with(item, rule)));
	}

	public static void setSendGuard(MinecraftServer server, boolean on) { set(server, state(server).withSendGuard(on)); }

	/** Toggles a listing on the shopping list. False when it is not listed or adding it would not fit the merchants' chests. */
	public static boolean toggleListing(MinecraftServer server, int listingId) {
		CaravanState s = state(server);
		if (s.clock().phase() == CaravanClock.Phase.AWAY) return false;
		Listing l = s.listings().byId(listingId).orElse(null);
		if (l == null) return false;
		if (!s.shopping().contains(listingId)) {
			int merchants = VillageClaims.current(server).map(v -> merchants(v).size()).orElse(0);
			if (shoppingSlots(s) + postedSlots(s, s.clock().trip() + 1) + slotsFor(l) > merchants * Balance.CARAVAN_SLOTS_PER_MERCHANT) return false;
		}
		set(server, s.toggleShopping(listingId));
		return true;
	}

	// ---- contracts (phase 2) ------------------------------------------------------------------------

	/** Accepts an offered contract. False when it is not on offer or the village has accepted all it may. */
	public static boolean acceptContract(MinecraftServer server, int id) {
		if (VillageClaims.current(server).isEmpty()) return false;
		CaravanState s = state(server);
		Optional<ContractBook> b = s.contracts().accept(id);
		if (b.isEmpty()) return false;
		set(server, s.withContracts(b.get()));
		VillageHeart.LOG.info("[caravan] contract {} accepted", id);
		return true;
	}

	/** Posts a contract to the towns; the money is taken from the treasury and held. False when it cannot be posted. */
	public static boolean postContract(MinecraftServer server, String item, int count, int held, int ahead) {
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null || values(server).value(item).isEmpty()) return false;
		CaravanState s = state(server);
		int merchants = merchants(village).size();
		long next = s.clock().trip() + 1;
		if (merchants == 0 || shoppingSlots(s) + postedSlots(s, next) + slotsFor(item, count) > merchants * Balance.CARAVAN_SLOTS_PER_MERCHANT) return false;
		Optional<ContractBook> b = s.contracts().post(item, count, held, ahead, s.clock().trip(), village.treasury());
		if (b.isEmpty()) return false;
		int taken = Treasury.spend(server, held);
		if (taken < held) {
			if (taken > 0) Treasury.deposit(server, taken, null);
			return false;
		}
		set(server, state(server).withContracts(b.get()));
		VillageHeart.LOG.info("[caravan] posted a contract: {} x {} for {} emeralds, due trip {}", count, item, held, next + ahead - 1);
		return true;
	}

	/** Cancels a posted contract before the caravan leaves; the held money goes back to the treasury. */
	public static boolean cancelPosted(MinecraftServer server, int id) {
		if (VillageClaims.current(server).isEmpty()) return false;
		CaravanState s = state(server);
		Optional<ContractBook.Cancelled> c = s.contracts().cancel(id, s.clock().trip());
		if (c.isEmpty()) return false;
		set(server, s.withContracts(c.get().book()));
		if (c.get().refund() > 0) Treasury.deposit(server, c.get().refund(), null);
		VillageHeart.LOG.info("[caravan] posted contract {} cancelled: {} emeralds back", id, c.get().refund());
		return true;
	}

	/** Today's living price of one item (0 when it has no value). */
	public static double priceNow(MinecraftServer server, String item) {
		var v = values(server).value(item);
		return v.isPresent() ? state(server).prices().price(item, v.getAsDouble()) : 0;
	}

	public static int shoppingSlots(CaravanState s) {
		int n = 0;
		for (int id : s.shopping()) n += s.listings().byId(id).map(Caravans::slotsFor).orElse(0);
		return n;
	}

	public static int shoppingCost(CaravanState s) {
		int n = 0;
		for (int id : s.shopping()) n += s.listings().byId(id).map(Listing::price).orElse(0);
		return n;
	}

	private record CachedView(MinecraftServer server, int tick, CaravanState state, dev.villageheart.core.heart.TradeView view) {}

	@Nullable private static CachedView cachedView;

	/** The Trade tab's view (#91, step 7), built at most once every 20 ticks unless the caravan changed. */
	public static dev.villageheart.core.heart.TradeView tradeView(MinecraftServer server) {
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null) return dev.villageheart.core.heart.TradeView.EMPTY;
		CaravanState s = state(server);
		int tick = server.getTickCount();
		CachedView c = cachedView;
		if (c != null && c.server() == server && c.state().equals(s) && tick >= c.tick() && tick - c.tick() < INTERVAL) return c.view();
		List<dev.villageheart.core.market.TradeViewBuilder.OnHand> onHand = new ArrayList<>();
		for (StockGood<StackKey> g : stockGoods(server)) onHand.add(new dev.villageheart.core.market.TradeViewBuilder.OnHand(g.id(), g.count(), g.nutritionEach() > 0, g.gear()));
		int guards = 0;
		for (WorkerRecord w : village.workers()) if (w.jobId().equals(JobType.GUARD.id())) guards++;
		ItemValues values = values(server);
		var view = dev.villageheart.core.market.TradeViewBuilder.build(s, values::value, onHand, VillageClaims.data(server).market().reserves(),
				merchants(village).size(), guards, merchantLevel(server, village), Balance.CARAVAN_SLOTS_PER_MERCHANT, Caravans::slotsFor,
				(item, count) -> slotsFor(item, count));
		cachedView = new CachedView(server, tick, s, view);
		return view;
	}

	static void tell(MinecraftServer server, Component line) {
		Optional<VillageState> village = VillageClaims.current(server);
		if (village.isEmpty()) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (village.get().rankOf(p.getUUID()).atLeast(Rank.RESIDENT)) p.sendSystemMessage(line);
		}
	}

	/** Sorted for tests and the tab: the cargo of the trip on the road, by item. */
	public static Map<String, Long> cargoByItem(Trip t) {
		Map<String, Long> m = new LinkedHashMap<>();
		t.cargo().stream().sorted(Comparator.comparing(Cargo::item)).forEach(c -> m.merge(c.item(), c.count(), Long::sum));
		return m;
	}
}
