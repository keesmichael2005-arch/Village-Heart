package dev.villageheart.core.market;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A villager travelling with the caravan (caravans #91). While it walks out it is still in the world ({@code data} empty). Once it has left,
 * {@code data} holds its full saved entity (SNBT), so it comes back with the same UUID, job, level, inventory and memories. Never killed.
 */
public record AwayVillager(UUID villager, Role role, Optional<String> data) {
	public enum Role { MERCHANT, GUARD }

	public AwayVillager {
		Objects.requireNonNull(villager, "villager");
		Objects.requireNonNull(role, "role");
		Objects.requireNonNull(data, "data");
	}

	public boolean gone() { return data.isPresent(); }

	public AwayVillager left(String snbt) { return new AwayVillager(villager, role, Optional.of(snbt)); }
}
