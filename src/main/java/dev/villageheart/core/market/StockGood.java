package dev.villageheart.core.market;

/**
 * One kind of stack in the stockpile as the caravan sees it (caravans #91). {@code plain} = no component changes; {@code reserved} = what
 * builds and cooks have claimed; {@code nutritionEach} > 0 for village food; {@code gear} for tools, weapons and armour (anything with
 * durability); {@code maxStack} for the slot maths.
 */
public record StockGood<K>(K key, String id, boolean plain, long count, long reserved, int nutritionEach, boolean gear, int maxStack) {
	public StockGood {
		if (count < 0 || reserved < 0 || nutritionEach < 0 || maxStack < 1) throw new IllegalArgumentException("bad stock " + id);
	}

	public long free() { return Math.max(0, count - reserved); }
}
