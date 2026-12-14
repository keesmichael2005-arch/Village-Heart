package dev.villageheart.build;

import dev.villageheart.core.blueprint.CraftChain;
import dev.villageheart.core.blueprint.CraftChain.Ingredient;
import dev.villageheart.core.blueprint.CraftChain.Kind;
import dev.villageheart.core.blueprint.Material;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/**
 * The game's vanilla crafting and smelting recipes, as the {@link CraftChain.Book} a builder crafts from (docs/plans/blueprint-book-only.md).
 * Only shaped and shapeless crafting recipes and furnace smelting; only recipes made of vanilla items that leave nothing behind (no bucket
 * or bottle comes back out of the grid); no stonecutter, smoker or other stations. Plus the builder's strip steps ({@link CraftChain#strips}:
 * a log or wood stripped one for one at the crafting table). Built from the recipe manager and kept for ten minutes of game time, so a data
 * pack reload shows up soon.
 */
public final class CraftBook {
	private CraftBook() {}

	private static final long TTL_TICKS = 12000;
	private static MinecraftServer owner;
	private static long builtAt;
	private static CraftChain.Book book;

	public static synchronized CraftChain.Book of(ServerLevel level) {
		MinecraftServer server = level.getServer();
		long now = server.overworld().getGameTime();
		if (book == null || owner != server || now < builtAt || now - builtAt > TTL_TICKS) {
			book = load(server, level);
			owner = server;
			builtAt = now;
		}
		return book;
	}

	/** Tests and server stops: the next call builds the book again. */
	public static synchronized void reset() {
		book = null;
		owner = null;
	}

	public static String id(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }

	/** The ids of the items that can serve a material: the exact item, or every member of its tag. */
	public static List<String> targets(Material m) {
		List<String> out = new ArrayList<>();
		if (!m.isTag()) {
			out.add(m.id());
			return out;
		}
		for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(PaletteStates.itemTag(m))) out.add(id(holder.value()));
		return out;
	}

	private static boolean leavesSomething(String itemId) {
		return itemId.contains("bucket") || itemId.contains("bottle") || itemId.contains("potion");
	}

	private static CraftChain.Book load(MinecraftServer server, ServerLevel level) {
		List<CraftChain.Recipe> out = new ArrayList<>();
		var registries = level.registryAccess();
		for (RecipeHolder<?> holder : level.recipeAccess().getRecipes()) {
			if (!(holder.value() instanceof ShapedRecipe) && !(holder.value() instanceof ShapelessRecipe)) continue;
			CraftingRecipe recipe = (CraftingRecipe) holder.value();
			ItemStack result = recipe.assemble(CraftingInput.EMPTY, registries);
			if (result.isEmpty() || !result.getComponentsPatch().isEmpty()) continue;
			String output = id(result.getItem());
			if (!output.startsWith("minecraft:")) continue;
			// one entry per slot in the recipe; the same alternatives in several slots add up
			Map<List<String>, Integer> grouped = new LinkedHashMap<>();
			boolean usable = true;
			for (net.minecraft.world.item.crafting.Ingredient ing : recipe.placementInfo().ingredients()) {
				List<String> options = ing.items().map(h -> id(h.value())).sorted().distinct().toList();
				if (options.isEmpty() || options.stream().anyMatch(o -> !o.startsWith("minecraft:") || leavesSomething(o))) {
					usable = false;
					break;
				}
				grouped.merge(options, 1, Integer::sum);
			}
			if (!usable || grouped.isEmpty()) continue;
			List<Ingredient> ingredients = new ArrayList<>();
			grouped.forEach((options, n) -> ingredients.add(new Ingredient(options, n)));
			out.add(new CraftChain.Recipe(holder.id().identifier().toString(), Kind.CRAFT, ingredients, output, Math.max(1, result.getCount())));
		}
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) continue;
			var input = new SingleRecipeInput(new ItemStack(item));
			var found = server.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
			if (found.isEmpty()) continue;
			ItemStack result = found.get().value().assemble(input, registries);
			if (result.isEmpty() || !result.getComponentsPatch().isEmpty()) continue;
			String from = id(item), output = id(result.getItem());
			if (!from.startsWith("minecraft:") || !output.startsWith("minecraft:")) continue;
			out.add(new CraftChain.Recipe("smelting/" + from, Kind.SMELT, List.of(Ingredient.of(from, 1)), output, 1));
		}
		// the builder strips logs and wood at the crafting table (#79): one for one, any wood type
		List<String> items = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) if (item != Items.AIR) items.add(id(item));
		out.addAll(CraftChain.strips(items));
		return new CraftChain.Book(out);
	}
}
