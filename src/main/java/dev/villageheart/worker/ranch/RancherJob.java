package dev.villageheart.worker.ranch;

import dev.villageheart.VillageHeart;
import dev.villageheart.building.Buildings;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.job.ToolKind;
import dev.villageheart.core.job.WorkUnit;
import dev.villageheart.core.ranch.AnimalKind;
import dev.villageheart.core.ranch.PenRules;
import dev.villageheart.core.ranch.PenScanner;
import dev.villageheart.core.ranch.RancherPlanner;
import dev.villageheart.core.ranch.RancherPlanner.Action;
import dev.villageheart.core.ranch.RancherPlanner.Decision;
import dev.villageheart.core.ranch.RancherPlanner.Note;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.DepositTrip;
import dev.villageheart.worker.WorkXp;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.Workers;
import dev.villageheart.worker.job.CampTools;
import dev.villageheart.worker.job.ItemPickup;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkStats;
import dev.villageheart.worker.job.WorkerStatuses;
import dev.villageheart.worker.job.WorkstationStand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The rancher at its Barn and pens (#61, DESIGN 5.4). Every {@link Balance#RANCHER_PLAN_TICKS} it asks {@link RancherPlanner} about each
 * linked pen, in turn, and carries out the first thing there is to do: fetch feed from Storage, feed an animal, cull one, shear a sheep or
 * pick up what lies in a pen. While a pen waits (a baby growing up, pairs breeding) it looks at the next one; with nothing to do anywhere
 * it waits by the waiting pen, or stands at its Feed Trough. Drops, wool and eggs go to Storage once it has nothing to do (a deposit trip).
 *
 * <p>What a pen did today ({@link PenDay}) is transient: after a restart the morning routine may run again, which is harmless (parents
 * that bred are on their cooldown, and a cull only goes down to the limit).
 */
public final class RancherJob {
	public static final String JOB = "rancher";
	static final boolean TRACE = Boolean.getBoolean("villageheart.rancher.trace");
	private static final double ITEM_REACH = 1.5;

	private RancherJob() {}

	/** What happened at one pen on one day. */
	static final class PenDay {
		long day = Long.MIN_VALUE;
		boolean feedingDone, cullDone, needsFeed;
		long fedAt;

		void roll(long today) {
			if (day == today) return;
			day = today;
			feedingDone = false;
			cullDone = false;
			needsFeed = false;
			fedAt = 0;
		}
	}

	static final class State {
		final WalkTo walk = new WalkTo();
		Decision decision;
		HeartLocation pen;
		AnimalKind kind;
		long lastPlan = Long.MIN_VALUE;
		long lastHit = Long.MIN_VALUE / 2;
		long walkStarted;
		long backoffUntil;
		/** The Storage anchor a feed fetch walks to. */
		BlockPos stop;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();
	private static final Map<HeartLocation, PenDay> PEN_DAYS = new HashMap<>();

	static void trace(String fmt, Object... args) {
		if (TRACE) VillageHeart.LOG.info("[rancher] " + fmt, args);
	}

	public static void forget(UUID villager) { STATES.remove(villager); }

	public static void clearForTests() {
		STATES.clear();
		PEN_DAYS.clear();
	}

	/** Test hook: the rancher's current decision, or null. */
	public static @Nullable Decision decisionOf(UUID villager) {
		State s = STATES.get(villager);
		return s == null ? null : s.decision;
	}

	/** Test hook: the pen's morning routine is over today (fed and culled). */
	public static boolean morningDone(HeartLocation pen, long dayTime) {
		PenDay d = PEN_DAYS.get(pen);
		return d != null && d.day == Math.floorDiv(dayTime, (long) Balance.DAY_TICKS) && d.feedingDone && d.cullDone;
	}

	private static State state(UUID id) { return STATES.computeIfAbsent(id, k -> new State()); }

	private static PenDay penDay(HeartLocation pen, long dayTime) {
		PenDay d = PEN_DAYS.computeIfAbsent(pen, k -> new PenDay());
		d.roll(Math.floorDiv(dayTime, (long) Balance.DAY_TICKS));
		return d;
	}

	// ---- keep / deposit / self-craft hooks ---------------------------------------------------------

	/** The rancher keeps the feed it carries (up to a stack of each); everything else it picked up is handed in. */
	public static int keep(Villager v, Item item) {
		String id = BuiltInRegistries.ITEM.getKey(item).toString();
		for (AnimalKind k : AnimalKind.values()) if (k.eats(id)) return item.getDefaultMaxStackSize();
		return 0;
	}

	/** A deposit trip now: something to hand in, and nothing to do at the pens (or a decision that waits). */
	public static boolean depositNow(Villager v) {
		State s = STATES.get(v.getUUID());
		return s == null || s.decision == null || !s.decision.busy();
	}

	/** The self-craft may take over between two actions (not in the middle of a cull). */
	public static boolean atBoundary(Villager v) {
		State s = STATES.get(v.getUUID());
		return s == null || s.decision == null || s.decision.action() != Action.CULL;
	}

	// ---- behaviour entry points ---------------------------------------------------------------------

	public static void tick(ServerLevel level, Villager v, long now) {
		WorkerData data = v.getAttached(WorkerAttachments.WORKER);
		if (data == null || data.job() != JobType.RANCHER) return;
		if (Workers.tripRunning(v)) return; // a deposit trip owns the walk
		if (dev.villageheart.worker.gear.SelfCraftJob.tick(level, v, now)) return; // making its own sword
		State ws = state(v.getUUID());
		if (ws.decision == null || now - ws.lastPlan >= Balance.RANCHER_PLAN_TICKS) plan(level, v, data, ws, now);
		run(level, v, data, ws, now);
	}

	public static void stop(ServerLevel level, Villager v) {
		dev.villageheart.worker.gear.SelfCraftJob.stop(level, v);
		State ws = STATES.get(v.getUUID());
		if (ws == null) return;
		ws.walk.release(v);
		ws.decision = null;
		Stockpiles.reservations(level.getServer()).release(v.getUUID());
	}

	// ---- planning -----------------------------------------------------------------------------------

	/** A linked, valid pen with its last survey. */
	record LinkedPen(HeartLocation loc, ServerLevel level, BlockPos marker, PenScanner.PenScan scan) {}

	static List<LinkedPen> pens(MinecraftServer server, HeartLocation barn) {
		List<LinkedPen> out = new ArrayList<>();
		for (Buildings.BuildingView b : Buildings.valid(server, BuildingType.PEN)) {
			if (b.link() == null) continue;
			String dim = b.level().dimension().identifier().toString();
			if (!dim.equals(barn.dimension()) || b.link().getX() != barn.x() || b.link().getY() != barn.y() || b.link().getZ() != barn.z()) continue;
			HeartLocation loc = new HeartLocation(dim, b.marker().getX(), b.marker().getY(), b.marker().getZ());
			Optional<PenScanner.PenScan> scan = Buildings.penScan(server, loc);
			if (scan.isPresent() && scan.get().fencedIn()) out.add(new LinkedPen(loc, b.level(), b.marker(), scan.get()));
		}
		out.sort(Comparator.comparingDouble(p -> p.marker().distSqr(new BlockPos(barn.x(), barn.y(), barn.z()))));
		return out;
	}

	private static int carried(Villager v, AnimalKind kind) {
		int n = 0;
		SimpleContainer inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && kind.eats(BuiltInRegistries.ITEM.getKey(s.getItem()).toString())) n += s.getCount();
		}
		return n;
	}

	private static long inStorage(MinecraftServer server, AnimalKind kind) {
		long n = 0;
		for (String id : kind.feeds()) n += Stockpiles.count(server, BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id)));
		return n;
	}

	static RancherPlanner.Pen view(ServerLevel level, LinkedPen pen, AnimalKind kind, PenDay day, long now) {
		List<RancherPlanner.Animal> animals = new ArrayList<>();
		List<Animal> live = new ArrayList<>(PenAnimals.animals(level, pen.scan()));
		live.sort(Comparator.comparingInt(Entity::getId));
		for (Animal a : live) {
			if (PenAnimals.kindOf(a).orElse(null) != kind) continue;
			boolean baby = a.isBaby();
			boolean wool = a instanceof Sheep s && s.readyForShearing();
			animals.add(new RancherPlanner.Animal(a.getId(), baby, baby ? -a.getAge() : 0, !baby && a.getAge() == 0 && a.canFallInLove(),
					a.isInLove(), wool));
		}
		int items = PenAnimals.items(level, pen.scan()).size();
		return new RancherPlanner.Pen(kind, PenRules.limit(pen.scan().area()), animals, day.feedingDone, now - day.fedAt, day.cullDone, items);
	}

	private static void plan(ServerLevel level, Villager v, WorkerData data, State ws, long now) {
		ws.lastPlan = now;
		MinecraftServer server = level.getServer();
		Optional<WorkerRecord> rec = VillageClaims.current(server).flatMap(s -> s.worker(v.getUUID()));
		Decision before = ws.decision;
		HeartLocation beforePen = ws.pen;
		ws.decision = RancherPlanner.IDLE; // replanned every RANCHER_PLAN_TICKS, not every tick
		ws.pen = null;
		if (rec.isEmpty()) return;
		UUID id = v.getUUID();
		if (Workers.status(server, rec.get()) == WorkerStatus.WORKPLACE_INVALID) return;
		List<LinkedPen> pens = pens(server, data.building());
		if (pens.isEmpty()) {
			setStatus(id, WorkerStatus.NO_WORK);
			return;
		}
		boolean weapon = CampTools.lease(server, v, ToolKind.AXE_OR_SWORD) instanceof CampTools.Held;
		boolean shears = RanchGear.shears(server, v).isPresent();
		long dayTime = level.getDayTime();
		Decision chosen = null, waiting = null;
		LinkedPen chosenPen = null, waitingPen = null;
		AnimalKind chosenKind = null;
		boolean needsFeed = false, needsWeapon = false;
		for (LinkedPen pen : pens) {
			if (pen.level() != level) continue;
			Optional<AnimalKind> kind = PenRules.kind(new dev.villageheart.core.ranch.PenFacts(true, pen.scan().area(), PenAnimals.count(level, pen.scan())));
			if (kind.isEmpty()) continue;
			PenDay day = penDay(pen.loc(), dayTime);
			RancherPlanner.Rancher r = new RancherPlanner.Rancher(carried(v, kind.get()), inStorage(server, kind.get()), weapon, shears);
			Decision d = RancherPlanner.decide(view(level, pen, kind.get(), day, now), r);
			if (TRACE && (d.action() == Action.CULL || d.action() == Action.CULL_DONE || d.action() == Action.WAIT_BREED)) {
				RancherPlanner.Pen pv = view(level, pen, kind.get(), day, now);
				trace("{} @{} pen view: {} adults, {} babies, {} in love, cull {}", v.getId(), now, pv.adults(), pv.babies(),
						pv.animals().stream().filter(RancherPlanner.Animal::inLove).count(), RancherPlanner.cullCount(pv));
				StringBuilder all = new StringBuilder();
				for (Animal a : level.getEntitiesOfClass(Animal.class, PenAnimals.box(pen.scan()).inflate(3), x -> true)) {
					all.append(' ').append(a.getId()).append(":age").append(a.getAge()).append(a.isInLove() ? ":love" + a.getInLoveTime() : "")
							.append(PenAnimals.inside(pen.scan(), a) ? "" : ":OUT@" + a.blockPosition().toShortString());
				}
				trace("{} @{} animals{}", v.getId(), now, all);
			}
			for (int i = 0; i < 3 && (d.action() == Action.FEEDING_DONE || d.action() == Action.CULL_DONE || d.action() == Action.CALM); i++) {
				if (d.action() == Action.CALM) {
					for (Animal a : PenAnimals.animals(level, pen.scan())) if (PenAnimals.kindOf(a).orElse(null) == kind.get() && a.isInLove()) a.resetLove();
				} else if (d.action() == Action.FEEDING_DONE) {
					day.feedingDone = true;
					day.fedAt = now;
					if (d.note() == Note.NEEDS_FEED) day.needsFeed = true;
					WorkStats.add(JOB, "feedings", 1);
				} else {
					day.cullDone = true;
				}
				trace("{} @{} pen {} {}", v.getId(), now, pen.loc(), d.action());
				d = RancherPlanner.decide(view(level, pen, kind.get(), day, now), r);
			}
			needsFeed |= day.needsFeed;
			needsWeapon |= d.note() == Note.NEEDS_WEAPON;
			if (chosen == null && d.busy()) {
				chosen = d;
				chosenPen = pen;
				chosenKind = kind.get();
			} else if (waiting == null && (d.action() == Action.WAIT_BREED || d.action() == Action.WAIT_GROW)) {
				waiting = d;
				waitingPen = pen;
			}
		}
		Decision next = chosen != null ? chosen : waiting != null ? waiting : RancherPlanner.IDLE;
		LinkedPen at = chosen != null ? chosenPen : waitingPen;
		if (before == null || !next.equals(before) || at == null || !at.loc().equals(beforePen)) {
			trace("{} @{} plan {} at {}", v.getId(), now, next, at == null ? "-" : at.loc());
			ws.walk.release(v);
			ws.walkStarted = now;
			ws.stop = null;
		}
		ws.decision = next;
		ws.pen = at == null ? null : at.loc();
		ws.kind = chosenKind;
		if (needsWeapon) setStatus(id, WorkerStatus.NEEDS_TOOL);
		else if (needsFeed) setStatus(id, WorkerStatus.NEEDS_FEED);
		else setStatus(id, null);
	}

	/** Sets a status this job owns; the others (strike, hunger, storage ...) are left alone. */
	private static void setStatus(UUID id, @Nullable WorkerStatus s) {
		WorkerStatus now = WorkerStatuses.get(id);
		boolean ours = now == null || now == WorkerStatus.NO_WORK || now == WorkerStatus.NEEDS_FEED || now == WorkerStatus.NEEDS_TOOL
				|| now == WorkerStatus.SITE_UNREACHABLE;
		if (ours && now != s) WorkerStatuses.set(id, s);
	}

	// ---- acting -------------------------------------------------------------------------------------

	private static void run(ServerLevel level, Villager v, WorkerData data, State ws, long now) {
		Decision d = ws.decision;
		if (now < ws.backoffUntil) return;
		if (d == null || ws.pen == null) {
			idle(level, v, data, ws, now);
			return;
		}
		switch (d.action()) {
			case FETCH_FEED -> fetch(level, v, ws, d, now);
			case FEED -> feed(level, v, ws, d, now);
			case CULL -> cull(level, v, ws, d, now);
			case SHEAR -> shear(level, v, ws, d, now);
			case PICK_UP -> pickUp(level, v, ws, now);
			case WAIT_BREED, WAIT_GROW -> waitBy(level, v, ws, now);
			default -> idle(level, v, data, ws, now);
		}
	}

	private static void idle(ServerLevel level, Villager v, WorkerData data, State ws, long now) {
		HeartLocation jb = data.jobBlock();
		if (!jb.dimension().equals(level.dimension().identifier().toString())) return;
		BlockPos target = new BlockPos(jb.x(), jb.y(), jb.z());
		if (dev.villageheart.worker.job.IdleFidget.tick(level, v, target, now)) return; // a fidget step near the stand (#94)
		if (WorkstationStand.at(v, target)) {
			ws.walk.release(v);
			return;
		}
		BlockPos spot = WorkstationStand.spot(level, target, v.position());
		if (!ws.walk.active() || !ws.walk.target().equals(spot)) ws.walk.begin(spot, spot.equals(target) ? Balance.JOB_BLOCK_REACH : WorkstationStand.REACH, now);
		if (ws.walk.tick(v, now) == WalkTo.State.UNREACHABLE) {
			ws.walk.clear();
			ws.backoffUntil = now + 100;
		}
	}

	/** Walks towards {@code target}; true once within {@code reach}. A walk that fails or takes too long plans again after a pause. */
	private static boolean approach(Villager v, State ws, BlockPos target, double reach, long now) {
		if (v.position().distanceTo(Vec3.atBottomCenterOf(target)) <= reach) {
			ws.walk.release(v);
			return true;
		}
		if (!ws.walk.active()) {
			ws.walk.begin(target, reach, reach + 1.0, now);
			ws.walkStarted = now;
		} else if (!ws.walk.target().equals(target)) {
			ws.walk.retarget(target);
		}
		WalkTo.State st = ws.walk.tick(v, now);
		if (st == WalkTo.State.ARRIVED) return true;
		if (st == WalkTo.State.UNREACHABLE || now - ws.walkStarted > Balance.RANCHER_WALK_TICKS) {
			trace("{} @{} cannot reach {}: {}", v.getId(), now, target, ws.walk.reason());
			ws.walk.clear();
			ws.decision = null;
			ws.backoffUntil = now + 60;
		}
		return false;
	}

	private static @Nullable Animal animal(ServerLevel level, Decision d) {
		if (d.target().isEmpty()) return null;
		Entity e = level.getEntity(d.target().getAsInt());
		return e instanceof Animal a && a.isAlive() ? a : null;
	}

	private static boolean near(Villager v, Entity e) { return v.distanceTo(e) <= Balance.RANCHER_REACH; }

	private static void fetch(ServerLevel level, Villager v, State ws, Decision d, long now) {
		AnimalKind kind = ws.kind;
		if (kind == null) return;
		java.util.function.Predicate<dev.villageheart.stock.StackKey> match = k -> kind.eats(k.id());
		if (ws.stop == null) {
			Optional<BlockPos> a = Stockpiles.nearestHolding(level, v.blockPosition(), match);
			if (a.isEmpty()) {
				ws.decision = null; // gone meanwhile: the next plan sees no feed
				return;
			}
			ws.stop = a.get();
		}
		if (!approach(v, ws, ws.stop, 2.5, now)) return;
		int need = d.count();
		while (need > 0) {
			ItemStack got = Stockpiles.withdrawFirst(level, ws.stop, match, need, v.getUUID());
			if (got.isEmpty()) break;
			int n = got.getCount();
			ItemStack rest = dev.villageheart.worker.pocket.Pockets.insertGoods(v, got);
			if (!rest.isEmpty()) Stockpiles.depositHere(level, ws.stop, rest);
			need -= n - rest.getCount();
			if (!rest.isEmpty()) break;
		}
		WorkStats.add(JOB, "feed_fetched", d.count() - Math.max(0, need));
		trace("{} @{} fetched {} feed ({} short)", v.getId(), now, d.count() - Math.max(0, need), Math.max(0, need));
		ws.stop = null;
		ws.decision = null;
	}

	private static void feed(ServerLevel level, Villager v, State ws, Decision d, long now) {
		Animal a = animal(level, d);
		if (a == null || !a.canFallInLove() || a.getAge() != 0) {
			ws.decision = null;
			return;
		}
		v.getLookControl().setLookAt(a);
		if (!near(v, a) && !approach(v, ws, a.blockPosition(), Balance.RANCHER_REACH - 0.5, now)) return;
		SimpleContainer inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty() || !a.isFood(s)) continue;
			s.shrink(1);
			if (s.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
			inv.setChanged();
			v.swing(InteractionHand.MAIN_HAND);
			a.setInLove(null);
			WorkXp.award(v, WorkUnit.RANCH_WORK, 1);
			WorkStats.add(JOB, "fed", 1);
			trace("{} @{} fed {} {}", v.getId(), now, a.getType(), a.getId());
			break;
		}
		ws.decision = null; // plan the next one at once
	}

	private static void cull(ServerLevel level, Villager v, State ws, Decision d, long now) {
		Animal a = animal(level, d);
		if (a == null) {
			ws.decision = null;
			return;
		}
		v.getLookControl().setLookAt(a);
		if (!near(v, a)) {
			approach(v, ws, a.blockPosition(), Balance.RANCHER_REACH - 0.5, now);
			return;
		}
		ws.walk.release(v);
		if (now - ws.lastHit < Balance.RANCHER_HIT_TICKS) return;
		CampTools.Result lease = CampTools.lease(level.getServer(), v, ToolKind.AXE_OR_SWORD);
		if (!(lease instanceof CampTools.Held held)) {
			ws.decision = null; // the weapon went: the next plan says so
			return;
		}
		ws.lastHit = now;
		v.swing(InteractionHand.MAIN_HAND);
		float damage = RanchGear.damage(held.lease().stack());
		a.hurtServer(level, level.damageSources().mobAttack(v), damage);
		WorkStats.add(JOB, "hits", 1);
		if (!a.isAlive() || a.isDeadOrDying()) {
			CampTools.use(level, held.lease(), Balance.RANCHER_WEAR_PER_CULL);
			WorkXp.award(v, WorkUnit.RANCH_WORK, 1);
			WorkStats.add(JOB, "culled", 1);
			trace("{} @{} culled {} {}", v.getId(), now, a.getType(), a.getId());
			ws.decision = null;
		}
	}

	private static void shear(ServerLevel level, Villager v, State ws, Decision d, long now) {
		if (!(animal(level, d) instanceof Sheep sheep) || !sheep.readyForShearing()) {
			ws.decision = null;
			return;
		}
		v.getLookControl().setLookAt(sheep);
		if (!near(v, sheep) && !approach(v, ws, sheep.blockPosition(), Balance.RANCHER_REACH - 0.5, now)) return;
		Optional<RanchGear.Shears> shears = RanchGear.shears(level.getServer(), v);
		if (shears.isEmpty()) {
			ws.decision = null;
			return;
		}
		v.swing(InteractionHand.MAIN_HAND);
		sheep.shear(level, SoundSource.NEUTRAL, shears.get().stack());
		RanchGear.wear(level, shears.get(), Balance.RANCHER_SHEARS_WEAR);
		WorkXp.award(v, WorkUnit.RANCH_WORK, 1);
		WorkStats.add(JOB, "sheared", 1);
		trace("{} @{} sheared {}", v.getId(), now, sheep.getId());
		ws.decision = null;
	}

	private static void pickUp(ServerLevel level, Villager v, State ws, long now) {
		Optional<PenScanner.PenScan> scan = ws.pen == null ? Optional.empty() : Buildings.penScan(level.getServer(), ws.pen);
		if (scan.isEmpty()) {
			ws.decision = null;
			return;
		}
		ItemEntity best = null;
		for (ItemEntity i : PenAnimals.items(level, scan.get())) {
			if (!ItemPickup.fits(v, i)) continue;
			if (best == null || i.distanceToSqr(v) < best.distanceToSqr(v)) best = i;
		}
		if (best == null) {
			ws.decision = null; // nothing that fits: a deposit trip comes first
			ws.backoffUntil = now + 40;
			return;
		}
		if (v.distanceTo(best) > ITEM_REACH && !approach(v, ws, best.blockPosition(), ITEM_REACH, now)) return;
		int taken = ItemPickup.collect(v, best);
		if (taken > 0) {
			WorkXp.award(v, WorkUnit.RANCH_WORK, 1);
			WorkStats.add(JOB, "picked_up", taken);
		}
		ws.decision = null;
	}

	private static void waitBy(ServerLevel level, Villager v, State ws, long now) {
		Optional<PenScanner.PenScan> scan = Buildings.penScan(level.getServer(), ws.pen);
		BlockPos marker = new BlockPos(ws.pen.x(), ws.pen.y(), ws.pen.z());
		if (scan.isEmpty()) return;
		if (v.position().distanceTo(Vec3.atCenterOf(marker)) <= 4.0) {
			ws.walk.release(v);
			return;
		}
		approach(v, ws, marker, 3.5, now);
	}

	/** Per-kind feed counts the rancher carries (tests). */
	public static Map<AnimalKind, Integer> carriedFeed(Villager v) {
		Map<AnimalKind, Integer> out = new EnumMap<>(AnimalKind.class);
		for (AnimalKind k : AnimalKind.values()) out.put(k, carried(v, k));
		return out;
	}

	/** True when it carries something it hands in (deposit trips, tests). */
	public static boolean carriesProducts(Villager v) { return DepositTrip.load(v) > 0; }
}
