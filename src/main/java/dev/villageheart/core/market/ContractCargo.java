package dev.villageheart.core.market;

import dev.villageheart.core.HeartLocation;
import java.util.Objects;

/**
 * Goods a caravan carries for an accepted contract (caravans #91, phase 2), and the caravan chest they go back to if the Heart is broken
 * mid-trip (goods taken from Storage go back to the first merchant's chest).
 */
public record ContractCargo(int contract, HeartLocation chest, String item, long count) {
	public ContractCargo {
		Objects.requireNonNull(chest, "chest");
		Objects.requireNonNull(item, "item");
		if (count < 1) throw new IllegalArgumentException("contract cargo count must be >= 1: " + count);
	}
}
