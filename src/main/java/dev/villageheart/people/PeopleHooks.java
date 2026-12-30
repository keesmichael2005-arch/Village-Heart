package dev.villageheart.people;

import dev.villageheart.core.VillageState;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.RelationEvent;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.world.VillageCensus;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;

/** Where the game's events reach the book of people (#132): raids, sieges, a guard's kills. Server thread. */
public final class PeopleHooks {
	private PeopleHooks() {}

	/** Raiders each guard killed in the raid now running. Runtime only. */
	private static final Map<UUID, Integer> RAID_KILLS = new HashMap<>();

	public static void resetForTests() { RAID_KILLS.clear(); }

	/** A guard killed a raider. */
	public static void raidKill(UUID guard) { RAID_KILLS.merge(guard, 1, Integer::sum); }

	/** Raiders this guard killed in the raid now running (tests). */
	public static int raidKills(UUID guard) { return RAID_KILLS.getOrDefault(guard, 0); }

	/**
	 * A raid ended: every villager in the claim survived it, the guards fought in it together (each pair +5), and each guard's kills go in
	 * its story.
	 */
	public static void raidEnded(MinecraftServer server, VillageState village) {
		List<UUID> here = new ArrayList<>();
		for (Villager v : VillageCensus.of(server, village)) here.add(v.getUUID());
		List<UUID> guards = village.guardIds();
		Map<UUID, Integer> kills = new HashMap<>(RAID_KILLS);
		RAID_KILLS.clear();
		long day = PeopleBook.day(server);
		PeopleBook.update(server, p -> {
			People out = p;
			for (UUID id : here) out = out.tell(id, StoryEntry.of(StoryKind.SURVIVED_RAID, day));
			for (Map.Entry<UUID, Integer> e : kills.entrySet()) out = out.tell(e.getKey(), StoryEntry.of(StoryKind.RAID_KILLS, day, Integer.toString(e.getValue())));
			return out;
		});
		for (int i = 0; i < guards.size(); i++) for (int j = i + 1; j < guards.size(); j++) {
			PeopleBook.event(server, guards.get(i), guards.get(j), RelationEvent.RAID_TOGETHER);
		}
	}

	/** A siege ended: every villager in the claim survived it. */
	public static void siegeEnded(MinecraftServer server) {
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null) return;
		List<UUID> here = new ArrayList<>();
		for (Villager v : VillageCensus.of(server, village)) here.add(v.getUUID());
		long day = PeopleBook.day(server);
		PeopleBook.update(server, p -> {
			People out = p;
			for (UUID id : here) out = out.tell(id, StoryEntry.of(StoryKind.SURVIVED_SIEGE, day));
			return out;
		});
	}

	/** A baby was born to these parents (#132: its story starts with them, they start at +40, each parent's story gets the child). */
	public static void born(MinecraftServer server, Villager child, List<UUID> parents) {
		long day = PeopleBook.day(server);
		String name = PeopleBook.name(child);
		PeopleBook.update(server, p -> p.born(child.getUUID(), name, parents, day));
		dev.villageheart.mood.Moods.born(server, name, parents); // #133
	}

	/** A villager died: its story ends, it is remembered, its friends and family are told. */
	public static void died(MinecraftServer server, UUID villager, String jobId, String cause) {
		long day = PeopleBook.day(server);
		dev.villageheart.mood.Moods.died(server, villager); // #133: first, its bonds go with it
		PeopleBook.update(server, p -> p.died(villager, jobId, cause, day));
	}

	/** Tonight's performer: "played at the Tavern for the first time" when it never did. */
	public static void played(MinecraftServer server, UUID performer) {
		VillageState v = VillageClaims.current(server).orElse(null);
		if (v == null) return;
		var person = v.people().person(performer);
		if (person.isPresent() && person.get().story().has(StoryKind.TAVERN_PLAY)) return;
		PeopleBook.tell(server, performer, StoryKind.TAVERN_PLAY);
	}

	/** An unpaid worker at dawn: "went on strike", once a strike (not again while the last entry is a strike of yesterday). */
	public static void struck(MinecraftServer server, UUID worker) {
		VillageState v = VillageClaims.current(server).orElse(null);
		if (v == null) return;
		long day = PeopleBook.day(server);
		var person = v.people().person(worker);
		if (person.isEmpty()) return;
		for (StoryEntry e : person.get().story().entries()) {
			if (e.kind() == StoryKind.STRIKE && e.day() >= day - 1) return;
			break;
		}
		PeopleBook.tell(server, worker, StoryKind.STRIKE);
	}

	/** Levelling up goes in the story (registered once at init). */
	public static void register() {
		dev.villageheart.worker.WorkerLevels.register(new dev.villageheart.worker.WorkerLevels.LevelListener() {
			@Override
			public void onLevelChanged(net.minecraft.server.level.ServerLevel level, Villager villager, dev.villageheart.core.job.XpChange change) {
				String job = dev.villageheart.worker.WorkerAttachments.get(villager).map(dev.villageheart.core.worker.WorkerData::jobId).orElse("");
				PeopleBook.tell(villager, StoryKind.LEVEL_UP, job, Integer.toString(change.after().level()));
			}
		});
	}
}
