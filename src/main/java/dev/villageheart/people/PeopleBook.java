package dev.villageheart.people;

import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.heart.VillagerNames;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.RelationEvent;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.TraitEffects;
import dev.villageheart.core.people.Traits;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;

/** The glue of the village's book of people (#132): reads traits and teams for the game, and writes events into the saved book. Server thread. */
public final class PeopleBook {
	private PeopleBook() {}

	/** The story day of a day time: day 1 is the first day (as the death log counts). */
	public static long day(long dayTime) { return Math.floorDiv(dayTime, 24000L) + 1; }

	public static long day(MinecraftServer server) { return day(server.overworld().getDayTime()); }

	/**
	 * The name a villager goes by: its name tag, else the village's name for it. The same {@link VillagerNames#shown} the Villagers tab and
	 * the trade window title (#111) use, so the book and the trade window agree.
	 */
	public static String name(Villager v) {
		return VillagerNames.shown(v.hasCustomName() ? v.getCustomName().getString() : "", v.getUUID());
	}

	/** The traits that act on this villager: its saved ones, or {@link Traits#NONE} while the test switch is off or there is no village. */
	public static Traits traits(MinecraftServer server, UUID villager) {
		if (!PeopleSwitch.live) return Traits.NONE;
		Optional<VillageState> v = VillageClaims.current(server);
		return v.map(s -> s.people().traits(villager)).orElse(Traits.NONE);
	}

	public static Traits traits(Villager v) {
		return v.level().getServer() == null ? Traits.NONE : traits(v.level().getServer(), v.getUUID());
	}

	/** The coworkers of a worker: the other workers recorded at its building. */
	public static List<UUID> coworkers(VillageState state, UUID worker) {
		Optional<WorkerRecord> rec = state.worker(worker);
		if (rec.isEmpty()) return List.of();
		return coworkersAt(state, rec.get().building(), worker);
	}

	/** The workers recorded at {@code building}, without {@code self}. */
	public static List<UUID> coworkersAt(VillageState state, HeartLocation building, UUID self) {
		List<UUID> out = new ArrayList<>();
		for (WorkerRecord w : state.workersAt(building)) if (!w.villager().equals(self)) out.add(w.villager());
		return out;
	}

	/** A worker's team effect in its building (neutral while the switch is off). */
	public static People.Team team(VillageState state, UUID worker) {
		if (!PeopleSwitch.live) return People.Team.NONE;
		return state.people().team(worker, coworkers(state, worker));
	}

	/** The work speed factor of traits and team, for {@code Needs.speed}: 1 while the switch is off. */
	public static double workFactor(MinecraftServer server, UUID worker) {
		if (!PeopleSwitch.live) return 1.0;
		Optional<VillageState> v = VillageClaims.current(server);
		if (v.isEmpty()) return 1.0;
		return TraitEffects.workSpeed(v.get().people().traits(worker)) * team(v.get(), worker).factor();
	}

	/** Changes the saved book (a no-op without a village). */
	public static void update(MinecraftServer server, UnaryOperator<People> f) {
		if (VillageClaims.current(server).isEmpty()) return;
		VillageClaims.data(server).update(s -> s.withPeople(f.apply(s.people())));
	}

	/** When each pair last had each kind of event (game time): one greeting or chat counts once, even when both sides report it. Runtime only. */
	private static final java.util.Map<String, Long> RECENT = new java.util.HashMap<>();

	/** Ticks within which the same event between the same two counts once: a chat or greeting, a Tavern evening, a raid. */
	static int cooldown(RelationEvent e) {
		return switch (e) {
			case GREETING, BELL_CHAT -> 200;
			case TAVERN_TABLE -> 6000;
			case WORKED_TOGETHER, RAID_TOGETHER -> 12000;
		};
	}

	public static void resetForTests() { RECENT.clear(); }

	/** Two villagers did something together (only while the switch is live; the same event of the same pair counts once within its cooldown). */
	public static void event(MinecraftServer server, UUID a, UUID b, RelationEvent e) {
		if (!PeopleSwitch.live || a.equals(b)) return;
		long now = server.overworld().getGameTime();
		dev.villageheart.core.people.Bond.Key k = dev.villageheart.core.people.Bond.key(a, b);
		String key = k.a() + "/" + k.b() + "/" + e.ordinal();
		Long last = RECENT.get(key);
		if (last != null && now >= last && now - last < cooldown(e)) return;
		RECENT.put(key, now);
		if (RECENT.size() > 4096) RECENT.values().removeIf(t -> now - t > 12000 || t > now);
		long day = day(server);
		update(server, p -> p.event(a, b, e, day));
	}

	/** Friends (score at least +30). */
	public static boolean friends(MinecraftServer server, UUID a, UUID b) {
		return dev.villageheart.core.people.RelationRules.friend(score(server, a, b));
	}

	/** Villagers who dislike each other (score at most -30). */
	public static boolean dislike(MinecraftServer server, UUID a, UUID b) {
		return dev.villageheart.core.people.RelationRules.dislike(score(server, a, b));
	}

	/** A life-story entry for a villager the book knows (written whatever the switch says: the story is no effect). */
	public static void tell(MinecraftServer server, UUID villager, StoryKind kind, String... args) {
		long day = day(server);
		update(server, p -> p.tell(villager, StoryEntry.of(kind, day, args)));
	}

	/** A story entry for this villager, adding it to the book first when it is new (a hire can come before the census saw it). */
	public static void tell(Villager v, StoryKind kind, String... args) {
		MinecraftServer server = v.level().getServer();
		if (server == null) return;
		long day = day(server);
		String name = name(v);
		update(server, p -> p.see(v.getUUID(), name, day, false).tell(v.getUUID(), StoryEntry.of(kind, day, args)));
	}

	/** How the two get on, -100 to +100 (0 while the switch is off). */
	public static int score(MinecraftServer server, UUID a, UUID b) {
		if (!PeopleSwitch.live) return 0;
		return VillageClaims.current(server).map(s -> s.people().score(a, b)).orElse(0);
	}
}
