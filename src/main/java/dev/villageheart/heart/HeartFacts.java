package dev.villageheart.heart;

import dev.villageheart.building.Buildings;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.building.BuildingRequirements;
import dev.villageheart.core.building.BuildingStatus;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.building.Requirements;
import dev.villageheart.core.building.Verdict;
import dev.villageheart.core.heart.ActivityKind;
import dev.villageheart.core.heart.AlertLine;
import dev.villageheart.core.heart.DetailKind;
import dev.villageheart.core.heart.NeedsFlags;
import dev.villageheart.core.heart.RowStatus;
import dev.villageheart.core.heart.TextLine;
import dev.villageheart.core.heart.VillageFacts;
import dev.villageheart.core.heart.VillageFacts.BuildingFact;
import dev.villageheart.core.heart.VillageFacts.JobFact;
import dev.villageheart.core.heart.VillageFacts.StockFacts;
import dev.villageheart.core.heart.VillageFacts.StockItemFact;
import dev.villageheart.core.heart.VillageFacts.VillagerFact;
import dev.villageheart.core.siege.SiegeAlerts;
import dev.villageheart.core.stock.StockSnapshot;
import dev.villageheart.core.worker.JobSlots;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.SiteView;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.core.worker.WeatherShelter;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.stock.StackKey;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.world.VillageCensus;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.worker.Workers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;

/**
 * Collects the plain facts the Heart screen shows (server thread, never loads chunks). One game world holds one village, so
 * the cache is keyed by the tick and the claim epoch; {@link #invalidate} drops it after an action.
 */
public final class HeartFacts {
	private HeartFacts() {}

	public static final TagKey<Item> NOT_VILLAGE_FOOD = TagKey.create(Registries.ITEM,
			Identifier.fromNamespaceAndPath("villageheart", "not_village_food"));

	/** Test hook: how many real collects ran. */
	public static int collectCount;

	private static MinecraftServer cachedServer;
	private static int cachedTick = -1;
	private static int cachedEpoch = -1;
	private static Optional<VillageFacts> cached = Optional.empty();

	/** Facts for this tick, collected at most once however many viewers ask. */
	public static Optional<VillageFacts> cached(MinecraftServer server) {
		int tick = server.getTickCount();
		int epoch = VillageClaims.data(server).epoch();
		if (cachedServer != server || cachedTick != tick || cachedEpoch != epoch) {
			cached = collect(server);
			cachedServer = server;
			cachedTick = tick;
			cachedEpoch = epoch;
		}
		return cached;
	}

	/** Forget everything (server stopping: the integrated server is reused between worlds). */
	public static void reset() {
		invalidate();
		cachedEpoch = -1;
	}

	public static void invalidate() {
		cachedServer = null;
		cachedTick = -1;
		cached = Optional.empty();
	}

	public static Optional<VillageFacts> collect(MinecraftServer server) {
		Optional<VillageState> opt = VillageClaims.current(server);
		if (opt.isEmpty()) return Optional.empty();
		collectCount++;
		VillageState state = opt.get();

		List<Villager> census = VillageCensus.of(server, state);
		Map<UUID, Villager> loaded = new HashMap<>();
		int babies = 0;
		for (Villager v : census) {
			loaded.put(v.getUUID(), v);
			if (v.isBaby()) babies++;
		}

		List<VillagerFact> villagers = new ArrayList<>();
		Set<UUID> workerIds = new HashSet<>();
		int adults = 0;
		long eats = 0; // #132: what they eat a day, with each one's appetite
		for (Villager v : census) if (v.isBaby()) eats += VillageCensus.eats(server, v.getUUID(), true);
		int index = 0;
		for (WorkerRecord rec : state.workers()) {
			workerIds.add(rec.villager());
			Villager v = loaded.get(rec.villager());
			if (v == null) v = Workers.findLoaded(server, rec.villager()).orElse(null);
			WorkerStatus status = Workers.status(server, rec);
			boolean striker = onStrike(server, rec);
			if (v == null) {
				// a striker is on strike wherever it stands; its paid flag comes from the payroll, so it is right while it is unloaded
				villagers.add(new VillagerFact(rec.villager(), "", index++, rec.jobId(), "", rec.level(), 0, striker ? NeedsFlags.of(true, true, false) : NeedsFlags.UNKNOWN,
						striker ? ActivityKind.ON_STRIKE : ActivityKind.AWAY, status == WorkerStatus.WORKPLACE_INVALID, false, false, false,
						dev.villageheart.core.heart.GuardShiftView.of(state.guardShift(rec.villager())), state.guardRole(rec.villager())));
				if (!loaded.containsKey(rec.villager())) {
					adults++;
					eats += VillageCensus.eats(server, rec.villager(), false);
				}
				continue;
			}
			Optional<WorkerData> data = WorkerAttachments.get(v);
			int level = data.map(WorkerData::level).orElse(1);
			int xp = data.map(WorkerData::xp).orElse(0);
			NeedsFlags needs = data.map(d -> NeedsFlags.of(d.needs().fed(), d.needs().housed(), d.needs().paid() && !striker))
					.orElse(NeedsFlags.UNKNOWN);
			// a hidden miner that cannot come up (no free cell) says so, not "Away (mining)" (#24)
			boolean awayWorking = dev.villageheart.worker.job.AwayTrips.isAway(v) && status != WorkerStatus.SITE_UNREACHABLE;
			ActivityKind activity = striker ? ActivityKind.ON_STRIKE : awayWorking ? ActivityKind.AWAY_WORKING : switch (status) {
				case STORAGE_FULL -> ActivityKind.STORAGE_FULL;
				case STORAGE_UNREACHABLE -> ActivityKind.STORAGE_UNREACHABLE;
				case NEEDS_TOOL -> switch (dev.villageheart.worker.gear.SelfCraftRuntime.blockOf(server, rec.villager())) {
					case NO_MATERIALS -> ActivityKind.TOOL_NO_MATERIALS;
					case NO_SPACE -> ActivityKind.TOOL_NO_SPACE;
					case null -> ActivityKind.NEEDS_TOOL;
				};
				case NO_WORK -> {
					ActivityKind smith = dev.villageheart.worker.smith.SmithRuntime.activity(server, rec.villager());
					yield smith != null ? smith : ActivityKind.NO_WORK;
				}
				case SITE_UNREACHABLE -> ActivityKind.SITE_UNREACHABLE;
				case NEEDS_MATERIALS -> ActivityKind.NEEDS_MATERIALS;
				case BLOCKED -> ActivityKind.BLOCKED;
				case TOO_HUNGRY -> ActivityKind.TOO_HUNGRY;
				case ON_STRIKE -> ActivityKind.ON_STRIKE;
				case NEEDS_FUEL -> ActivityKind.NEEDS_FUEL;
				case MAKING_WOODEN_TOOL -> ActivityKind.MAKING_WOODEN_TOOL;
				case MAKING_STONE_TOOL -> ActivityKind.MAKING_STONE_TOOL;
				case DAILY_LIMIT -> ActivityKind.DAILY_LIMIT;
				case TREASURY_FULL -> ActivityKind.TREASURY_FULL;
				case NEEDS_FLAG -> ActivityKind.NEEDS_FLAG;
				case NEEDS_CHEST -> ActivityKind.NEEDS_CHEST;
				case NEEDS_FEED -> ActivityKind.NEEDS_FEED;
				default -> {
					ActivityKind smith = dev.villageheart.worker.smith.SmithRuntime.activity(server, rec.villager());
					if (smith != null) yield smith;
					var repair = dev.villageheart.core.heart.RepairActivity.of(dev.villageheart.worker.build.WallRepair.line(v.getUUID()));
					yield repair.isPresent() ? repair.get() : activityOf(v);
				}
			};
			activity = activity.withMood(data.map(d -> d.needs().cheerful()).orElse(false)); // #116: "Cheerful" while it works
			villagers.add(new VillagerFact(v.getUUID(), name(v), index++, rec.jobId(), professionOf(v), level, xp, needs, activity,
					status == WorkerStatus.WORKPLACE_INVALID, false, false, true,
					dev.villageheart.core.heart.GuardShiftView.of(state.guardShift(rec.villager())), state.guardRole(rec.villager())));
			if (!v.isBaby()) {
				adults++;
				eats += VillageCensus.eats(server, rec.villager(), false);
			}
		}
		for (Villager v : census) {
			if (v.isBaby() || workerIds.contains(v.getUUID())) continue;
			adults++;
			eats += VillageCensus.eats(server, v.getUUID(), false);
			boolean nitwit = v.getVillagerData().profession().is(VillagerProfession.NITWIT);
			boolean none = v.getVillagerData().profession().is(VillagerProfession.NONE);
			villagers.add(new VillagerFact(v.getUUID(), name(v), -1, "", professionOf(v), 0, 0, NeedsFlags.UNKNOWN, activityOf(v),
					false, nitwit, v.getVillagerXp() > 0 || (!none && !nitwit), true));
		}

		// Buildings, beds
		List<BuildingFact> buildings = new ArrayList<>();
		int beds = 0;
		for (Buildings.BuildingView b : Buildings.all(server)) {
			HeartLocation loc = VillageClaims.locate(b.level(), b.marker());
			Optional<Verdict> verdict = b.verdict();
			RowStatus status;
			if (verdict.isPresent() && verdict.get().deferred()) status = RowStatus.DEFERRED;
			else status = switch (verdict.map(Verdict::status).orElse(b.status())) {
				case VALID -> RowStatus.VALID;
				case INVALID -> RowStatus.INVALID;
				case UNCHECKED -> RowStatus.UNCHECKED;
			};
			List<TextLine> reasons = new ArrayList<>();
			verdict.ifPresent(vd -> vd.reasons().forEach(r -> reasons.add(new TextLine(r.translationKey(), r.message()))));
			// an outdoor site has no room requirements (and no detail line): the Heart screen used to throw for a registered Mineshaft
			DetailKind detail = b.type().kind() != dev.villageheart.core.building.BuildingKind.ROOM ? DetailKind.NONE
					: switch (BuildingRequirements.of(b.type()).detail()) {
						case WORKER_SLOTS -> DetailKind.WORKER_SLOTS;
						case HOMES -> DetailKind.HOMES;
						case CONTAINERS -> DetailKind.CONTAINERS;
						case NONE -> DetailKind.NONE;
					};
			int count = verdict.map(Verdict::slots).orElse(0);
			if (status == RowStatus.VALID && b.type() == BuildingType.HOUSE) beds += count;
			buildings.add(new BuildingFact(b.type().id(), loc.x(), loc.y(), loc.z(), status, reasons, detail, count,
					state.workersAt(loc).size(), state.appeal().house(loc)));
		}

		// Jobs and slots
		List<JobFact> jobs = new ArrayList<>();
		int workerSlots = 0;
		for (JobType job : JobType.values()) {
			List<SiteView> sites = Workers.jobSites().sites(server, job);
			for (SiteView s : sites) workerSlots += s.slots();
			jobs.add(new JobFact(job.id(), JobSlots.freeSlots(sites, state.workers()).size(),
					job.tier().ordinal() > state.tier().ordinal()));
		}

		java.util.List<Integer> levels = new ArrayList<>();
		for (WorkerRecord rec : state.workers()) levels.add(rec.level());
		int strikers = VillageClaims.data(server).payroll().map(p -> p.strikers(workerIds)).orElse(0);
		Set<UUID> censusIds = loaded.keySet();
		dev.villageheart.core.tier.TierInputs tierInputs = dev.villageheart.tier.TierFacts.inputs(server, state, censusIds);
		java.util.List<dev.villageheart.core.heart.AlertLine> extra = new java.util.ArrayList<>();
		state.threats().raid().ifPresent(raid -> extra.add(dev.villageheart.core.raid.RaidAlerts.line(raid)));
		if (state.threats().raid().isEmpty() && state.threats().pending().isPresent()) {
			extra.add(dev.villageheart.core.raid.RaidAlerts.pending());
		}
		state.threats().siege().filter(r -> r.spawned() > 0).ifPresent(r -> extra.add(dev.villageheart.core.siege.SiegeAlerts.siege(r.left())));
		java.util.List<dev.villageheart.core.heart.DeathRow> deaths = new java.util.ArrayList<>();
		for (dev.villageheart.core.death.DeathEntry e : state.deaths().recent(dev.villageheart.core.heart.HeartLimits.MAX_DEATH_ROWS)) {
			deaths.add(new dev.villageheart.core.heart.DeathRow(e.name(), e.jobId(), e.cause(), e.day(), e.duringRaid()));
		}
		extra.addAll(defenceAlerts(state));
		return Optional.of(new VillageFacts(state.ownerName(), state.tier(), state.treasury(), adults, babies, beds, workerSlots,
				villagers, jobs, buildings, stock(server, state, eats), extra, members(server, state), builds(server),
				dev.villageheart.core.economy.WageRules.bill(levels), strikers, tierInputs.population(),
				dev.villageheart.core.tier.TierGoals.evaluate(state.tier(), tierInputs, state.tierProgress()), deaths,
				state.deaths().nextSeq(), eats, people(server, state, census, villagers), state.appeal(),
				dev.villageheart.mood.Moods.village(server, state)));
	}

	/**
	 * The Population tab's list (#132): every worker (loaded or not) and every other villager loaded in the claim, babies too, with their
	 * traits and each worker's team effect.
	 */
	private static dev.villageheart.core.heart.PeopleView people(MinecraftServer server, VillageState state, List<Villager> census,
			List<VillagerFact> facts) {
		var book = state.people();
		List<dev.villageheart.core.heart.PeoplePages.Resident> residents = new ArrayList<>();
		Map<UUID, List<UUID>> coworkers = new HashMap<>();
		Set<UUID> listed = new HashSet<>();
		for (VillagerFact f : facts) {
			listed.add(f.id());
			String name = !f.customName().isBlank() ? f.customName() : !book.nameOf(f.id()).isEmpty() ? book.nameOf(f.id())
					: dev.villageheart.core.heart.VillagerNames.of(f.id());
			int kind = f.worker() ? dev.villageheart.core.heart.PeopleView.PersonRow.WORKER
					: f.nitwit() ? dev.villageheart.core.heart.PeopleView.PersonRow.NITWIT : dev.villageheart.core.heart.PeopleView.PersonRow.UNEMPLOYED;
			residents.add(new dev.villageheart.core.heart.PeoplePages.Resident(f.id(), name, f.jobId(), f.worker() ? Math.max(1, f.level()) : 0, kind));
			if (f.worker()) coworkers.put(f.id(), dev.villageheart.people.PeopleBook.coworkers(state, f.id()));
		}
		for (Villager v : census) {
			if (!v.isBaby() || !listed.add(v.getUUID())) continue;
			residents.add(new dev.villageheart.core.heart.PeoplePages.Resident(v.getUUID(), dev.villageheart.people.PeopleBook.name(v), "", 0,
					dev.villageheart.core.heart.PeopleView.PersonRow.BABY));
		}
		return dev.villageheart.core.heart.PeoplePages.view(book, residents, coworkers, dev.villageheart.people.PeopleSwitch.live);
	}

	/** Damaged walls, when any cell is cracked or breached. */
	private static List<AlertLine> defenceAlerts(VillageState state) {
		var damage = state.threats().damage();
		boolean builder = false;
		for (WorkerRecord w : state.workers()) if (JobType.BUILDER.id().equals(w.jobId())) builder = true;
		return SiegeAlerts.alert(damage.breached().size(), damage.cracked().size(), state.threats().underAttack(), builder)
				.map(List::of).orElse(List.of());
	}

	/** The builds in progress, oldest first (M20). */
	private static List<dev.villageheart.core.heart.BuildRow> builds(MinecraftServer server) {
		List<dev.villageheart.core.heart.BuildRow> out = new ArrayList<>();
		for (dev.villageheart.build.BuildSystem.BuildView b : dev.villageheart.build.BuildSystem.views(server)) {
			out.add(new dev.villageheart.core.heart.BuildRow(b.job().shownId(), b.job().ground().x(), b.job().ground().y(), b.job().ground().z(),
					b.status(), b.placed(), b.total(), b.line(), b.missing(), b.builderName()));
		}
		return out;
	}

	/** The owner, every known player and every online player the village has not seen yet (online Visitors are always rankable). */
	private static List<VillageFacts.MemberFact> members(MinecraftServer server, VillageState state) {
		List<VillageFacts.MemberFact> out = new ArrayList<>();
		Set<UUID> seen = new HashSet<>();
		out.add(member(server, state, state.owner()));
		seen.add(state.owner());
		for (dev.villageheart.core.KnownPlayer k : state.known()) {
			if (seen.add(k.id())) out.add(member(server, state, k.id()));
		}
		for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (seen.add(p.getUUID())) out.add(member(server, state, p.getUUID()));
		}
		return out;
	}

	private static VillageFacts.MemberFact member(MinecraftServer server, VillageState state, UUID id) {
		return new VillageFacts.MemberFact(id, dev.villageheart.rank.Members.displayName(server, state, id), state.rankOf(id),
				dev.villageheart.rank.Members.online(server, id) != null);
	}

	private static StockFacts stock(MinecraftServer server, VillageState state, long demand) {
		StockSnapshot<StackKey> snap = Stockpiles.snapshot(server);
		// what the market may sell, per item id: the sum over the plain variants (M22 plan 3.5); the population is the one counted above
		var market = dev.villageheart.market.Markets.state(server);
		// #91: what the next caravan would take of each item
		Map<String, Long> forSale = dev.villageheart.market.Markets.forSale(server, demand);
		List<StockItemFact> items = new ArrayList<>();
		for (Map.Entry<String, Long> e : snap.totalsBy(StackKey::id).entrySet()) {
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(e.getKey()));
			FoodProperties food = item.components().get(DataComponents.FOOD);
			boolean village = !item.builtInRegistryHolder().is(NOT_VILLAGE_FOOD);
			items.add(new StockItemFact(e.getKey(), e.getValue(), food == null ? 0 : food.nutrition(), village, forSale.getOrDefault(e.getKey(), 0L)));
		}
		int lastTrip = dev.villageheart.market.Caravans.state(server).lastResult().map(r -> r.emeralds()).orElse(0);
		int merchants = (int) state.workers().stream().filter(w -> w.jobId().equals(JobType.MERCHANT.id())).count();
		return new StockFacts(items, snap.sites(), snap.unknownSites(), snap.containers(), snap.slots(), snap.freeSlots(),
				Stockpiles.alert(server), market.reserves(), lastTrip, merchants);
	}

	private static String name(Villager v) {
		return v.hasCustomName() ? v.getCustomName().getString() : "";
	}

	private static String professionOf(Villager v) {
		return v.getVillagerData().profession().unwrapKey().map(k -> k.identifier().toString()).orElse("");
	}

	/** On strike from the payroll, even when the workplace is also missing (status then reads workplace invalid). A merchant never strikes. */
	private static boolean onStrike(MinecraftServer server, WorkerRecord rec) {
		return dev.villageheart.economy.Wages.onStrike(server, rec.villager())
				&& JobType.byId(rec.jobId()).map(dev.villageheart.core.economy.StrikeRules::mayStrike).orElse(true);
	}

	public static ActivityKind activityOf(Villager v) {
		if (dev.villageheart.worker.guard.Guards.isGuard(v)) {
			if (dev.villageheart.worker.guard.GuardCombat.engaged(v)) return ActivityKind.FIGHTING;
			if (v.level() instanceof ServerLevel sl && WeatherShelter.guardWaits(dev.villageheart.worker.WorkWeather.precipitating(sl, v),
					v.getBrain().isActive(dev.villageheart.worker.guard.GuardActivities.DUTY),
					v.isSleeping() || v.getBrain().isActive(Activity.REST))) return ActivityKind.OUT_OF_THE_RAIN;
			// the training day: the status says so whether or not there is a Training Yard to spar at (M18 r3)
			if (dev.villageheart.worker.guard.GuardAttachments.get(v).training(v.level().getDayTime()) && !dev.villageheart.worker.guard.GuardAttachments.get(v).wounded()) return ActivityKind.TRAINING;
			var mode = dev.villageheart.worker.guard.GuardRuntime.modeOf(v.getUUID());
			// #52: an archer on duty without a bow fights with a sword, and the tab says so
			if (v.getBrain().isActive(dev.villageheart.worker.guard.GuardActivities.DUTY) && mode != dev.villageheart.worker.guard.GuardRuntime.Mode.EQUIP
					&& dev.villageheart.worker.guard.Guards.isArcher(v) && !dev.villageheart.worker.guard.Guards.holdsBow(v)) return ActivityKind.NO_BOW;
			if (v.getBrain().isActive(dev.villageheart.worker.guard.GuardActivities.DUTY)) {
				return switch (mode) {
					case EQUIP -> ActivityKind.EQUIPPING;
					case FIGHT -> ActivityKind.FIGHTING;
					default -> ActivityKind.PATROLLING;
				};
			}
			if (v.getBrain().isActive(dev.villageheart.worker.guard.GuardActivities.OFF)) {
				return mode == dev.villageheart.worker.guard.GuardRuntime.Mode.SPAR ? ActivityKind.TRAINING : ActivityKind.IDLE;
			}
			if (v.getBrain().isActive(Activity.REST) && dev.villageheart.worker.guard.GuardAttachments.get(v).wounded()) return ActivityKind.WOUNDED;
		}
		Optional<Activity> act = v.getBrain().getActiveNonCoreActivity();
		if (act.isEmpty()) return ActivityKind.OTHER;
		Activity a = act.get();
		if (a == Activity.WORK) return ActivityKind.WORKING;
		if (a == Activity.IDLE) return ActivityKind.IDLE;
		if (a == WorkerBrain.GO_HOME) return ActivityKind.GOING_HOME;
		if (a == Activity.REST) return v.isSleeping() ? ActivityKind.SLEEPING : ActivityKind.RESTING;
		if (a == Activity.PANIC) return ActivityKind.PANICKING;
		if (a == WorkerBrain.SHELTER) return dev.villageheart.worker.shelter.ShelterRuntime.hasTarget(v) ? ActivityKind.SHELTERING : ActivityKind.NO_SHELTER;
		if (a == WorkerBrain.RAIN) return ActivityKind.OUT_OF_THE_RAIN;
		if (a == Activity.HIDE || a == Activity.RAID || a == Activity.PRE_RAID) return ActivityKind.HIDING;
		if (a == Activity.MEET) return ActivityKind.MEETING;
		if (a == WorkerBrain.TAVERN) return ActivityKind.AT_TAVERN;
		return ActivityKind.OTHER;
	}
}
