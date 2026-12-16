package dev.villageheart.core.market;

/** Goods to move from Storage into a caravan chest (caravans #91). */
public record ChestLoad<K>(K key, String id, long count, int maxStack) {
	public int slots() { return (int) ((count + maxStack - 1) / maxStack); }
}
