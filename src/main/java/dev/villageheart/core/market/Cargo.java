package dev.villageheart.core.market;

import dev.villageheart.core.HeartLocation;
import java.util.Objects;

/** Goods on a trip and the caravan chest they came from (caravans #91), so unsold goods can go back to it. Plain items only. */
public record Cargo(HeartLocation chest, String item, long count) {
	public Cargo {
		Objects.requireNonNull(chest, "chest");
		Objects.requireNonNull(item, "item");
		if (count < 1) throw new IllegalArgumentException("cargo count must be >= 1: " + count);
	}
}
