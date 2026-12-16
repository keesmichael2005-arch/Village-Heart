package dev.villageheart.core.market;

import java.util.List;

/**
 * How the last trip ended (caravans #91): shown on the Trade tab until the next return. Phase 2 adds what the contracts paid in rewards,
 * what missed contracts charged, and how many goods posted contracts filled.
 */
public record TripResult(long trip, long itemsSold, int emeralds, List<Listing> imports, int paid, boolean robbed, boolean guarded, List<Listing> dropped,
		int contractRewards, int contractCharges, long postedItems) {
	public TripResult {
		imports = List.copyOf(imports);
		dropped = List.copyOf(dropped);
		if (contractRewards < 0 || contractCharges < 0 || postedItems < 0) throw new IllegalArgumentException("bad trip result " + trip);
	}

	/** A result with no contracts (phase 1). */
	public TripResult(long trip, long itemsSold, int emeralds, List<Listing> imports, int paid, boolean robbed, boolean guarded, List<Listing> dropped) {
		this(trip, itemsSold, emeralds, imports, paid, robbed, guarded, dropped, 0, 0, 0);
	}
}
