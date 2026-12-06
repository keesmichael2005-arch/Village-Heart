package dev.villageheart.build;

import dev.villageheart.VillageHeart;
import dev.villageheart.block.MarkerBlock;
import dev.villageheart.core.blueprint.PaletteEntry;
import dev.villageheart.core.blueprint.PlayerPlan;
import java.util.Set;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * What one block of the sandbox becomes in a plan: the state to build, and what the builder pays for it. Anything a survival village
 * could not buy is left out, and contents and progress (growth, honey, charges, redstone signals) are reset, so a plan never makes
 * something out of nothing.
 */
final class SandboxBlocks {
	private SandboxBlocks() {}

	/** A block as the plan keeps it. */
	record Kept(String state, PlayerPlan.BlockKind kind) {}

	private static final Set<String> LEFT_OUT = Set.of("minecraft:barrier", "minecraft:light", "minecraft:structure_void",
			"minecraft:structure_block", "minecraft:jigsaw", "minecraft:command_block", "minecraft:chain_command_block",
			"minecraft:repeating_command_block", "minecraft:spawner", "minecraft:trial_spawner", "minecraft:vault", "minecraft:bedrock",
			"minecraft:nether_portal", "minecraft:end_portal", "minecraft:end_gateway", "minecraft:end_portal_frame", "minecraft:fire",
			"minecraft:soul_fire", "minecraft:moving_piston", "minecraft:piston_head", "minecraft:bubble_column", "minecraft:frosted_ice",
			"minecraft:budding_amethyst", "minecraft:reinforced_deepslate", "minecraft:petrified_oak_slab", "minecraft:test_block",
			"minecraft:test_instance_block", "minecraft:pitcher_crop", "villageheart:village_heart");

	private static final Set<String> RESET = Set.of("age", "stage", "bites", "honey_level", "charges", "hatch", "has_book", "has_record",
			"slot_0_occupied", "slot_1_occupied", "slot_2_occupied", "slot_3_occupied", "slot_4_occupied", "slot_5_occupied", "eye",
			"extended", "triggered", "powered", "power", "berries", "occupied");

	/** Null when the block does not go into a plan. */
	@Nullable
	static Kept keep(BlockState state) {
		Block block = state.getBlock();
		String id = id(block);
		if (LEFT_OUT.contains(id) || id.startsWith("minecraft:infested_") || block instanceof MarkerBlock) return null;

		// liquids: only still sources, paid for with their bucket
		if (state.is(Blocks.WATER) || state.is(Blocks.LAVA)) {
			if (!state.getFluidState().isSource()) return null;
			String bucket = state.is(Blocks.WATER) ? "minecraft:water_bucket" : "minecraft:lava_bucket";
			return new Kept(serialize(block.defaultBlockState()), new PlayerPlan.BlockKind(bucket, PaletteEntry.Pass.LAST, 1));
		}
		if (state.is(Blocks.POWDER_SNOW)) {
			return new Kept(serialize(state), new PlayerPlan.BlockKind("minecraft:powder_snow_bucket", PaletteEntry.Pass.LAST, 1));
		}

		state = simplified(state, id);
		block = state.getBlock();
		for (Property<?> p : state.getProperties()) {
			if (RESET.contains(p.getName())) state = reset(state, block.defaultBlockState(), p);
		}
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) state = state.setValue(BlockStateProperties.WATERLOGGED, false);
		if (block == Blocks.COMPOSTER || block == Blocks.CAULDRON) state = block.defaultBlockState();
		if (isFurnaceOrLamp(block) && state.hasProperty(BlockStateProperties.LIT)) state = state.setValue(BlockStateProperties.LIT, false);

		String item = item(state);
		if (item == null) return null;
		return new Kept(serialize(state), new PlayerPlan.BlockKind(item, pass(state), units(state)));
	}

	/** Blocks that only exist as a grown or filled form of another one. */
	private static BlockState simplified(BlockState state, String id) {
		if (id.startsWith("minecraft:potted_")) return Blocks.FLOWER_POT.defaultBlockState();
		if (id.endsWith("candle_cake")) return Blocks.CAKE.defaultBlockState();
		return switch (id) {
			case "minecraft:water_cauldron", "minecraft:lava_cauldron", "minecraft:powder_snow_cauldron" -> Blocks.CAULDRON.defaultBlockState();
			case "minecraft:attached_melon_stem" -> Blocks.MELON_STEM.defaultBlockState();
			case "minecraft:attached_pumpkin_stem" -> Blocks.PUMPKIN_STEM.defaultBlockState();
			case "minecraft:kelp_plant" -> Blocks.KELP.defaultBlockState();
			case "minecraft:twisting_vines_plant" -> Blocks.TWISTING_VINES.defaultBlockState();
			case "minecraft:weeping_vines_plant" -> Blocks.WEEPING_VINES.defaultBlockState();
			case "minecraft:cave_vines_plant" -> Blocks.CAVE_VINES.defaultBlockState();
			case "minecraft:big_dripleaf_stem" -> Blocks.BIG_DRIPLEAF.defaultBlockState();
			case "minecraft:bamboo_sapling" -> Blocks.BAMBOO.defaultBlockState();
			default -> state;
		};
	}

	private static <T extends Comparable<T>> BlockState reset(BlockState state, BlockState from, Property<T> p) {
		return state.setValue(p, from.getValue(p));
	}

	private static boolean isFurnaceOrLamp(Block block) {
		return block == Blocks.FURNACE || block == Blocks.BLAST_FURNACE || block == Blocks.SMOKER || block == Blocks.REDSTONE_LAMP;
	}

	/** The item a villager uses for this block, or null when there is none. */
	@Nullable
	private static String item(BlockState state) {
		Block block = state.getBlock();
		// farmland and paths are made from dirt, as in the stock farm plot
		if (block == Blocks.FARMLAND || block == Blocks.DIRT_PATH) return "minecraft:dirt";
		if (block == Blocks.TALL_SEAGRASS) return "minecraft:seagrass";
		var item = block.asItem();
		return item == Items.AIR ? null : BuiltInRegistries.ITEM.getKey(item).toString();
	}

	/** Solid blocks first; whatever hangs on or stands on them after; (liquids are handled above, last). */
	private static PaletteEntry.Pass pass(BlockState state) {
		String path = id(state.getBlock());
		boolean needsSupport = path.endsWith("_door") || path.endsWith("_bed") || path.endsWith("_carpet") || path.equals("minecraft:snow")
				|| path.endsWith("lantern") && !path.endsWith("jack_o_lantern") && !path.endsWith("sea_lantern")
				|| path.equals("minecraft:ladder") || path.endsWith("candle") || path.equals("minecraft:bell") || path.equals("minecraft:cocoa")
				|| path.equals("minecraft:repeater") || path.equals("minecraft:comparator");
		return needsSupport || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()
				? PaletteEntry.Pass.ATTACHED : PaletteEntry.Pass.MAIN;
	}

	/** How many items one cell holds: a double slab is two slabs, four candles are four candles. */
	private static int units(BlockState state) {
		for (Property<?> p : state.getProperties()) {
			String name = p.getName();
			if (name.equals("type") && state.getValue(p).toString().equalsIgnoreCase("double") && id(state.getBlock()).endsWith("_slab")) return 2;
			if (name.equals("layers") || name.equals("candles") || name.equals("pickles") || name.equals("eggs") || name.equals("flower_amount")
					|| name.equals("segment_amount")) {
				Object value = state.getValue(p);
				if (value instanceof Integer n) return Math.max(1, n);
			}
		}
		return 1;
	}

	private static String id(Block block) { return BuiltInRegistries.BLOCK.getKey(block).toString(); }

	static String serialize(BlockState state) { return BlockStateParser.serialize(state); }

	/** A saved state string as a block state, or null (logged) when this game no longer has it. */
	@Nullable
	static BlockState parse(String state) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, state, false).blockState();
		} catch (Exception e) {
			VillageHeart.LOG.warn("Unknown block state in a plan: {}", state);
			return null;
		}
	}
}
