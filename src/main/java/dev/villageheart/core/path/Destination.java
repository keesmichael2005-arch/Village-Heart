package dev.villageheart.core.path;

import dev.villageheart.core.room.Pos;
import java.util.Objects;

/** A walk target: what kind of place, and where. */
public record Destination(DestinationKind kind, Pos pos) {
	public Destination {
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(pos, "pos");
	}
}
