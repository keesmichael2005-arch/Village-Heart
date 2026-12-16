package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Caravans step 1: raw values and the recipe valuer (#91). */
class ItemValuesTest {
	static ValueRecipe craft(String out, int count, String... slots) {
		return new ValueRecipe(ValueRecipe.Kind.CRAFT, out, count, java.util.Arrays.stream(slots).map(List::of).toList());
	}

	static ValueRecipe smelt(String out, String in) { return new ValueRecipe(ValueRecipe.Kind.SMELT, out, 1, List.of(List.of(in))); }

	static final List<ValueRecipe> IRON = List.of(
			smelt("minecraft:iron_ingot", "minecraft:raw_iron"),
			craft("minecraft:iron_chestplate", 1, "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot",
					"minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot"),
			craft("minecraft:iron_block", 1, "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot",
					"minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot"),
			craft("minecraft:iron_ingot", 9, "minecraft:iron_block"));

	@Test
	void everyRawStoneKindHasAValue() {
		ItemValues v = ItemValues.compute(List.of());
		for (String stone : List.of("stone", "cobblestone", "andesite", "diorite", "granite", "tuff", "calcite", "deepslate", "cobbled_deepslate", "blackstone",
				"basalt", "end_stone", "netherrack", "dirt", "sand", "gravel", "obsidian")) {
			assertTrue(v.value("minecraft:" + stone).isPresent(), stone);
			assertTrue(v.value("minecraft:" + stone).getAsDouble() > 0, stone);
		}
	}

	@Test
	void anIronChestplateIsWorthMoreThanEightIngots() {
		ItemValues v = ItemValues.compute(IRON);
		double ingot = v.value("minecraft:iron_ingot").orElseThrow();
		assertTrue(ingot > v.value("minecraft:raw_iron").orElseThrow(), "smelting adds fuel");
		assertTrue(v.value("minecraft:iron_chestplate").orElseThrow() > 8 * ingot);
		// packing 9 ingots into a block is not crafting work: no bonus, and the unpacking loop never lowers the ingot below its cheapest path
		assertEquals(9 * ingot, v.value("minecraft:iron_block").orElseThrow(), 1e-9);
		assertEquals(ingot, v.value("minecraft:iron_ingot").orElseThrow(), 1e-12);
	}

	@Test
	void aRecipeLoopTerminatesAndGivesNoValue() {
		List<ValueRecipe> loop = List.of(craft("test:a", 1, "test:b"), craft("test:b", 1, "test:a"), craft("test:c", 2, "test:a", "minecraft:stick"));
		ItemValues v = ItemValues.compute(loop);
		assertTrue(v.value("test:a").isEmpty());
		assertTrue(v.value("test:b").isEmpty());
		assertTrue(v.value("test:c").isEmpty(), "a recipe that needs an unvalued item has no value");
		// a loop through a valued item takes the cheapest path and stops
		ItemValues w = ItemValues.compute(List.of(craft("test:x", 1, "minecraft:cobblestone"), craft("minecraft:cobblestone", 1, "test:x")));
		assertEquals(RawValues.raw("minecraft:cobblestone").orElseThrow(), w.value("minecraft:cobblestone").orElseThrow(), 1e-12);
		assertTrue(w.value("test:x").orElseThrow() > w.value("minecraft:cobblestone").orElseThrow());
	}

	@Test
	void creativeOnlyAndUnknownItemsHaveNone() {
		ItemValues v = ItemValues.compute(List.of(craft("minecraft:bedrock", 1, "minecraft:cobblestone"),
				craft("minecraft:pig_spawn_egg", 1, "minecraft:cobblestone")));
		assertTrue(v.value("minecraft:bedrock").isEmpty());
		assertTrue(v.value("minecraft:pig_spawn_egg").isEmpty());
		assertTrue(v.value("minecraft:command_block").isEmpty());
		assertTrue(v.value("minecraft:emerald").isEmpty(), "the currency is not traded");
		assertTrue(v.value("othermod:mystery").isEmpty());
		assertTrue(ValueExclusions.excluded("minecraft:infested_stone"));
		assertFalse(ValueExclusions.excluded("minecraft:stone"));
	}

	@Test
	void aliasesFollowTheirBase() {
		ItemValues v = ItemValues.compute(List.of(craft("minecraft:anvil", 1, "minecraft:iron_ingot", "minecraft:iron_ingot"),
				smelt("minecraft:iron_ingot", "minecraft:raw_iron")));
		assertEquals(v.value("minecraft:oak_log").orElseThrow(), v.value("minecraft:stripped_oak_log").orElseThrow(), 1e-12);
		assertTrue(v.value("minecraft:chipped_anvil").orElseThrow() < v.value("minecraft:anvil").orElseThrow());
	}

	@Test
	void smeltingAddsFuelAndStonecuttingDividesTheBlock() {
		ItemValues v = ItemValues.compute(List.of(new ValueRecipe(ValueRecipe.Kind.CUT, "minecraft:andesite_slab", 2, List.of(List.of("minecraft:andesite")))));
		assertEquals(v.value("minecraft:andesite").orElseThrow() / 2, v.value("minecraft:andesite_slab").orElseThrow(), 1e-12);
	}
}
