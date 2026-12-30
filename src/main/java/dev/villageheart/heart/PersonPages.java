package dev.villageheart.heart;

import dev.villageheart.core.BuildingRecord;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.WorkerRecord;
import dev.villageheart.core.heart.MoodView;
import dev.villageheart.core.heart.PeoplePages;
import dev.villageheart.core.heart.PeopleView;
import dev.villageheart.core.heart.PersonPage;
import dev.villageheart.core.worker.JobSlots;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.SiteView;
import dev.villageheart.mood.Moods;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.people.PeopleSwitch;
import dev.villageheart.worker.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/** Builds one villager's page for the Population tab and the building choices when hiring or moving (#132). Server thread. */
public final class PersonPages {
	private PersonPages() {}

	/**
	 * The buildings of {@code job} with a free slot where {@code villager} could work, with its team effect in each. A worker of that job
	 * does not see its own building (that is a move's list).
	 */
	public static List<PeoplePages.PlaceFact> places(MinecraftServer server, VillageState state, UUID villager, JobType job) {
		List<PeoplePages.PlaceFact> out = new ArrayList<>();
		Optional<WorkerRecord> me = state.worker(villager);
		for (SiteView s : Workers.jobSites().sites(server, job)) {
			if (me.isPresent() && me.get().building().equals(s.building())) continue;
			int free = JobSlots.freeIn(s, state.workers());
			if (free <= 0) continue;
			String type = state.building(s.building()).map(BuildingRecord::typeId).orElse("");
			List<UUID> workers = PeopleBook.coworkersAt(state, s.building(), villager);
			out.add(new PeoplePages.PlaceFact(s.building(), type, free, workers));
		}
		return out;
	}

	/** The page with the villager's mood now (#133; none for the dead), or empty when the book does not know the villager. */
	public static Optional<PersonPage> page(MinecraftServer server, VillageState state, UUID villager, String jobId) {
		Optional<PeopleView.PersonRow> row = HeartFacts.cached(server).flatMap(f -> f.people().row(villager));
		Optional<PeoplePages.Resident> now = row.map(r -> new PeoplePages.Resident(r.id(), r.name(), r.jobId(), r.level(), r.kind()));
		Optional<JobType> job = JobType.byId(jobId);
		List<PersonPage.PlaceRow> places = job.isEmpty() ? List.of()
				: PeoplePages.places(state.people(), villager, places(server, state, villager, job.get()), PeopleSwitch.live);
		return PeoplePages.page(state.people(), villager, now, PeopleBook.day(server), job.map(JobType::id).orElse(""), places)
				.map(p -> p.withMood(MoodView.of(Moods.of(server, state, villager))));
	}
}
