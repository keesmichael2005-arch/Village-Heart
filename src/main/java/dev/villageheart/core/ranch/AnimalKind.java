package dev.villageheart.core.ranch;

import java.util.List;
import java.util.Optional;

/**
 * The four kinds of animal a Pen may hold (#61). One kind per pen. {@code feeds} are the item ids the rancher takes from Storage to breed
 * them, best first (vanilla breeding food; no reserve is kept). Goats, rabbits, mooshrooms and horses are out of scope.
 */
public enum AnimalKind {
	COW("minecraft:cow", "cow", "cows", List.of("minecraft:wheat")),
	SHEEP("minecraft:sheep", "sheep", "sheep", List.of("minecraft:wheat")),
	PIG("minecraft:pig", "pig", "pigs", List.of("minecraft:carrot", "minecraft:potato", "minecraft:beetroot")),
	CHICKEN("minecraft:chicken", "chicken", "chickens",
			List.of("minecraft:wheat_seeds", "minecraft:beetroot_seeds", "minecraft:melon_seeds", "minecraft:pumpkin_seeds"));

	private final String entityId;
	private final String one;
	private final String many;
	private final List<String> feeds;

	AnimalKind(String entityId, String one, String many, List<String> feeds) {
		this.entityId = entityId;
		this.one = one;
		this.many = many;
		this.feeds = List.copyOf(feeds);
	}

	/** The vanilla entity type id. A mooshroom is not a cow here. */
	public String entityId() { return entityId; }
	public String one() { return one; }
	public String many() { return many; }
	public List<String> feeds() { return feeds; }

	public boolean eats(String itemId) { return feeds.contains(itemId); }

	public static Optional<AnimalKind> byEntity(String entityId) {
		for (AnimalKind k : values()) if (k.entityId.equals(entityId)) return Optional.of(k);
		return Optional.empty();
	}
}
