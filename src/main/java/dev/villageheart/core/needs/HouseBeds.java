package dev.villageheart.core.needs;

import dev.villageheart.core.HeartLocation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The bed-head cells (packed positions) of the buildings that count for housing (M11 plan 3.2 #8): the valid Houses, and any building's own
 * beds for its own workers (Barracks, M18). Pure data; the glue fills it from the cached room scans.
 */
public final class HouseBeds {
	private final Map<HeartLocation, Set<Long>> bedsByBuilding;
	private final Map<Long, HeartLocation> houseByBed;
	private final List<Long> houseBeds;

	public HouseBeds(Map<HeartLocation, Set<Long>> bedsByBuilding, Set<HeartLocation> houses) {
		Map<HeartLocation, Set<Long>> copy = new HashMap<>();
		bedsByBuilding.forEach((k, v) -> copy.put(k, Set.copyOf(v)));
		this.bedsByBuilding = Map.copyOf(copy);
		Map<Long, HeartLocation> all = new HashMap<>();
		for (HeartLocation h : houses) for (long bed : this.bedsByBuilding.getOrDefault(h, Set.of())) all.put(bed, h);
		this.houseByBed = Map.copyOf(all);
		List<Long> sorted = new ArrayList<>(all.keySet());
		Collections.sort(sorted);
		this.houseBeds = List.copyOf(sorted);
	}

	public static HouseBeds empty() { return new HouseBeds(Map.of(), Set.of()); }

	/** True when {@code home} is a bed of a valid House, or of the worker's own building. */
	public boolean housed(long home, Optional<HeartLocation> ownBuilding) {
		if (houseByBed.containsKey(home)) return true;
		return ownBuilding.isPresent() && bedsByBuilding.getOrDefault(ownBuilding.get(), Set.of()).contains(home);
	}

	/** The marker of the valid House this bed stands in. */
	public Optional<HeartLocation> houseOf(long bed) { return Optional.ofNullable(houseByBed.get(bed)); }

	/** Every House bed, sorted. */
	public List<Long> houseBeds() { return houseBeds; }

	/** A bed of some building that is not a House, such as a Barracks bed. A loose bed is not one of these. */
	public boolean otherBuildingBed(long packed) {
		if (houseByBed.containsKey(packed)) return false;
		for (Set<Long> beds : bedsByBuilding.values()) if (beds.contains(packed)) return true;
		return false;
	}
}
