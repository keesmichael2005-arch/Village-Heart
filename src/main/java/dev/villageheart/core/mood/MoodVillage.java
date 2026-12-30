package dev.villageheart.core.mood;

import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.appeal.HouseScore;
import dev.villageheart.core.economy.Payroll;
import dev.villageheart.core.economy.StrikeRules;
import dev.villageheart.core.people.People;
import dev.villageheart.core.people.Traits;
import dev.villageheart.core.worker.JobType;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Function;

/**
 * The village as mood reads it (#133), and the one place to ask how a villager feels and why: {@link #mood} for one villager, {@link #of} for
 * the village. Everything comes from the save, so a villager that is away or not loaded can be asked about too. {@code traits} gives the
 * traits that act (the glue leaves them out while a test switched them off).
 */
public record MoodVillage(VillageState village, MoodBook book, Optional<Payroll> payroll, Function<UUID, Traits> traits) {
	public Mood mood(UUID id) {
		MoodFacts f = facts(id);
		return new Mood(f.record().score(), MoodRules.reasons(f));
	}

	/** The mood of these villagers together. */
	public VillageMood of(Collection<UUID> villagers) { return MoodRules.village(villagers.stream().map(this::mood).toList()); }

	public MoodFacts facts(UUID id) {
		MoodRecord r = book.of(id);
		Optional<WorkerRecord> job = village.worker(id);
		People people = village.people();
		OptionalInt appeal = r.house().flatMap(village.appeal()::houseScore).map(HouseScore::total).map(OptionalInt::of).orElse(OptionalInt.empty());
		List<String> disliked = job.map(w -> people.dislikes(id).stream()
				.filter(m -> village.worker(m.id()).filter(o -> o.building().equals(w.building())).isPresent()).map(People.Mate::name).toList()).orElse(List.of());
		return new MoodFacts(traits.apply(id), r, appeal, people.friends(id).stream().map(People.Mate::name).toList(), disliked, job.filter(this::unpaid).isPresent());
	}

	private boolean unpaid(WorkerRecord w) {
		return payroll.filter(p -> p.isUnpaid(w.villager())).isPresent() && JobType.byId(w.jobId()).map(StrikeRules::mayStrike).orElse(true);
	}

	/**
	 * The dawn of day index {@code day}: everyone seen moves a step toward the target of its reasons. A villager not seen (away with the
	 * caravan, or not loaded) stands still with its reasons as they were. Records of villagers the book of people no longer has are dropped.
	 */
	public MoodBook dawn(long day, Map<UUID, MoodRecord.Seen> seen) {
		Map<UUID, MoodRecord> next = new HashMap<>(book.villagers());
		next.keySet().retainAll(village.people().living().keySet());
		seen.forEach((id, s) -> next.put(id, book.of(id).seen(s, day)));
		MoodVillage now = new MoodVillage(village, new MoodBook(next), payroll, traits);
		for (UUID id : seen.keySet()) {
			MoodRecord r = next.get(id);
			next.put(id, r.withScore(MoodRules.step(r.score(), MoodRules.target(now.mood(id).reasons()))));
		}
		return new MoodBook(next);
	}
}
