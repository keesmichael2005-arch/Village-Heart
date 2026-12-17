package dev.villageheart.core.market;

import java.util.Objects;

/** One lot a rival town offers this cycle (caravans #91): {@code count} of {@code item} for {@code price} emeralds. Bought whole. */
public record Listing(int id, String town, String item, int count, int price) {
	public Listing {
		Objects.requireNonNull(town, "town");
		Objects.requireNonNull(item, "item");
		if (count < 1 || price < 1) throw new IllegalArgumentException("listing needs count and price >= 1: " + count + ", " + price);
	}
}
