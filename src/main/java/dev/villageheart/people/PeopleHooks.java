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
}
