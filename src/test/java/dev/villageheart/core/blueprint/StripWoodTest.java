package dev.villageheart.core.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.villageheart.core.blueprint.CraftChain.Book;
import dev.villageheart.core.blueprint.CraftChain.Ingredient;
import dev.villageheart.core.blueprint.CraftChain.Recipe;
import dev.villageheart.core.blueprint.CraftChain.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Step 4 of the 3D walking plan (#79): the builder strips logs and wood for a plan. 1 log makes 1 stripped log and 1 wood 1 stripped wood,
 * any wood type, at the crafting table like a craft, no axe needed. Stripped wood can also come from 4 stripped logs (the vanilla recipe).
 */
class StripWoodTest {
	static final List<String> ITEMS = List.of("minecraft:oak_log", "minecraft:stripped_oak_log", "minecraft:oak_wood", "minecraft:stripped_oak_wood",
			"minecraft:crimson_stem", "minecraft:stripped_crimson_stem", "minecraft:oak_planks", "minecraft:stone", "minecraft:stripped_nothing");

	static Book book() {
		List<Recipe> r = new ArrayList<>();
		r.add(CraftChainTest.craft("oak_planks", "minecraft:oak_planks", 4, Ingredient.of("minecraft:oak_log", 1)));
		r.add(CraftChainTest.craft("oak_wood", "minecraft:oak_wood", 3, Ingredient.of("minecraft:oak_log", 4)));
		r.add(CraftChainTest.craft("stripped_oak_wood", "minecraft:stripped_oak_wood", 3, Ingredient.of("minecraft:stripped_oak_log", 4)));
		r.addAll(CraftChain.strips(ITEMS));
		return new Book(r);
	}

	static List<String> ids(Result r) {
		List<String> out = new ArrayList<>();
		for (CraftChain.Step s : r.steps()) out.add(s.recipe().id() + " x" + s.runs());
		return out;
	}

	@Test
	void aPlanNeedingStrippedLogsGetsThemFromLogs() {
		Result r = CraftChain.resolve(List.of("minecraft:stripped_oak_log"), 5, Map.of("minecraft:oak_log", 10), book()).orElseThrow();
		assertEquals(List.of("strip/minecraft:oak_log x5"), ids(r));
		assertEquals(Map.of("minecraft:oak_log", 5), r.consumed());
		assertTrue(r.needsCraftingTable(), "at the crafting table");
		assertEquals(0, r.smelts());
	}

	@Test
	void aPlanNeedingStrippedWoodGetsItFromWood() {
		Result r = CraftChain.resolve(List.of("minecraft:stripped_oak_wood"), 3, Map.of("minecraft:oak_wood", 3), book()).orElseThrow();
		assertEquals(List.of("strip/minecraft:oak_wood x3"), ids(r));
		assertEquals(Map.of("minecraft:oak_wood", 3), r.consumed());
	}

	@Test
	void strippedWoodAlsoComesFromFourStrippedLogs() {
		Result r = CraftChain.resolve(List.of("minecraft:stripped_oak_wood"), 3, Map.of("minecraft:stripped_oak_log", 4), book()).orElseThrow();
		assertEquals(List.of("stripped_oak_wood x1"), ids(r));
	}

	@Test
	void anyWoodTypeIsStripped() {
		Result r = CraftChain.resolve(List.of("minecraft:stripped_crimson_stem"), 2, Map.of("minecraft:crimson_stem", 2), book()).orElseThrow();
		assertEquals(List.of("strip/minecraft:crimson_stem x2"), ids(r));
	}

	@Test
	void onlyStrippedBlocksWithAnUnstrippedOneAreMade() {
		List<Recipe> strips = CraftChain.strips(ITEMS);
		assertEquals(3, strips.size(), "oak log, oak wood, crimson stem: " + strips);
		for (Recipe s : strips) {
			assertEquals(CraftChain.Kind.CRAFT, s.kind());
			assertEquals(1, s.outputCount(), "one for one");
			assertEquals(1, s.ingredients().size());
			assertEquals(1, s.ingredients().get(0).count());
		}
	}
}
