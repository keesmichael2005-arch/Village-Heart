package dev.villageheart.core.market;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * Hand-made values of raw items in emeralds per item (caravans #91, step 1): every natural block and drop that no recipe makes, plus the raw
 * items a recipe could only unpack (wheat from a hay bale, coal from a coal block). A value here is never replaced by a recipe. Aliases are
 * items with no recipe that are worth another item (a stripped log is a log, oxidized copper is copper, concrete is its powder).
 * Tunable for playtest; the scale is the M22 lot table (8 logs, 20 cobblestone, 20 wheat to an emerald).
 */
public final class RawValues {
	private static final Map<String, Double> RAW = new LinkedHashMap<>();
	private static final Map<String, Alias> ALIASES = new LinkedHashMap<>();

	/** {@code item} is worth {@code factor} times {@code base}. */
	public record Alias(String base, double factor) {}

	private RawValues() {}

	private static void put(double value, String... ids) {
		for (String id : ids) {
			if (RAW.put("minecraft:" + id, value) != null) throw new IllegalStateException("duplicate raw value " + id);
		}
	}

	private static void alias(String id, String base, double factor) {
		if (ALIASES.put("minecraft:" + id, new Alias("minecraft:" + base, factor)) != null) throw new IllegalStateException("duplicate alias " + id);
	}

	static {
		put(0.01, "oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves", "cherry_leaves",
				"pale_oak_leaves", "azalea_leaves", "flowering_azalea_leaves", "wheat_seeds", "beetroot_seeds", "egg", "blue_egg", "brown_egg",
				"rotten_flesh", "poisonous_potato");
		put(0.02, "dirt", "rooted_dirt", "mud", "netherrack", "snowball", "bamboo", "cactus", "sugar_cane", "cocoa_beans", "chorus_plant", "sea_pickle",
				"lily_pad", "mangrove_roots", "brown_mushroom_block", "red_mushroom_block", "mushroom_stem", "dead_tube_coral", "dead_brain_coral",
				"dead_bubble_coral", "dead_fire_coral", "dead_horn_coral", "dead_tube_coral_fan", "dead_brain_coral_fan", "dead_bubble_coral_fan",
				"dead_fire_coral_fan", "dead_horn_coral_fan");
		put(0.03, "grass_block", "podzol", "mycelium", "sand", "red_sand", "gravel", "clay_ball", "pointed_dripstone", "soul_soil", "sculk_vein",
				"glow_lichen", "vine", "hanging_roots", "pale_hanging_moss", "twisting_vines", "weeping_vines", "nether_sprouts", "crimson_roots",
				"warped_roots", "flint", "sweet_berries", "melon_slice", "kelp", "seagrass", "short_grass", "tall_grass", "fern", "large_fern", "dead_bush",
				"bush", "short_dry_grass", "tall_dry_grass", "leaf_litter", "oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling",
				"acacia_sapling", "dark_oak_sapling", "cherry_sapling", "pale_oak_sapling", "mangrove_propagule", "brown_mushroom", "red_mushroom",
				"crimson_fungus", "warped_fungus", "glow_berries", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip",
				"orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley", "pink_petals", "wildflowers",
				"cactus_flower", "closed_eyeblossom", "open_eyeblossom");
		put(0.04, "cobblestone", "cobbled_deepslate", "andesite", "diorite", "granite", "tuff", "basalt", "blackstone", "calcite", "end_stone", "soul_sand",
				"crimson_nylium", "warped_nylium", "moss_block", "pale_moss_block", "sculk", "ice", "deepslate", "stone", "lilac", "peony", "rose_bush",
				"sunflower", "big_dripleaf", "small_dripleaf", "azalea", "warped_wart_block", "dead_tube_coral_block", "dead_brain_coral_block",
				"dead_bubble_coral_block", "dead_fire_coral_block", "dead_horn_coral_block", "potato", "bone", "string", "feather", "spider_eye");
		put(0.045, "carrot");
		put(0.05, "flowering_azalea", "chorus_fruit", "firefly_bush", "nether_wart", "apple", "torchflower_seeds", "tube_coral", "brain_coral",
				"bubble_coral", "fire_coral", "horn_coral", "tube_coral_fan", "brain_coral_fan", "bubble_coral_fan", "fire_coral_fan", "horn_coral_fan",
				"wheat", "ink_sac", "resin_clump");
		put(0.06, "redstone", "mutton", "chicken", "rabbit", "cod", "rabbit_hide", "white_wool");
		put(0.067, "beetroot");
		put(0.07, "raw_copper", "salmon");
		put(0.08, "lapis_lazuli", "quartz", "glowstone_dust", "tube_coral_block", "brain_coral_block", "bubble_coral_block", "fire_coral_block",
				"horn_coral_block", "pumpkin", "beef", "porkchop");
		put(0.1, "suspicious_sand", "suspicious_gravel", "coal", "charcoal", "small_amethyst_bud", "prismarine_shard", "torchflower", "pitcher_pod",
				"pitcher_plant", "honeycomb", "cobweb", "tropical_fish", "pufferfish", "honey_bottle");
		put(0.12, "prismarine_crystals", "gunpowder");
		put(0.125, "oak_log", "spruce_log", "birch_log", "jungle_log", "acacia_log", "dark_oak_log", "mangrove_log", "cherry_log", "pale_oak_log",
				"crimson_stem", "warped_stem");
		put(0.15, "medium_amethyst_bud", "shroomlight", "chorus_flower", "slime_ball", "glow_ink_sac");
		put(0.17, "raw_iron");
		put(0.2, "coal_ore", "deepslate_coal_ore", "nether_gold_ore", "nether_quartz_ore", "copper_ore", "deepslate_copper_ore", "large_amethyst_bud",
				"armadillo_scute");
		put(0.25, "raw_gold", "amethyst_shard", "leather");
		put(0.3, "gilded_blackstone", "iron_ore", "deepslate_iron_ore", "amethyst_cluster", "spore_blossom", "phantom_membrane", "experience_bottle");
		put(0.4, "gold_ore", "deepslate_gold_ore", "turtle_scute", "ender_pearl", "rabbit_foot");
		put(0.5, "obsidian", "redstone_ore", "deepslate_redstone_ore", "lapis_ore", "deepslate_lapis_ore", "wither_rose", "ochre_froglight",
				"verdant_froglight", "pearlescent_froglight", "blaze_rod", "breeze_rod", "dragon_breath", "ominous_bottle", "angler_pottery_sherd",
				"archer_pottery_sherd", "arms_up_pottery_sherd", "blade_pottery_sherd", "brewer_pottery_sherd", "burn_pottery_sherd",
				"danger_pottery_sherd", "explorer_pottery_sherd", "flow_pottery_sherd", "friend_pottery_sherd", "guster_pottery_sherd",
				"heart_pottery_sherd", "heartbreak_pottery_sherd", "howl_pottery_sherd", "miner_pottery_sherd", "mourner_pottery_sherd",
				"plenty_pottery_sherd", "prize_pottery_sherd", "scrape_pottery_sherd", "sheaf_pottery_sherd", "shelter_pottery_sherd",
				"skull_pottery_sherd", "snort_pottery_sherd");
		put(0.6, "crying_obsidian", "nautilus_shell", "water_bucket", "powder_snow_bucket");
		put(0.65, "milk_bucket");
		put(0.7, "lava_bucket", "cod_bucket", "salmon_bucket", "pufferfish_bucket", "tropical_fish_bucket", "tadpole_bucket");
		put(1.0, "bee_nest", "turtle_egg", "ghast_tear", "skeleton_skull", "zombie_head", "creeper_head", "piglin_head", "trial_key", "disc_fragment_5",
				"sculk_sensor", "creaking_heart", "name_tag", "flow_banner_pattern", "guster_banner_pattern", "globe_banner_pattern",
				"piglin_banner_pattern", "chainmail_boots", "copper_horse_armor", "copper_nautilus_armor", "copper_golem_statue", "axolotl_bucket");
		put(1.2, "chainmail_helmet");
		put(1.4, "chainmail_leggings");
		put(1.5, "emerald_ore", "deepslate_emerald_ore", "shulker_shell", "echo_shard", "sculk_catalyst", "sculk_shrieker", "iron_horse_armor",
				"golden_horse_armor", "iron_nautilus_armor", "golden_nautilus_armor");
		put(1.6, "chainmail_chestplate");
		put(2.0, "wet_sponge", "ominous_trial_key", "bell", "sentry_armor_trim_smithing_template", "vex_armor_trim_smithing_template",
				"wild_armor_trim_smithing_template", "coast_armor_trim_smithing_template", "dune_armor_trim_smithing_template",
				"wayfinder_armor_trim_smithing_template", "raiser_armor_trim_smithing_template", "shaper_armor_trim_smithing_template",
				"host_armor_trim_smithing_template", "ward_armor_trim_smithing_template", "silence_armor_trim_smithing_template",
				"tide_armor_trim_smithing_template", "snout_armor_trim_smithing_template", "rib_armor_trim_smithing_template",
				"eye_armor_trim_smithing_template", "spire_armor_trim_smithing_template", "flow_armor_trim_smithing_template",
				"bolt_armor_trim_smithing_template");
		put(3.0, "diamond", "wither_skeleton_skull", "music_disc_11", "music_disc_13", "music_disc_blocks", "music_disc_cat", "music_disc_chirp",
				"music_disc_creator", "music_disc_creator_music_box", "music_disc_far", "music_disc_lava_chicken", "music_disc_mall", "music_disc_mellohi",
				"music_disc_otherside", "music_disc_pigstep", "music_disc_precipice", "music_disc_relic", "music_disc_stal", "music_disc_strad",
				"music_disc_tears", "music_disc_wait", "music_disc_ward");
		put(3.5, "diamond_ore", "deepslate_diamond_ore");
		put(4.0, "ancient_debris", "sniffer_egg", "netherite_upgrade_smithing_template");
		put(6.0, "heart_of_the_sea", "trident", "diamond_horse_armor", "diamond_nautilus_armor");
		put(8.0, "totem_of_undying");
		put(10.0, "heavy_core", "dragon_head");
		put(20.0, "enchanted_golden_apple");
		put(25.0, "elytra");
		put(30.0, "nether_star");
		put(50.0, "dragon_egg");
		alias("stripped_oak_log", "oak_log", 1.0);
		alias("stripped_spruce_log", "spruce_log", 1.0);
		alias("stripped_birch_log", "birch_log", 1.0);
		alias("stripped_jungle_log", "jungle_log", 1.0);
		alias("stripped_acacia_log", "acacia_log", 1.0);
		alias("stripped_dark_oak_log", "dark_oak_log", 1.0);
		alias("stripped_mangrove_log", "mangrove_log", 1.0);
		alias("stripped_cherry_log", "cherry_log", 1.0);
		alias("stripped_pale_oak_log", "pale_oak_log", 1.0);
		alias("stripped_crimson_stem", "crimson_stem", 1.0);
		alias("stripped_warped_stem", "warped_stem", 1.0);
		alias("stripped_bamboo_block", "bamboo_block", 1.0);
		alias("carved_pumpkin", "pumpkin", 1.0);
		alias("chipped_anvil", "anvil", 0.66);
		alias("damaged_anvil", "anvil", 0.33);
		alias("white_concrete", "white_concrete_powder", 1.0);
		alias("orange_concrete", "orange_concrete_powder", 1.0);
		alias("magenta_concrete", "magenta_concrete_powder", 1.0);
		alias("light_blue_concrete", "light_blue_concrete_powder", 1.0);
		alias("yellow_concrete", "yellow_concrete_powder", 1.0);
		alias("lime_concrete", "lime_concrete_powder", 1.0);
		alias("pink_concrete", "pink_concrete_powder", 1.0);
		alias("gray_concrete", "gray_concrete_powder", 1.0);
		alias("light_gray_concrete", "light_gray_concrete_powder", 1.0);
		alias("cyan_concrete", "cyan_concrete_powder", 1.0);
		alias("purple_concrete", "purple_concrete_powder", 1.0);
		alias("blue_concrete", "blue_concrete_powder", 1.0);
		alias("brown_concrete", "brown_concrete_powder", 1.0);
		alias("green_concrete", "green_concrete_powder", 1.0);
		alias("red_concrete", "red_concrete_powder", 1.0);
		alias("black_concrete", "black_concrete_powder", 1.0);
		alias("exposed_copper", "copper_block", 1.0);
		alias("exposed_copper_bars", "copper_bars", 1.0);
		alias("exposed_copper_chain", "copper_chain", 1.0);
		alias("exposed_copper_chest", "copper_chest", 1.0);
		alias("exposed_copper_door", "copper_door", 1.0);
		alias("exposed_copper_golem_statue", "copper_golem_statue", 1.0);
		alias("exposed_copper_lantern", "copper_lantern", 1.0);
		alias("exposed_copper_trapdoor", "copper_trapdoor", 1.0);
		alias("exposed_lightning_rod", "lightning_rod", 1.0);
		alias("weathered_copper", "copper_block", 1.0);
		alias("weathered_copper_bars", "copper_bars", 1.0);
		alias("weathered_copper_chain", "copper_chain", 1.0);
		alias("weathered_copper_chest", "copper_chest", 1.0);
		alias("weathered_copper_door", "copper_door", 1.0);
		alias("weathered_copper_golem_statue", "copper_golem_statue", 1.0);
		alias("weathered_copper_lantern", "copper_lantern", 1.0);
		alias("weathered_copper_trapdoor", "copper_trapdoor", 1.0);
		alias("weathered_lightning_rod", "lightning_rod", 1.0);
		alias("oxidized_copper", "copper_block", 1.0);
		alias("oxidized_copper_bars", "copper_bars", 1.0);
		alias("oxidized_copper_chain", "copper_chain", 1.0);
		alias("oxidized_copper_chest", "copper_chest", 1.0);
		alias("oxidized_copper_door", "copper_door", 1.0);
		alias("oxidized_copper_golem_statue", "copper_golem_statue", 1.0);
		alias("oxidized_copper_lantern", "copper_lantern", 1.0);
		alias("oxidized_copper_trapdoor", "copper_trapdoor", 1.0);
		alias("oxidized_lightning_rod", "lightning_rod", 1.0);
		for (String id : RAW.keySet()) if (ALIASES.containsKey(id)) throw new IllegalStateException("raw and alias " + id);
	}

	public static OptionalDouble raw(String id) {
		Double v = RAW.get(id);
		return v == null ? OptionalDouble.empty() : OptionalDouble.of(v);
	}

	public static Map<String, Double> all() { return Collections.unmodifiableMap(RAW); }

	public static Map<String, Alias> aliases() { return Collections.unmodifiableMap(ALIASES); }
}
