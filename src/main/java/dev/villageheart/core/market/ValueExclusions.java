package dev.villageheart.core.market;

import java.util.Set;

/**
 * Items the caravan never values (caravans #91): creative-only and unobtainable items, items that only exist with components (potions,
 * enchanted books, written books, maps), and the currency itself. Everything else that is obtainable in survival has a value.
 */
public final class ValueExclusions {
	private ValueExclusions() {}

	private static final Set<String> EXACT = Set.of("air", "barrier", "bedrock", "budding_amethyst", "chain_command_block", "command_block",
			"command_block_minecart", "repeating_command_block", "debug_stick", "end_portal_frame", "jigsaw", "knowledge_book", "light",
			"reinforced_deepslate", "spawner", "structure_block", "structure_void", "test_block", "test_instance_block", "trial_spawner", "vault",
			"farmland", "dirt_path", "petrified_oak_slab", "player_head", "frogspawn",
			// only meaningful with components
			"enchanted_book", "potion", "splash_potion", "lingering_potion", "tipped_arrow", "written_book", "filled_map", "firework_star",
			"goat_horn", "suspicious_stew",
			// the currency
			"emerald", "emerald_block");

	public static boolean excluded(String id) {
		if (!id.startsWith("minecraft:")) return false;
		String path = id.substring("minecraft:".length());
		return EXACT.contains(path) || path.startsWith("infested_") || path.endsWith("_spawn_egg");
	}
}
