package dev.villageheart.core.market;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What rival towns trade (caravans #91, step 3): common raws (listed nearly every cycle), uncommon goods, and rare goods that only a Town or a
 * level 3 merchant is offered. {@code maxStack} is the item's stack size: a listing is at most one stack. Tunable.
 */
public final class TradePool {
	public enum Rarity { COMMON, UNCOMMON, RARE }

	public record Good(String item, Rarity rarity, int maxStack) {}

	private static final Map<String, Good> GOODS = new LinkedHashMap<>();

	private TradePool() {}

	private static void add(Rarity r, int stack, String... ids) {
		for (String id : ids) {
			if (GOODS.put("minecraft:" + id, new Good("minecraft:" + id, r, stack)) != null) throw new IllegalStateException("duplicate trade good " + id);
		}
	}

	static {
		add(Rarity.COMMON, 64, "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log", "cherry_log", "cobblestone", "stone",
				"andesite", "diorite", "granite", "cobbled_deepslate", "tuff", "sand", "red_sand", "gravel", "dirt", "clay_ball", "wheat", "carrot",
				"potato", "beetroot", "sugar_cane", "pumpkin", "melon_slice", "apple", "beef", "porkchop", "mutton", "chicken", "cod", "salmon",
				"leather", "white_wool", "string", "bone", "feather", "coal", "raw_iron", "raw_copper", "iron_ingot", "copper_ingot", "flint", "bamboo",
				"cactus", "kelp");
		add(Rarity.COMMON, 16, "egg");
		add(Rarity.UNCOMMON, 64, "raw_gold", "gold_ingot", "redstone", "lapis_lazuli", "quartz", "glowstone_dust", "obsidian", "amethyst_shard",
				"slime_ball", "gunpowder", "blaze_rod", "honeycomb", "nether_wart", "prismarine_shard", "glass", "bricks", "terracotta", "paper", "book",
				"lead", "ink_sac", "spider_eye", "rabbit_hide", "calcite", "basalt", "blackstone", "end_stone", "mud", "moss_block", "ice", "packed_ice",
				"cocoa_beans", "sweet_berries", "bread");
		add(Rarity.UNCOMMON, 16, "ender_pearl");
		add(Rarity.RARE, 64, "diamond", "name_tag", "ghast_tear", "nautilus_shell", "shulker_shell", "netherite_scrap", "echo_shard", "experience_bottle",
				"heart_of_the_sea", "golden_apple");
		add(Rarity.RARE, 1, "saddle", "totem_of_undying", "music_disc_cat", "trident");
	}

	public static List<Good> all() { return List.copyOf(GOODS.values()); }

	public static Optional<Good> good(String item) { return Optional.ofNullable(GOODS.get(item)); }

	public static List<String> ids(Rarity r) {
		List<String> out = new ArrayList<>();
		for (Good g : GOODS.values()) if (g.rarity() == r) out.add(g.item());
		return out;
	}

	/** Items rival-town events may touch: the common and uncommon goods. */
	public static List<String> eventPool() {
		List<String> out = new ArrayList<>(ids(Rarity.COMMON));
		out.addAll(ids(Rarity.UNCOMMON));
		return out;
	}
}
