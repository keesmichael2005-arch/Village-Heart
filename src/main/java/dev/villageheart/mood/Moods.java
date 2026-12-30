package dev.villageheart.mood;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.economy.PayResult;
import dev.villageheart.core.mood.Home;
import dev.villageheart.core.mood.Mood;
import dev.villageheart.core.mood.MoodBand;
import dev.villageheart.core.mood.MoodBook;
import dev.villageheart.core.mood.MoodRecord;
import dev.villageheart.core.mood.MoodVillage;
import dev.villageheart.core.mood.VillageMood;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.economy.VillageDawn;
import dev.villageheart.needs.Housing;
import dev.villageheart.needs.NeedsOverride;
import dev.villageheart.needs.NeedsSystem;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.people.PeopleSystem;
import dev.villageheart.tavern.TavernAttachments;
import dev.villageheart.world.VillageCensus;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageSavedData;
import dev.villageheart.worker.WorkerAttachments;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The glue of mood (#133): what the game tells the saved book as it happens, the dawn that moves every mood, and how the game reads it. The
 * rules are in {@code core.mood}. Server thread only.
 */
public final class Moods {
	public static final String ID = "villageheart:mood";

	private Moods() {}

	/** After pay and the appeal listener, before growth: the parents are chosen with this morning's moods. */
	public static void register() { VillageDawn.register(ID, Moods::onDawn); }

	// ---- reading ---------------------------------------------------------------------------------

	/** How this villager feels and why. It need not be loaded. */
	public static Mood of(MinecraftServer server, VillageState village, UUID villager) { return read(server, village).mood(villager); }

	/** The village's average mood and most common complaint: everyone in the claim, and the workers who are elsewhere. */
	public static VillageMood village(MinecraftServer server, VillageState village) {
		Set<UUID> all = new LinkedHashSet<>();
		for (Villager v : VillageCensus.of(server, village)) all.add(v.getUUID());
		for (WorkerRecord w : village.workers()) all.add(w.villager());
		return read(server, village).of(all);
	}

	/** The average mood for the village's history; empty while the switch is off. */
	public static OptionalInt average(MinecraftServer server, VillageState village) {
		return MoodSwitch.live ? village(server, village).average() : OptionalInt.empty();
	}

	/** The score, 0 to 100 ({@link Balance#MOOD_START} while the switch is off). */
	public static int score(MinecraftServer server, UUID villager) {
		return MoodSwitch.live ? VillageClaims.data(server).mood().of(villager).score() : Balance.MOOD_START;
	}

	/** The work speed factor for {@code Needs.speed}. */
	public static double workFactor(MinecraftServer server, UUID villager) { return MoodBand.of(score(server, villager)).workSpeed(); }

	private static MoodVillage read(MinecraftServer server, VillageState village) {
		VillageSavedData data = VillageClaims.data(server);
		return new MoodVillage(village, data.mood(), data.payroll(), id -> PeopleBook.traits(server, id));
	}

	// ---- what happens ----------------------------------------------------------------------------

	/** Dinner was served: the food ids each villager ate, none for one that went without. */
	public static void dinner(MinecraftServer server, Map<UUID, List<String>> eaten) { change(server, b -> b.dinner(eaten)); }

	/** The village won a raid: everyone in the claim is glad. */
	public static void raidWon(MinecraftServer server, VillageState village) {
		List<UUID> here = VillageCensus.of(server, village).stream().map(Villager::getUUID).toList();
		change(server, b -> b.raidWon(here, day(server)));
	}

	public static void born(MinecraftServer server, String baby, Collection<UUID> parents) { change(server, b -> b.born(baby, parents, day(server))); }

	/** A villager died. Call it before the book of people forgets its bonds. */
	public static void died(MinecraftServer server, UUID villager) {
		VillageClaims.current(server).ifPresent(v -> change(server, b -> b.died(v.people(), villager, day(server))));
	}

	private static void change(MinecraftServer server, UnaryOperator<MoodBook> f) {
		if (!MoodSwitch.live || VillageClaims.current(server).isEmpty()) return;
		VillageSavedData data = VillageClaims.data(server);
		data.setMood(f.apply(data.mood()));
	}

	/** The day index the dawns count in. */
	private static long day(MinecraftServer server) { return Math.floorDiv(server.overworld().getDayTime(), (long) Balance.DAY_TICKS); }

	// ---- the dawn --------------------------------------------------------------------------------

	static void onDawn(MinecraftServer server, VillageState before, long day, PayResult wages) {
		if (!MoodSwitch.live) return;
		PeopleSystem.census(server, before); // the day's people pass comes first, whichever tick the dawn falls on
		VillageState village = VillageClaims.current(server).orElse(null);
		if (village == null) return;
		Housing.rebuild(server);
		Map<UUID, MoodRecord.Seen> seen = new HashMap<>();
		for (Villager v : VillageCensus.of(server, village)) seen.put(v.getUUID(), look(server, v));
		VillageClaims.data(server).setMood(read(server, village).dawn(day, seen));
		NeedsSystem.mirror(server, village);
	}

	private static MoodRecord.Seen look(MinecraftServer server, Villager v) {
		long tavern = TavernAttachments.ateAtTavernDay(v);
		if (NeedsOverride.forceDefaultNeeds) return new MoodRecord.Seen(Home.WORKPLACE, Optional.empty(), tavern); // everybody counts as housed
		Optional<HeartLocation> house = Housing.house(server, v);
		if (house.isPresent()) return new MoodRecord.Seen(Home.HOUSE, house, tavern);
		Optional<HeartLocation> own = WorkerAttachments.get(v).map(WorkerData::building);
		Home home = Housing.housed(server, v, own) ? Home.WORKPLACE
				: Housing.home(v).isPresent() && !Housing.scanned(server) ? Home.UNKNOWN : Home.NONE;
		return new MoodRecord.Seen(home, Optional.empty(), tavern);
	}
}
