package dev.villageheart.tavern;

import dev.villageheart.building.Buildings;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.building.BuildingStatus;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.room.Pos;
import dev.villageheart.core.room.RoomScan;
import dev.villageheart.core.tavern.TavernEvening;
import dev.villageheart.core.tavern.TavernEvening.Plan;
import dev.villageheart.core.tavern.TavernSeats;
import dev.villageheart.core.tavern.TavernTables;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.worker.WorkerAttachments;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import org.jetbrains.annotations.Nullable;

/**
 * The village's taverns and who goes to them tonight (#116). The rules are {@link TavernEvening}; this reads the valid Tavern buildings
 * from their latest room scan (tables, spots round them, the floor, the note block and the jukebox), decides each hired worker's evening
 * plan, gives out the spots, and remembers a goer that found no way to its tavern (it goes home instead, for that day).
 */
public final class Taverns {
	private Taverns() {}

	/**
	 * One valid tavern as its scan saw it. {@code spots} are the cells round the tables a villager can stand on (air at the feet and the head,
	 * floor below), in {@link TavernEvening#spots} order; {@code floor} every such cell of the room (where extra goers mill about).
	 */
	public record Site(ServerLevel level, BlockPos marker, RoomScan scan, List<BlockPos> tables, List<BlockPos> spots, List<BlockPos> floor,
			@Nullable BlockPos noteBlock, @Nullable BlockPos jukebox) {
		/** True when the villager is in the room (its feet in an air cell of the scan). */
		public boolean inside(Villager v) {
			return v.level() == level && scan.contains(new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ()));
		}

		public Pos markerPos() { return new Pos(marker.getX(), marker.getY(), marker.getZ()); }
	}

	/** Sites by marker, rebuilt only when the building's scan changes. */
	private static final Map<BlockPos, Site> BY_MARKER = new ConcurrentHashMap<>();
	/** The valid sites of the current tick. */
	private static List<Site> tickSites = List.of();
	private static long tickSitesAt = Long.MIN_VALUE;
	private static MinecraftServer tickSitesServer;
	/** Seats of each tavern (by marker), runtime only. */
	private static final Map<BlockPos, TavernSeats> SEATS = new HashMap<>();
	/** The day each villager found no way to its tavern: it goes home that evening. Runtime only. */
	private static final Map<Villager, Long> NO_ROUTE = new WeakHashMap<>();
	/** Tests: who goes tonight, in place of the roll. */
	private static final Map<UUID, Boolean> GOES_FOR_TEST = new ConcurrentHashMap<>();

	public static void setGoesForTest(UUID villager, @Nullable Boolean goes) {
		if (goes == null) GOES_FOR_TEST.remove(villager);
		else GOES_FOR_TEST.put(villager, goes);
	}

	public static void resetForTests() {
		GOES_FOR_TEST.clear();
		synchronized (NO_ROUTE) {
			NO_ROUTE.clear();
		}
		synchronized (SEATS) {
			SEATS.clear();
		}
		BY_MARKER.clear();
		tickSitesAt = Long.MIN_VALUE;
		tickSitesServer = null;
		TavernShow.resetForTests();
		TavernMusicSystem.resetForTests();
	}

	/** Every valid tavern of the village (the same list all tick). */
	public static List<Site> sites(MinecraftServer server) {
		long now = server.getTickCount();
		if (tickSitesServer == server && tickSitesAt == now) return tickSites;
		List<Site> out = new ArrayList<>();
		for (Buildings.BuildingView b : Buildings.all(server)) {
			if (b.type() != BuildingType.TAVERN || b.status() != BuildingStatus.VALID || b.latestScan().isEmpty()) continue;
			RoomScan scan = b.latestScan().get();
			Site s = BY_MARKER.get(b.marker());
			if (s == null || s.scan() != scan || s.level() != b.level()) {
				s = siteOf(b.level(), b.marker(), scan);
				BY_MARKER.put(b.marker(), s);
			}
			out.add(s);
		}
		tickSites = List.copyOf(out);
		tickSitesAt = now;
		tickSitesServer = server;
		return tickSites;
	}

	static Site siteOf(ServerLevel level, BlockPos marker, RoomScan scan) {
		List<Pos> tables = TavernTables.find(scan.contents());
		List<BlockPos> spots = new ArrayList<>();
		for (Pos p : TavernEvening.spots(tables)) if (standable(scan, p)) spots.add(block(p));
		List<BlockPos> floor = new ArrayList<>();
		for (long c : scan.interior()) {
			Pos p = Pos.unpack(c);
			if (standable(scan, p)) floor.add(block(p));
		}
		floor.sort(null);
		List<BlockPos> tableBlocks = tables.stream().map(Taverns::block).toList();
		List<Pos> notes = scan.positions("minecraft:note_block"), boxes = scan.positions("minecraft:jukebox");
		return new Site(level, marker, scan, tableBlocks, List.copyOf(spots), List.copyOf(floor),
				notes.isEmpty() ? null : block(notes.get(0)), boxes.isEmpty() ? null : block(boxes.get(0)));
	}

	/** Air at the feet and the head and a floor below, as the scan saw the room. */
	private static boolean standable(RoomScan scan, Pos p) {
		return scan.contains(p) && scan.contains(p.above()) && scan.shell().contains(p.below().pack());
	}

	private static BlockPos block(Pos p) { return new BlockPos(p.x(), p.y(), p.z()); }

	private static boolean hired(Villager v) {
		WorkerData d = v.getAttached(WorkerAttachments.WORKER);
		return d != null && !dev.villageheart.worker.guard.Guards.isGuard(v);
	}

	/**
	 * This worker's evening: no tavern in its level (or not a hired worker, or a guard, who keeps its shift) is {@link Plan#NO_TAVERN};
	 * otherwise the day's roll, and a goer that found no way to the tavern today goes home.
	 */
	public static Plan plan(ServerLevel level, Villager v) {
		if (!hired(v)) return Plan.NO_TAVERN;
		boolean any = false;
		for (Site s : sites(level.getServer())) if (s.level() == level) any = true;
		if (!any) return Plan.NO_TAVERN;
		long day = TavernEvening.day(level.getDayTime());
		Boolean forced = GOES_FOR_TEST.get(v.getUUID());
		double chance = dev.villageheart.core.people.TraitEffects.tavernChance(dev.villageheart.people.PeopleBook.traits(v)); // #132: Social, Homebody
		boolean goes = forced != null ? forced : TavernEvening.goes(v.getUUID(), day, chance);
		if (goes && noRoute(v, day)) goes = false;
		return goes ? Plan.TAVERN : Plan.HOME;
	}

	/** The tavern this worker goes to: the one nearest its workplace (or itself), in its level. */
	public static Optional<Site> siteFor(ServerLevel level, Villager v) {
		List<Site> mine = new ArrayList<>();
		List<Pos> at = new ArrayList<>();
		for (Site s : sites(level.getServer())) {
			if (s.level() != level) continue;
			mine.add(s);
			at.add(s.markerPos());
		}
		if (mine.isEmpty()) return Optional.empty();
		WorkerData d = v.getAttached(WorkerAttachments.WORKER);
		HeartLocation work = d == null ? null : d.building();
		Pos from = work != null && work.dimension().equals(level.dimension().identifier().toString())
				? new Pos(work.x(), work.y(), work.z()) : new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ());
		return TavernEvening.nearest(at, from).map(mine::get);
	}

	/** The goer's spot at a table tonight, or empty: every spot is taken, it mills about in the room. */
	public static Optional<BlockPos> spot(Site site, Villager v, long day) {
		int index;
		List<java.util.UUID> mates;
		MinecraftServer server = site.level().getServer();
		synchronized (SEATS) {
			TavernSeats seats = SEATS.computeIfAbsent(site.marker(), k -> new TavernSeats());
			// #132: friends take the same table, villagers who dislike each other never share one
			index = seats.claim(v.getUUID(), day, (a, b) -> dev.villageheart.people.PeopleBook.score(server, a, b), site.spots().size());
			mates = index < site.spots().size() ? seats.tablemates(v.getUUID()) : List.of();
		}
		// sharing a table (counted once an evening for each pair)
		for (java.util.UUID m : mates) dev.villageheart.people.PeopleBook.event(server, v.getUUID(), m, dev.villageheart.core.people.RelationEvent.TAVERN_TABLE);
		return TavernEvening.spotFor(index, site.spots());
	}

	/**
	 * Dinner was served (the abstract meal from Storage): a goer that ate and is in its tavern shows eating one of the items it ate (the
	 * one it ate most of), and it will be cheerful in the morning ({@link TavernAttachments}).
	 */
	public static void onDinner(ServerLevel level, Villager v, boolean fed, Map<dev.villageheart.stock.StackKey, Integer> items, long day) {
		if (!fed || items.isEmpty() || !v.getBrain().isActive(dev.villageheart.worker.WorkerBrain.TAVERN)) return;
		Optional<Site> site = siteFor(level, v);
		if (site.isEmpty() || !site.get().inside(v)) return;
		dev.villageheart.stock.StackKey most = null;
		int n = -1;
		for (Map.Entry<dev.villageheart.stock.StackKey, Integer> e : items.entrySet()) {
			if (e.getValue() > n) {
				n = e.getValue();
				most = e.getKey();
			}
		}
		TavernShow.startEating(v, most.toStack(1), level.getGameTime());
		TavernAttachments.ateAtTavern(v, day);
	}

	/** True on this villager's cheerful morning: it ate dinner at the tavern last night, and it is not noon yet. */
	public static boolean cheerful(Villager v) {
		return dev.villageheart.core.job.WorkSpeed.cheerful(v.level().getDayTime(), TavernAttachments.ateAtTavernDay(v));
	}

	/** Brings the worker's needs up to date with its mood (the needs system does the same at each refresh). */
	public static void refreshMood(Villager v) {
		WorkerData d = v.getAttached(WorkerAttachments.WORKER);
		if (d == null) return;
		boolean c = cheerful(v);
		if (d.needs().cheerful() != c) v.setAttached(WorkerAttachments.WORKER, d.withNeeds(d.needs().withCheerful(c)));
	}

	public static void markNoRoute(Villager v, long day) {
		synchronized (NO_ROUTE) {
			NO_ROUTE.put(v, day);
		}
	}

	public static boolean noRoute(Villager v, long day) {
		synchronized (NO_ROUTE) {
			Long d = NO_ROUTE.get(v);
			return d != null && d == day;
		}
	}
}
