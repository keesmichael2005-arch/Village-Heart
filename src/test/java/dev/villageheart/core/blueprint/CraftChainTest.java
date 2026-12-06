package dev.villageheart.core.blueprint;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.blueprint.CraftChain.Book;
import dev.villageheart.core.blueprint.CraftChain.Ingredient;
import dev.villageheart.core.blueprint.CraftChain.Kind;
import dev.villageheart.core.blueprint.CraftChain.Recipe;
import dev.villageheart.core.blueprint.CraftChain.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The crafting-chain resolver: shortest chain first, no cycles, only what the stock holds. */
class CraftChainTest {
	static final List<String> PLANKS = List.of("minecraft:oak_planks", "minecraft:spruce_planks");

	static Recipe craft(String id, String out, int n, Ingredient... in) { return new Recipe(id, Kind.CRAFT, List.of(in), out, n); }

	static Recipe smelt(String id, String from, String out) { return new Recipe(id, Kind.SMELT, List.of(Ingredient.of(from, 1)), out, 1); }

	/** A small table with the shapes the vanilla one has: tag ingredients, 1-to-4 recipes, smelting, a reversible pair. */
	static Book book() {
		List<Recipe> r = new ArrayList<>();
		r.add(craft("oak_planks", "minecraft:oak_planks", 4, Ingredient.of("minecraft:oak_log", 1)));
		r.add(craft("spruce_planks", "minecraft:spruce_planks", 4, Ingredient.of("minecraft:spruce_log", 1)));
		r.add(craft("oak_stairs", "minecraft:oak_stairs", 4, Ingredient.of("minecraft:oak_planks", 6)));
		r.add(craft("oak_slab", "minecraft:oak_slab", 6, Ingredient.of("minecraft:oak_planks", 3)));
		r.add(craft("stick", "minecraft:stick", 4, new Ingredient(PLANKS, 2)));
		r.add(craft("torch", "minecraft:torch", 4, Ingredient.of("minecraft:stick", 1), new Ingredient(List.of("minecraft:coal", "minecraft:charcoal"), 1)));
		r.add(smelt("glass", "minecraft:sand", "minecraft:glass"));
		r.add(craft("glass_pane", "minecraft:glass_pane", 16, Ingredient.of("minecraft:glass", 6)));
		r.add(smelt("stone", "minecraft:cobblestone", "minecraft:stone"));
		r.add(craft("stone_bricks", "minecraft:stone_bricks", 4, Ingredient.of("minecraft:stone", 4)));
		// a reversible pair, and a recipe that reaches the same block by a longer way
		r.add(craft("iron_block", "minecraft:iron_block", 1, Ingredient.of("minecraft:iron_ingot", 9)));
		r.add(craft("iron_ingot_from_block", "minecraft:iron_ingot", 9, Ingredient.of("minecraft:iron_block", 1)));
		r.add(smelt("iron_ingot_from_ore", "minecraft:iron_ore", "minecraft:iron_ingot"));
		r.add(craft("gate", "minecraft:oak_fence_gate", 1, Ingredient.of("minecraft:oak_planks", 2), Ingredient.of("minecraft:stick", 4)));
		r.add(craft("slow_planks", "minecraft:oak_planks", 1, Ingredient.of("minecraft:oak_slab", 2)));
		return new Book(r);
	}

	static Optional<Result> resolve(String target, int n, Map<String, Integer> stock) {
		return CraftChain.resolve(List.of(target), n, stock, book());
	}

	static List<String> ids(Result r) {
		List<String> out = new ArrayList<>();
		for (CraftChain.Step s : r.steps()) out.add(s.recipe().id() + " x" + s.runs());
		return out;
	}

	@Test void logsBecomePlanks() {
		Result r = resolve("minecraft:oak_planks", 12, Map.of("minecraft:oak_log", 10)).orElseThrow();
		assertEquals(List.of("oak_planks x3"), ids(r));
		assertEquals(Map.of("minecraft:oak_log", 3), r.consumed());
		assertEquals(0, r.smelts());
		assertTrue(r.needsCraftingTable());
		assertFalse(r.needsFurnace());
	}

	@Test void aRunMakingMoreThanNeededRoundsUp() {
		Result r = resolve("minecraft:oak_planks", 5, Map.of("minecraft:oak_log", 10)).orElseThrow();
		assertEquals(List.of("oak_planks x2"), ids(r));
		assertEquals(Map.of("minecraft:oak_log", 2), r.consumed());
	}

	@Test void chainsRunInDependencyOrder() {
		// stairs: 4 stairs need 6 planks = 2 runs of planks from 2 logs... 8 stairs: 2 runs, 12 planks, 3 logs
		Result r = resolve("minecraft:oak_stairs", 8, Map.of("minecraft:oak_log", 5)).orElseThrow();
		assertEquals(List.of("oak_planks x3", "oak_stairs x2"), ids(r));
		assertEquals(Map.of("minecraft:oak_log", 3), r.consumed());
	}

	@Test void stockIsUsedBeforeAnythingIsMade() {
		Result r = resolve("minecraft:oak_stairs", 4, Map.of("minecraft:oak_planks", 6, "minecraft:oak_log", 5)).orElseThrow();
		assertEquals(List.of("oak_stairs x1"), ids(r));
		assertEquals(Map.of("minecraft:oak_planks", 6), r.consumed());
	}

	@Test void surplusOfAnEarlierStepFeedsALaterOne() {
		// a gate: 2 planks and 4 sticks. One run of planks makes 4: 2 go in the gate, the other 2 are the sticks' planks. One log does it.
		Result r = resolve("minecraft:oak_fence_gate", 1, Map.of("minecraft:oak_log", 1)).orElseThrow();
		assertEquals(List.of("oak_planks x1", "stick x1", "gate x1"), ids(r));
		assertEquals(Map.of("minecraft:oak_log", 1), r.consumed());
	}

	@Test void aTagIngredientTakesTheKindThatIsInStock() {
		Result r = resolve("minecraft:stick", 8, Map.of("minecraft:spruce_log", 4)).orElseThrow();
		assertEquals(List.of("spruce_planks x1", "stick x2"), ids(r));
		assertEquals(Map.of("minecraft:spruce_log", 1), r.consumed());
	}

	@Test void sandIsSmeltedIntoGlass() {
		Result r = resolve("minecraft:glass", 5, Map.of("minecraft:sand", 9)).orElseThrow();
		assertEquals(List.of("glass x5"), ids(r));
		assertEquals(5, r.smelts());
		assertTrue(r.needsFurnace());
		assertFalse(r.needsCraftingTable());
	}

	@Test void cobblestoneGoesThroughStoneToBricks() {
		Result r = resolve("minecraft:stone_bricks", 8, Map.of("minecraft:cobblestone", 20)).orElseThrow();
		assertEquals(List.of("stone x8", "stone_bricks x2"), ids(r));
		assertEquals(Map.of("minecraft:cobblestone", 8), r.consumed());
		assertEquals(8, r.smelts());
	}

	@Test void glassPanesNeedSandAndASmelt() {
		Result r = resolve("minecraft:glass_pane", 16, Map.of("minecraft:sand", 6)).orElseThrow();
		assertEquals(List.of("glass x6", "glass_pane x1"), ids(r));
	}

	@Test void noRawMaterialMeansNoChain() {
		assertTrue(resolve("minecraft:oak_planks", 4, Map.of()).isEmpty());
		assertTrue(resolve("minecraft:stone_bricks", 4, Map.of("minecraft:oak_log", 9)).isEmpty());
	}

	@Test void notEnoughRawMaterialMeansNoChain() {
		// 12 planks need 3 logs
		assertTrue(resolve("minecraft:oak_planks", 12, Map.of("minecraft:oak_log", 2)).isEmpty());
		// 8 stairs need 12 planks: 3 logs
		assertTrue(resolve("minecraft:oak_stairs", 8, Map.of("minecraft:oak_log", 2)).isEmpty());
		// 16 glass panes need 6 glass: 6 sand
		assertTrue(resolve("minecraft:glass_pane", 16, Map.of("minecraft:sand", 5)).isEmpty());
	}

	@Test void anItemWithNoRecipeIsNotMade() {
		assertTrue(resolve("minecraft:diamond", 1, Map.of("minecraft:oak_log", 9)).isEmpty());
	}

	@Test void aReversibleRecipePairDoesNotLoop() {
		// iron blocks from ingots and ingots from blocks: with only ore the chain is smelt, then craft; with nothing it ends
		Result r = resolve("minecraft:iron_block", 1, Map.of("minecraft:iron_ore", 9)).orElseThrow();
		assertEquals(List.of("iron_ingot_from_ore x9", "iron_block x1"), ids(r));
		assertTrue(resolve("minecraft:iron_block", 1, Map.of()).isEmpty());
		assertTrue(resolve("minecraft:iron_ingot", 1, Map.of("minecraft:oak_log", 4)).isEmpty());
	}

	@Test void theShortestChainWins() {
		// planks: from logs in one step, or from slabs (slabs from planks...): the one-step chain is taken
		Result r = resolve("minecraft:oak_planks", 4, Map.of("minecraft:oak_log", 1, "minecraft:oak_slab", 8)).orElseThrow();
		assertEquals(List.of("oak_planks x1"), ids(r));
		assertEquals(Map.of("minecraft:oak_log", 1), r.consumed());
		// with no log the longer way is the only way
		Result s = resolve("minecraft:oak_planks", 2, Map.of("minecraft:oak_slab", 4)).orElseThrow();
		assertEquals(List.of("slow_planks x2"), ids(s));
	}

	@Test void theStockOfTheTargetIsUsedWhenItCoversTheNeed() {
		Result r = resolve("minecraft:oak_planks", 4, Map.of("minecraft:oak_planks", 4, "minecraft:oak_log", 4)).orElseThrow();
		assertEquals(List.of(), ids(r));
		assertEquals(Map.of("minecraft:oak_planks", 4), r.consumed());
	}

	@Test void severalTargetsPickTheCheapestOne() {
		// any planks: only spruce logs are in stock
		Result r = CraftChain.resolve(List.of("minecraft:oak_planks", "minecraft:spruce_planks"), 4, Map.of("minecraft:spruce_log", 2), book()).orElseThrow();
		assertEquals("minecraft:spruce_planks", r.item());
		assertEquals(List.of("spruce_planks x1"), ids(r));
	}

	@Test void theStockIsNeverOverdrawn() {
		Result r = resolve("minecraft:torch", 8, Map.of("minecraft:oak_log", 1, "minecraft:coal", 2)).orElseThrow();
		for (var e : r.consumed().entrySet()) {
			int have = Map.of("minecraft:oak_log", 1, "minecraft:coal", 2).get(e.getKey());
			assertTrue(e.getValue() <= have, e.getKey() + " used " + e.getValue() + " of " + have);
		}
	}

	@Test void zeroOrNegativeNeedIsNothing() {
		assertTrue(resolve("minecraft:oak_planks", 0, Map.of("minecraft:oak_log", 9)).isEmpty());
	}

	@Test void aHugeTableStaysBounded() {
		// 3000 recipes that go nowhere must not make the search run away
		List<Recipe> many = new ArrayList<>();
		for (int i = 0; i < 3000; i++) many.add(craft("r" + i, "x:item" + (i % 50), 1, Ingredient.of("x:item" + ((i + 1) % 50), 1)));
		long t = System.nanoTime();
		assertTrue(CraftChain.resolve(List.of("x:item0"), 1, Map.of(), new Book(many)).isEmpty());
		assertTrue((System.nanoTime() - t) / 1_000_000 < 5000, "bounded");
	}
}
