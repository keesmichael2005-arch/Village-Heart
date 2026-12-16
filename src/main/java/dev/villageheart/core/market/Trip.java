package dev.villageheart.core.market;

import dev.villageheart.core.HeartLocation;
import java.util.List;
import java.util.Objects;

/**
 * A caravan on the road (caravans #91). Settled at departure, paid at the return: {@code cargo} is what was loaded (it goes back to its chest
 * if the Heart is broken mid-trip), {@code emeralds} what the sale will pay (after the fee), {@code imports} the bought listings and
 * {@code paid} what they cost the treasury (refunded on a broken Heart). {@code robbed} was rolled at departure. {@code spot} is where the
 * caravan left the world and where it comes back. Contract goods (phase 2) will travel in their own list beside {@code cargo}.
 */
public record Trip(long number, HeartLocation spot, List<Cargo> cargo, long itemsSold, int emeralds, List<Listing> imports, int paid, boolean robbed,
		int guards) {
	public Trip {
		Objects.requireNonNull(spot, "spot");
		cargo = List.copyOf(cargo);
		imports = List.copyOf(imports);
		if (emeralds < 0 || paid < 0 || guards < 0 || itemsSold < 0) throw new IllegalArgumentException("bad trip " + number);
	}
}
