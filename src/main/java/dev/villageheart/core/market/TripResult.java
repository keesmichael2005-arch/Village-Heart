package dev.villageheart.core.market;

import java.util.List;

/** How the last trip ended (caravans #91): shown on the Trade tab until the next return. */
public record TripResult(long trip, long itemsSold, int emeralds, List<Listing> imports, int paid, boolean robbed, boolean guarded, List<Listing> dropped) {
	public TripResult {
		imports = List.copyOf(imports);
		dropped = List.copyOf(dropped);
	}
}
