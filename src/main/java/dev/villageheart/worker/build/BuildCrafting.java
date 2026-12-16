package dev.villageheart.worker.build;

import dev.villageheart.VillageHeart;
import dev.villageheart.build.BuildJobs;
import dev.villageheart.build.BuildRuntime;
import dev.villageheart.build.CraftOrders;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.blueprint.BuildJob;
import dev.villageheart.core.blueprint.BuilderPlanner.Action;
import dev.villageheart.core.blueprint.BuilderPlanner.Type;
import dev.villageheart.core.blueprint.CraftChain;
import dev.villageheart.core.blueprint.Material;
import dev.villageheart.core.building.BuildingRequirements;
import dev.villageheart.core.cook.BatchMath;
import dev.villageheart.core.cook.FuelTable;
import dev.villageheart.core.job.WorkClock;
import dev.villageheart.core.job.WorkSpeed;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.stock.Reservations;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.stock.StackKey;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.cook.CookCatalog;
import dev.villageheart.worker.cook.KitchenVisuals;
import dev.villageheart.worker.job.CampContainers;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

/**
 * The builder's crafting (docs/plans/blueprint-book-only.md, step 3). When the next material of a build is not in Storage but the build system
 * has reserved raw materials for it ({@link CraftOrders}), the builder takes them out of Storage in one trip, walks to the hut's crafting table
 * and furnace and makes the chain step by step: a craft takes {@link Balance#BUILD_CRAFT_UNITS} work units, a smelt
 * {@link Balance#BUILD_SMELT_UNITS} an item, the furnace shows lit meanwhile. The product is then carried for the build like anything fetched
 * from Storage. Every run is one atomic change of the inventory, so an interruption loses nothing: what is left over is handed in as spoil and
 * the build system plans again.
 */
public final class BuildCrafting {
	private static final String JOB = "builder";
	private static final double CHEST_REACH = 2.0;
	private static final double CLOSEST = 3.0;
	private static final int RETRY = 100;

	private BuildCrafting() {}

	enum Phase { FETCH, STEPS }

	/** One crafting session of a builder (transient). */
	static final class Session {
		final CraftOrders.Order order;
		Phase phase = Phase.FETCH;
		int step;
		int runsDone;
		@Nullable
		WorkClock clock;
		@Nullable
		BlockPos station;
		boolean atStation;

		Session(CraftOrders.Order order) { this.order = order; }
	}

	// ---- what the builder may do ----------------------------------------------------------------------

	/** The crafting table or furnace of the builder's hut nearest to its Builder's Table, from the building's latest scan; null when none. */
	@Nullable
	static BlockPos station(ServerLevel level, WorkerData data, String key) {
		var view = CampContainers.building(level.getServer(), data.building());
		if (view.isEmpty() || view.get().latestScan().isEmpty()) return null;
		BlockPos from = new BlockPos(data.jobBlock().x(), data.jobBlock().y(), data.jobBlock().z());
		BlockPos best = null;
		for (Pos p : view.get().latestScan().get().positions(key)) {
			BlockPos b = new BlockPos(p.x(), p.y(), p.z());
			if (best == null || b.distSqr(from) < best.distSqr(from)) best = b;
		}
		return best;
	}

	private static boolean standing(ServerLevel level, BlockPos pos, boolean furnace) {
		if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return false;
		return level.getBlockState(pos).is(furnace ? Blocks.FURNACE : Blocks.CRAFTING_TABLE);
	}

	/** The build's order for this material, when this builder has the stations to carry it out; null otherwise. */
	@Nullable
	static CraftOrders.Order orderFor(ServerLevel level, WorkerData data, BuildRuntime rt, BuildJob job, Material m) {
		CraftOrders.Order o = rt.crafts.get(job.id());
		if (o == null || o.started || !o.material.id().equals(m.id())) return null;
		if (station(level, data, BuildingRequirements.CRAFTING_TABLE) == null) return null;
		if (o.chain.needsFurnace() && station(level, data, BuildingRequirements.FURNACE) == null) return null;
		return o;
	}

	/** What a builder in a session does not hand in to Storage: every item the order uses or makes. */
	static int keep(Villager v, String itemId) {
		if (!(v.level() instanceof ServerLevel level)) return 0;
		BuilderState ws = BuildRuntime.get(level.getServer()).builders.get(v.getUUID());
		return ws != null && ws.session != null && ws.session.order.involves(itemId) ? 512 : 0;
	}

	// ---- session life ---------------------------------------------------------------------------------

	/** Takes the order up: the next ticks fetch the raw items and make the chain. */
	static void begin(ServerLevel level, Villager v, WorkerData data, BuildRuntime rt, BuilderState ws, BuildJob job, long now) {
		CraftOrders.Order o = rt.crafts.get(job.id());
		if (o == null || o.started || now < ws.craftRetryAt) {
			ws.action = new Action(Type.YIELD, null);
			return;
		}
		o.started = true;
		o.owner = v.getUUID();
		ws.craftOrder = o;
		ws.session = new Session(o);
		ws.walk.clear();
		VillageHeart.LOG.info("Builder {} makes {} x{} for build {}: {}", v.getUUID(), o.item(), o.made, job.id(), steps(o));
	}

	private static List<String> steps(CraftOrders.Order o) {
		List<String> out = new ArrayList<>();
		for (CraftChain.Step s : o.chain.steps()) out.add(s.recipe().id() + " x" + s.runs());
		return out;
	}

	/** Ends the session and forgets the order; the build system plans again (and the leftovers are spoil). */
	static void abort(ServerLevel level, BuildRuntime rt, BuilderState ws, long now, int retry, String why) {
		CraftOrders.Order o = ws.craftOrder;
		if (o != null) {
			rt.crafts.remove(o.build, o);
			VillageHeart.LOG.info("Builder crafting for build {} stops: {}", o.build, why);
		}
		ws.session = null;
		ws.craftOrder = null;
		ws.walk.clear();
		ws.craftRetryAt = now + retry;
		ws.needsPlan = true;
		unlight(level, ws);
	}

	/** The behaviour ended (night, panic, raid, fired). */
	static void stop(ServerLevel level, BuildRuntime rt, BuilderState ws) {
		if (ws.session != null) abort(level, rt, ws, level.getGameTime(), 0, "the builder stopped working");
		unlight(level, ws);
	}

	/** Called every tick: a furnace the builder lit goes out as soon as no session needs it. */
	static void settle(ServerLevel level, BuilderState ws) {
		if (ws.session == null && ws.litAt != null) unlight(level, ws);
	}

	private static void light(ServerLevel level, BuilderState ws, BlockPos furnace) {
		if (furnace.equals(ws.litAt)) return;
		unlight(level, ws);
		KitchenVisuals.light(level, furnace, true);
		ws.litAt = furnace;
	}

	private static void unlight(ServerLevel level, BuilderState ws) {
		if (ws.litAt == null) return;
		KitchenVisuals.light(level, ws.litAt, false);
		ws.litAt = null;
	}

	// ---- running ---------------------------------------------------------------------------------------

	static void run(ServerLevel level, Villager v, WorkerData data, BuildRuntime rt, BuilderState ws, BuildJob job, long now) {
		Session s = ws.session;
		if (s == null) {
			ws.needsPlan = true;
			return;
		}
		if (rt.crafts.get(job.id()) != s.order) {
			abort(level, rt, ws, now, 0, "the order was dropped");
			return;
		}
		if (s.phase == Phase.FETCH) fetch(level, v, rt, ws, s, job, now);
		else work(level, v, data, rt, ws, s, job, now);
	}

	private static int freeSlots(SimpleContainer inv) {
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).isEmpty()) n++;
		return n;
	}

	private static int count(SimpleContainer inv, Item item) {
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty() && st.getItem() == item && st.getComponentsPatch().isEmpty()) n += st.getCount();
		}
		return n;
	}

	private static void remove(SimpleContainer inv, Item item, int n) {
		int left = n;
		for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty() || st.getItem() != item || !st.getComponentsPatch().isEmpty()) continue;
			int take = Math.min(left, st.getCount());
			st.shrink(take);
			left -= take;
		}
		inv.setChanged();
	}

	@Nullable
	private static Item item(String id) { return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(null); }

	/** Walks to the Storage that holds the raw items and takes all of them in one go. */
	private static void fetch(ServerLevel level, Villager v, BuildRuntime rt, BuilderState ws, Session s, BuildJob job, long now) {
		MinecraftServer server = level.getServer();
		Reservations<StackKey> res = Stockpiles.reservations(server);
		if (!ws.walk.active()) {
			BlockPos target = null;
			for (StackKey key : s.order.raw.keySet()) {
				if (res.reservedBy(job.id(), key) <= 0) continue;
				var at = Stockpiles.nearestHolding(level, v.blockPosition(), key, job.id());
				if (at.isPresent()) {
					target = at.get();
					break;
				}
			}
			if (target == null) {
				abort(level, rt, ws, now, RETRY, "the raw materials are gone from Storage");
				return;
			}
			ws.walk.begin(target, CHEST_REACH, now);
			return;
		}
		WalkTo.State st = ws.walk.tick(v, now);
		if (st == WalkTo.State.WALKING) return;
		if (st == WalkTo.State.UNREACHABLE) {
			abort(level, rt, ws, now, RETRY * 2, "Storage cannot be reached");
			return;
		}
		ws.walk.clear();
		SimpleContainer inv = v.getInventory();
		// a villager has few slots: what it carries for the build goes back to Storage first when the order would not fit
		Map<String, Integer> rawIds = new HashMap<>();
		for (Map.Entry<StackKey, Integer> e : s.order.raw.entrySet()) {
			rawIds.merge(BuiltInRegistries.ITEM.getKey(e.getKey().item()).toString(), e.getValue(), Integer::sum);
		}
		if (freeSlots(inv) < Math.min(inv.getContainerSize(), rawIds.size() + 2)) {
			Map<String, Integer> kept = new HashMap<>(job.carried());
			BuilderJob.returnCarried(level, v, kept);
			BuilderJob.save(server, job, job.cursor(), kept, v.getUUID());
		}
		boolean complete = true;
		for (Map.Entry<StackKey, Integer> e : s.order.raw.entrySet()) {
			StackKey key = e.getKey();
			int left = Math.min(e.getValue(), res.reservedBy(job.id(), key));
			if (left < e.getValue()) complete = false;
			while (left > 0) {
				ItemStack got = Stockpiles.withdraw(level, v.blockPosition(), key, left, job.id());
				if (got.isEmpty()) {
					complete = false;
					break;
				}
				int n = got.getCount();
				ItemStack rest = inv.addItem(got.copy());
				if (!rest.isEmpty()) {
					n -= rest.getCount();
					BuildJobs.store(level, new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ()), rest);
					complete = false;
					left = 0;
				}
				left -= n;
			}
		}
		if (!complete) {
			abort(level, rt, ws, now, RETRY, "Storage did not hold everything that was reserved");
			return;
		}
		WorkStats.add(JOB, "fetches", 1);
		s.phase = Phase.STEPS;
	}

	/** Makes the chain: for each step walk to its station and run it, one work-clock unit at a time. */
	private static void work(ServerLevel level, Villager v, WorkerData data, BuildRuntime rt, BuilderState ws, Session s, BuildJob job, long now) {
		List<CraftChain.Step> list = s.order.chain.steps();
		if (s.step >= list.size()) {
			finish(level, v, rt, ws, s, job, now);
			return;
		}
		CraftChain.Step step = list.get(s.step);
		boolean smelt = step.recipe().kind() == CraftChain.Kind.SMELT;
		if (s.station == null) {
			BlockPos at = station(level, data, smelt ? BuildingRequirements.FURNACE : BuildingRequirements.CRAFTING_TABLE);
			if (at == null || !standing(level, at, smelt)) {
				abort(level, rt, ws, now, RETRY * 3, "the " + (smelt ? "furnace" : "crafting table") + " is gone");
				return;
			}
			s.station = at;
			s.clock = new WorkClock(smelt ? Balance.BUILD_SMELT_UNITS : Balance.BUILD_CRAFT_UNITS);
			s.atStation = false;
			ws.walk.begin(at, Balance.BUILD_STATION_REACH, CLOSEST, now);
			if (!smelt) unlight(level, ws);
		}
		if (!s.atStation) {
			WalkTo.State st = ws.walk.tick(v, now);
			if (st == WalkTo.State.WALKING) return;
			if (st == WalkTo.State.UNREACHABLE) {
				abort(level, rt, ws, now, RETRY * 2, "the station cannot be reached");
				return;
			}
			ws.walk.clear();
			s.atStation = true;
		}
		if (!standing(level, s.station, smelt)) {
			abort(level, rt, ws, now, RETRY * 3, "the station was removed");
			return;
		}
		v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(s.station));
		if (smelt) light(level, ws, s.station);
		int units = s.clock.tick(WorkSpeed.untooled(data.level(), data.needs()));
		while (units-- > 0) {
			if (!runOnce(level, v, step.recipe(), s.station, smelt)) {
				abort(level, rt, ws, now, RETRY, "the builder lacks what " + step.recipe().id() + " needs (carrying " + describe(v.getInventory()) + ")");
				return;
			}
			v.swing(InteractionHand.MAIN_HAND);
			v.getBrain().setMemory(MemoryModuleType.LAST_WORKED_AT_POI, now);
			WorkStats.add(JOB, smelt ? "items_smelted" : "items_crafted", 1);
			if (++s.runsDone >= step.runs()) {
				s.step++;
				s.runsDone = 0;
				s.station = null;
				s.clock = null;
				break;
			}
		}
	}

	/**
	 * One run of a recipe, atomically: the ingredients out of the inventory (the kind it holds most of, for a tag), for a smelt 200 heat out of
	 * the furnace's bank (a fuel item burns into the bank when it is short), the product in. False, nothing changed, when something is missing.
	 */
	private static boolean runOnce(ServerLevel level, Villager v, CraftChain.Recipe recipe, BlockPos station, boolean smelt) {
		SimpleContainer inv = v.getInventory();
		Map<Item, Integer> take = new LinkedHashMap<>();
		for (CraftChain.Ingredient ing : recipe.ingredients()) {
			int need = ing.count();
			List<Item> options = new ArrayList<>();
			for (String id : ing.options()) {
				Item it = item(id);
				if (it != null) options.add(it);
			}
			options.sort((a, b) -> Integer.compare(count(inv, b) - take.getOrDefault(b, 0), count(inv, a) - take.getOrDefault(a, 0)));
			for (Item it : options) {
				int t = Math.min(count(inv, it) - take.getOrDefault(it, 0), need);
				if (t <= 0) continue;
				take.merge(it, t, Integer::sum);
				need -= t;
				if (need == 0) break;
			}
			if (need > 0) return false;
		}
		Item fuel = null;
		int bank = 0;
		HeartLocation furnace = null;
		if (smelt) {
			furnace = VillageClaims.locate(level, station);
			final HeartLocation here = furnace;
			bank = VillageClaims.current(level.getServer()).map(vs -> vs.smokerHeat(here)).orElse(0);
			if (bank < FuelTable.HEAT_PER_ITEM) {
				for (Item candidate : fuelCandidates(inv)) {
					if (count(inv, candidate) - take.getOrDefault(candidate, 0) >= 1) {
						fuel = candidate;
						break;
					}
				}
				if (fuel == null) return false;
				bank += CookCatalog.heat(fuel).getAsInt();
			}
			bank -= FuelTable.HEAT_PER_ITEM;
		}
		// commit
		for (Map.Entry<Item, Integer> e : take.entrySet()) remove(inv, e.getKey(), e.getValue());
		if (fuel != null) remove(inv, fuel, 1);
		if (smelt) {
			final int heat = Math.max(0, bank);
			final HeartLocation at = furnace;
			VillageClaims.data(level.getServer()).update(vs -> vs.withSmokerHeat(at, heat));
		}
		Item out = item(recipe.output());
		if (out != null) {
			ItemStack rest = inv.addItem(new ItemStack(out, recipe.outputCount()));
			if (!rest.isEmpty()) BuildJobs.store(level, new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ()), rest);
		}
		return true;
	}

	private static String describe(SimpleContainer inv) {
		Map<String, Integer> have = new java.util.TreeMap<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty()) have.merge(BuiltInRegistries.ITEM.getKey(st.getItem()) + (st.getComponentsPatch().isEmpty() ? "" : "*"), st.getCount(), Integer::sum);
		}
		return have.toString();
	}

	/** The fuel items in the inventory, coal and charcoal before logs (the Cook's order). */
	private static List<Item> fuelCandidates(SimpleContainer inv) {
		List<String> ids = new ArrayList<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty() || !st.getComponentsPatch().isEmpty() || !CookCatalog.isFuel(st.getItem())) continue;
			String id = CookCatalog.id(st.getItem());
			if (!ids.contains(id)) ids.add(id);
		}
		List<Item> out = new ArrayList<>();
		for (String id : BatchMath.fuelOrder(ids)) {
			Item it = item(id);
			if (it != null) out.add(it);
		}
		return out;
	}

	/** The chain is done: what it made is carried for the build. */
	private static void finish(ServerLevel level, Villager v, BuildRuntime rt, BuilderState ws, Session s, BuildJob job, long now) {
		MinecraftServer server = level.getServer();
		CraftChain.Step last = s.order.chain.steps().get(s.order.chain.steps().size() - 1);
		Item product = item(last.recipe().output());
		BuildJob fresh = BuildJobs.find(server, job.id()).orElse(null);
		if (product != null && fresh != null) {
			int made = last.runs() * last.recipe().outputCount();
			Map<String, Integer> carried = new HashMap<>(fresh.carried());
			String id = last.recipe().output();
			int already = carried.getOrDefault(id, 0);
			int add = Math.min(made, Math.max(0, count(v.getInventory(), product) - already));
			if (add > 0) {
				carried.merge(id, add, Integer::sum);
				BuilderJob.save(server, fresh, fresh.cursor(), carried, v.getUUID());
			}
		}
		rt.crafts.remove(job.id(), s.order);
		ws.session = null;
		ws.craftOrder = null;
		ws.needsPlan = true;
		unlight(level, ws);
		WorkStats.add(JOB, "crafts", 1);
	}
}
