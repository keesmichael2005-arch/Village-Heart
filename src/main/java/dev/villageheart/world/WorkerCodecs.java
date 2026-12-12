package dev.villageheart.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.job.Leveling;
import dev.villageheart.core.job.Progress;
import dev.villageheart.core.worker.Needs;
import dev.villageheart.core.worker.WorkerData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Codecs for the worker attachment. DFU only, so they unit-test with JsonOps. Field names are part of the save format. */
public final class WorkerCodecs {
	private static final Logger LOG = LoggerFactory.getLogger("villageheart");
	private static boolean warnedClamp;

	private WorkerCodecs() {}

	/** Unvalidated shapes, so out-of-range values become DataResult errors instead of exceptions. */
	private record RawNeeds(boolean fed, int hungryDays, boolean housed, boolean paid) {}

	private static final Codec<RawNeeds> RAW_NEEDS = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("fed", Needs.DEFAULT.fed()).forGetter(RawNeeds::fed),
			Codec.INT.optionalFieldOf("hungry_days", Needs.DEFAULT.hungryDays()).forGetter(RawNeeds::hungryDays),
			Codec.BOOL.optionalFieldOf("housed", Needs.DEFAULT.housed()).forGetter(RawNeeds::housed),
			Codec.BOOL.optionalFieldOf("paid", Needs.DEFAULT.paid()).forGetter(RawNeeds::paid)
	).apply(i, RawNeeds::new));

	public static final Codec<Needs> NEEDS = RAW_NEEDS.flatXmap(r -> {
		if (r.hungryDays() < 0) return DataResult.error(() -> "Invalid needs: hungryDays must be >= 0: " + r.hungryDays());
		// Lenient: a save whose fed flag contradicts hungry_days is repaired (hungry_days wins). An error here would make Fabric drop the
		// whole worker attachment and silently fire the worker.
		if (r.fed() != (r.hungryDays() == 0)) {
			LOG.warn("Worker needs: fed={} contradicts hungry_days={}; trusting hungry_days", r.fed(), r.hungryDays());
		}
		return DataResult.success(Needs.of(r.hungryDays(), r.housed(), r.paid()));
	}, n -> DataResult.success(new RawNeeds(n.fed(), n.hungryDays(), n.housed(), n.paid())));

	private record Raw(String job, HeartLocation building, HeartLocation jobBlock, int level, int xp, Needs needs,
			java.util.Optional<HeartLocation> chest) {}

	private static final Codec<Raw> RAW = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("job").forGetter(Raw::job),
			VillageCodecs.HEART_LOCATION.fieldOf("building").forGetter(Raw::building),
			VillageCodecs.HEART_LOCATION.fieldOf("job_block").forGetter(Raw::jobBlock),
			Codec.INT.optionalFieldOf("level", 1).forGetter(Raw::level),
			Codec.INT.optionalFieldOf("xp", 0).forGetter(Raw::xp),
			NEEDS.optionalFieldOf("needs", Needs.DEFAULT).forGetter(Raw::needs),
			VillageCodecs.HEART_LOCATION.optionalFieldOf("chest").forGetter(Raw::chest)
	).apply(i, Raw::new));

	public static final Codec<WorkerData> WORKER_DATA = RAW.flatXmap(r -> {
		// #61: a retired job (the Hunter) fails to read, so Fabric drops the attachment and the villager loads as an ordinary, jobless one
		if (dev.villageheart.core.LegacySave.retiredJob(r.job())) return DataResult.error(() -> "Retired job " + r.job() + ": the villager is jobless now");
		try {
			// M15: a level or XP above the table (a tuned threshold, a hand edit) is clamped instead of dropping the worker attachment.
			// Below the table (level 0, negative XP) stays an error: nothing in the game writes it (M7's test pins that).
			if (r.level() < 1 || r.xp() < 0) return DataResult.error(() -> "Invalid worker: level " + r.level() + " / xp " + r.xp());
			Progress p = Leveling.sanitize(r.level(), r.xp());
			if ((p.level() != r.level() || p.xp() != r.xp()) && !warnedClamp) {
				warnedClamp = true;
				LOG.warn("Worker save data had level {} / xp {}: clamped to {} / {}", r.level(), r.xp(), p.level(), p.xp());
			}
			return DataResult.success(new WorkerData(r.job(), r.building(), r.jobBlock(), p.level(), p.xp(), r.needs(), r.chest()));
		} catch (IllegalArgumentException e) {
			return DataResult.error(() -> "Invalid worker: " + e.getMessage());
		}
	}, w -> DataResult.success(new Raw(w.jobId(), w.building(), w.jobBlock(), w.level(), w.xp(), w.needs(), w.chest())));
}
