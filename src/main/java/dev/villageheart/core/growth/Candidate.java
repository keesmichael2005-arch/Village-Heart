package dev.villageheart.core.growth;

import dev.villageheart.core.Balance;
import java.util.Objects;
import java.util.UUID;

/**
 * An adult resident the dawn decision looks at. {@code ready} = fed, housed and past its breeding cooldown ({@link GrowthRules#ready});
 * {@code mood} its mood of 0 to 100 (#133).
 */
public record Candidate(UUID id, double x, double y, double z, boolean ready, Kind kind, int mood) {
	/** A candidate with the mood everyone starts at. */
	public Candidate(UUID id, double x, double y, double z, boolean ready, Kind kind) { this(id, x, y, z, ready, kind, Balance.MOOD_START); }

	public Candidate {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(kind, "kind");
	}

	double distanceSq(Candidate o) {
		double dx = x - o.x, dy = y - o.y, dz = z - o.z;
		return dx * dx + dy * dy + dz * dz;
	}
}
