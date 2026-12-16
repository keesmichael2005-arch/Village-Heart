package dev.villageheart.core.market;

import java.util.Objects;

/**
 * Something a rival town did to one item's price this cycle (caravans #91): a GLUT (its caravan flooded the market: the item is on sale) or a
 * SHORTAGE (it is short of the item: the price is up). {@code factor} multiplies the price for the whole cycle. Saved by name.
 */
public record TownEvent(String town, String item, Kind kind, double factor) {
	public enum Kind { GLUT, SHORTAGE }

	public TownEvent {
		Objects.requireNonNull(town, "town");
		Objects.requireNonNull(item, "item");
		Objects.requireNonNull(kind, "kind");
		if (!(factor > 0) || Double.isInfinite(factor)) throw new IllegalArgumentException("factor must be > 0: " + factor);
	}
}
