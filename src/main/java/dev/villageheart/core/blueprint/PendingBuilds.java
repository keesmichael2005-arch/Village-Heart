package dev.villageheart.core.blueprint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Which placed-but-unfinished village plans a player holding the Blueprint Book is shown as faint holograms. A build in the village's list
 * is unfinished by definition (a finished build is removed). Only village plans can be drawn by a client (it knows their blocks), so a
 * stock blueprint build is left out. At most {@link #MAX}, oldest first, so the packet and the picture stay small however many are placed.
 */
public final class PendingBuilds {
	private PendingBuilds() {}

	public static final int MAX = 32;

	/** One hologram to draw: the plan, its ground block and its rotation (a {@link Rotation4} ordinal). */
	public record Entry(String planId, int x, int y, int z, int rotation) {
		public Entry {
			if (rotation < 0 || rotation >= Rotation4.values().length) throw new IllegalArgumentException("rotation out of range: " + rotation);
		}

		public Rotation4 rotationEnum() { return Rotation4.values()[rotation]; }
	}

	/** The holograms for the builds in {@code dimension}: village plans only, oldest first, at most {@code max}. */
	public static List<Entry> of(Collection<BuildJob> jobs, String dimension, int max) {
		List<BuildJob> sorted = new ArrayList<>();
		for (BuildJob job : jobs) {
			if (job.plan() == null || !job.ground().dimension().equals(dimension)) continue;
			sorted.add(job);
		}
		sorted.sort(Comparator.comparingLong(BuildJob::createdAt).thenComparing(BuildJob::id));
		List<Entry> out = new ArrayList<>();
		for (BuildJob job : sorted) {
			if (out.size() >= Math.max(0, max)) break;
			out.add(new Entry(job.blueprintId(), job.ground().x(), job.ground().y(), job.ground().z(), job.rotation().ordinal()));
		}
		return List.copyOf(out);
	}

	public static List<Entry> of(Collection<BuildJob> jobs, String dimension) { return of(jobs, dimension, MAX); }
}
