package dev.villageheart.market;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.market.ItemValues;
import dev.villageheart.core.market.ValueRecipe;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.jetbrains.annotations.Nullable;

/**
 * The item values of this server (caravans #91, step 1): the raw table plus the server's own recipes, read once per load (server start and
 * every datapack reload) and cached. Special recipes (dyeing armour, fireworks, map copies) and armour trims are skipped; so is a recipe
 * whose result carries components.
 */
public final class ItemValueBook {
	private ItemValueBook() {}

	@Nullable private static volatile ItemValues current;
	@Nullable private static MinecraftServer owner;

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(ItemValueBook::reload);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, ok) -> reload(server));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			current = null;
			owner = null;
		});
	}

	/** This server's values (read now if they never were). */
	public static ItemValues values(MinecraftServer server) {
		ItemValues v = current;
		if (v == null || owner != server) {
			reload(server);
			v = current;
		}
		return v;
	}

	public static void reload(MinecraftServer server) {
		long t0 = System.nanoTime();
		List<ValueRecipe> recipes = read(server.overworld());
		current = ItemValues.compute(recipes);
		owner = server;
		VillageHeart.LOG.info("[caravan] item values: {} recipes read, {} items valued in {} ms", recipes.size(), current.all().size(),
				(System.nanoTime() - t0) / 1_000_000);
	}

	public static String id(net.minecraft.world.item.Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }

	static List<ValueRecipe> read(ServerLevel level) {
		List<ValueRecipe> out = new ArrayList<>();
		var context = SlotDisplayContext.fromLevel(level);
		for (RecipeHolder<?> holder : level.recipeAccess().getRecipes()) {
			Recipe<?> recipe = holder.value();
			ValueRecipe.Kind kind;
			if (recipe instanceof CustomRecipe) continue;
			if (recipe instanceof AbstractCookingRecipe) kind = ValueRecipe.Kind.SMELT;
			else if (recipe instanceof StonecutterRecipe) kind = ValueRecipe.Kind.CUT;
			else if (recipe instanceof CraftingRecipe || recipe instanceof SmithingTransformRecipe) kind = ValueRecipe.Kind.CRAFT;
			else continue;
			try {
				var displays = recipe.display();
				if (displays.isEmpty()) continue;
				ItemStack result = displays.get(0).result().resolveForFirstStack(context);
				if (result.isEmpty() || !result.getComponentsPatch().isEmpty()) continue;
				List<List<String>> slots = new ArrayList<>();
				for (Ingredient ing : recipe.placementInfo().ingredients()) {
					List<String> options = ing.items().map(h -> id(h.value())).distinct().toList();
					if (options.isEmpty()) {
						slots = null;
						break;
					}
					slots.add(options);
				}
				if (slots == null || slots.isEmpty()) continue;
				out.add(new ValueRecipe(kind, id(result.getItem()), Math.max(1, result.getCount()), slots));
			} catch (RuntimeException e) {
				VillageHeart.LOG.debug("[caravan] recipe {} skipped by the valuer: {}", holder.id(), e.toString());
			}
		}
		return out;
	}
}
