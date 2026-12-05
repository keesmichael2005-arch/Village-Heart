package dev.villageheart.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** The "Village Heart" group in Controls. A category can be registered only once, so every key of the mod shares this one. */
public final class ModKeys {
	private ModKeys() {}

	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("villageheart", "villageheart"));
}
