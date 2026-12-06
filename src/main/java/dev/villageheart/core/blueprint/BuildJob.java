package dev.villageheart.core.blueprint;

import dev.villageheart.core.HeartLocation;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/**
 * A build in progress, saved with the village. The steps are recomputed from (blueprint, params, ground, rotation), so only the cursor is
 * stored. {@code carried} is what the {@code carrier} (a builder) took from Storage for this build and still holds, by item id.
 * The reservations are not saved (M6: transient); the build system works them out again.
 *
 * <p>{@code plan} is the village's plan as it was when the build started, so editing or deleting a plan in the book never changes or loses
 * a running build. Null for a stock blueprint, which is resolved from {@code blueprintId}.
 */
public record BuildJob(UUID id, String blueprintId, BlueprintParams params, HeartLocation ground, Rotation4 rotation, long createdAt,
		UUID startedBy, int cursor, Map<String, Integer> carried, @Nullable UUID carrier, @Nullable PlayerPlan plan) {
	public BuildJob {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(blueprintId, "blueprintId");
		Objects.requireNonNull(params, "params");
		Objects.requireNonNull(ground, "ground");
		Objects.requireNonNull(rotation, "rotation");
		Objects.requireNonNull(startedBy, "startedBy");
		Objects.requireNonNull(carried, "carried");
		if (cursor < 0) throw new IllegalArgumentException("cursor must be >= 0: " + cursor);
		TreeMap<String, Integer> clean = new TreeMap<>();
		for (Map.Entry<String, Integer> e : carried.entrySet()) {
			if (e.getValue() < 0) throw new IllegalArgumentException("carried must be >= 0: " + e);
			if (e.getValue() > 0) clean.put(e.getKey(), e.getValue());
		}
		carried = java.util.Collections.unmodifiableMap(clean);
	}

	/** A build of a stock blueprint. */
	public BuildJob(UUID id, String blueprintId, BlueprintParams params, HeartLocation ground, Rotation4 rotation, long createdAt,
			UUID startedBy, int cursor, Map<String, Integer> carried, @Nullable UUID carrier) {
		this(id, blueprintId, params, ground, rotation, createdAt, startedBy, cursor, carried, carrier, null);
	}

	public static BuildJob start(UUID id, String blueprintId, HeartLocation ground, Rotation4 rotation, long now, UUID startedBy) {
		return start(id, blueprintId, BlueprintParams.NONE, ground, rotation, now, startedBy);
	}

	public static BuildJob start(UUID id, String blueprintId, BlueprintParams params, HeartLocation ground, Rotation4 rotation, long now,
			UUID startedBy) {
		return new BuildJob(id, blueprintId, params, ground, rotation, now, startedBy, 0, Map.of(), null);
	}

	public BuildJob withCursor(int c) {
		return new BuildJob(id, blueprintId, params, ground, rotation, createdAt, startedBy, c, carried, carrier, plan);
	}

	public BuildJob withCarried(Map<String, Integer> c) {
		return new BuildJob(id, blueprintId, params, ground, rotation, createdAt, startedBy, cursor, c, carrier, plan);
	}

	public BuildJob withCarrier(@Nullable UUID c) {
		return new BuildJob(id, blueprintId, params, ground, rotation, createdAt, startedBy, cursor, carried, c, plan);
	}

	public BuildJob withPlan(@Nullable PlayerPlan p) {
		return new BuildJob(id, blueprintId, params, ground, rotation, createdAt, startedBy, cursor, carried, carrier, p);
	}

	/** What this job builds: its own copy of a plan, or the stock blueprint. Empty when neither is known. */
	public java.util.Optional<Blueprint> resolve() {
		return plan != null ? java.util.Optional.of(plan.blueprint()) : Blueprints.resolve(blueprintId, params);
	}

	/** What the whole build costs (a plan's list is counted once and kept). */
	public MaterialList materials() {
		return plan != null ? plan.materials() : resolve().map(Blueprint::materials).orElse(new MaterialList(java.util.List.of()));
	}

	/** The name screens show: the plan's own name, or the stock id (which the language file turns into a name). */
	public String shownId() { return plan != null ? plan.name() : blueprintId; }

	public int carriedOf(String itemId) { return carried.getOrDefault(itemId, 0); }

	public Placement placement() { return new Placement(new dev.villageheart.core.room.Pos(ground.x(), ground.y(), ground.z()), rotation); }
}
