package dev.villageheart.people;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.people.Origin;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.Person;
import dev.villageheart.core.people.StoryEntry;
import dev.villageheart.core.people.StoryKind;
import dev.villageheart.core.people.TraitEffects;
import dev.villageheart.core.people.Traits;
import dev.villageheart.world.VillageCensus;
import dev.villageheart.world.VillageSystem;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Keeps the village's book of people (#132). Every {@link Balance#PEOPLE_CENSUS_TICKS}: every loaded villager in the claim is seen (a new
 * one gets its traits rolled and saved; on the first census of a fresh claim everyone was here when the Heart was placed), a villager born
 * here that is grown up gets "grew up", and Sturdy villagers get their extra health. Once a day the workers of each building worked
 * together and the other bonds fade.
 */
public final class PeopleSystem implements VillageSystem {
	public static final PeopleSystem INSTANCE = new PeopleSystem();
	/** A claim this young (game ticks) is the Heart being placed: everyone seen first then was here at the founding. */
	static final long FOUNDING_TICKS = 1200;
	private static final Identifier STURDY_ID = Identifier.fromNamespaceAndPath("villageheart", "trait_sturdy");

	/** The last day pass, by server (not saved: a restart skips no more than that day's pass). */
	private long lastPassDay = Long.MIN_VALUE;

	private PeopleSystem() {}

	public static void resetForTests() { INSTANCE.lastPassDay = Long.MIN_VALUE; }

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		if (server.getTickCount() % Balance.PEOPLE_CENSUS_TICKS != 0) return;
		census(server, village);
	}

	/** One census and, on a new day, the day pass. Public for tests. */
	public static void census(MinecraftServer server, VillageState village) {
		List<Villager> census = VillageCensus.of(server, village);
		long day = PeopleBook.day(server);
		boolean founding = !village.people().started() && server.overworld().getGameTime() - village.claimedAtGameTime() <= FOUNDING_TICKS;
		List<Seen> seen = new ArrayList<>();
		for (Villager v : census) seen.add(new Seen(v.getUUID(), PeopleBook.name(v), v.isBaby()));
		boolean pass = INSTANCE.lastPassDay != day;
		boolean firstPass = INSTANCE.lastPassDay == Long.MIN_VALUE;
		INSTANCE.lastPassDay = day;
		Map<HeartLocation, List<UUID>> teams = new LinkedHashMap<>();
		if (pass && !firstPass && PeopleSwitch.live) {
			for (WorkerRecord w : village.workers()) teams.computeIfAbsent(w.building(), k -> new ArrayList<>()).add(w.villager());
		}
		PeopleBook.update(server, p -> {
			People out = p.start(day);
			for (Seen s : seen) {
				out = out.see(s.id(), s.name(), day, founding);
				Person person = out.living().get(s.id());
				if (person != null && !s.baby() && person.origin() == Origin.BORN && !person.story().has(StoryKind.GREW_UP)) {
					out = out.tell(s.id(), StoryEntry.of(StoryKind.GREW_UP, day));
				}
			}
			if (pass && !firstPass && PeopleSwitch.live) out = out.dayPass(day, teams.values());
			return out;
		});
		VillageState now = dev.villageheart.world.VillageClaims.current(server).orElse(village);
		for (Villager v : census) sturdy(v, PeopleSwitch.live ? now.people().traits(v.getUUID()) : Traits.NONE);
	}

	private record Seen(UUID id, String name, boolean baby) {}

	/** Sturdy's extra max health as a saved attribute modifier; taken off again when the traits are off. */
	static void sturdy(Villager v, Traits traits) {
		AttributeInstance hp = v.getAttribute(Attributes.MAX_HEALTH);
		if (hp == null) return;
		double want = TraitEffects.extraHealth(traits);
		AttributeModifier cur = hp.getModifier(STURDY_ID);
		if (want == 0) {
			if (cur != null) {
				hp.removeModifier(STURDY_ID);
				if (v.getHealth() > v.getMaxHealth()) v.setHealth(v.getMaxHealth());
			}
		} else if (cur == null || cur.amount() != want) {
			hp.addOrReplacePermanentModifier(new AttributeModifier(STURDY_ID, want, AttributeModifier.Operation.ADD_VALUE));
		}
	}
}
