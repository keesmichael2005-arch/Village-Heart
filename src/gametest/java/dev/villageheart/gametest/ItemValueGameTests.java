package dev.villageheart.gametest;

import dev.villageheart.core.market.ItemValues;
import dev.villageheart.core.market.ValueExclusions;
import dev.villageheart.market.ItemValueBook;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;

/** Layer 2, caravans step 1 (#91): the values read from this server's own recipes. */
public class ItemValueGameTests {
	/** Every item in the registry has a value, except the exclusion list (creative-only, component-only, the currency). */
	@GameTest(environment = "villageheart-gametest:item_values", maxTicks = 100)
	public void everySurvivalItemHasAValue(GameTestHelper h) {
		ItemValueBook.reload(h.getLevel().getServer());
		ItemValues values = ItemValueBook.values(h.getLevel().getServer());
		List<String> missing = new ArrayList<>();
		int checked = 0;
		for (Item item : BuiltInRegistries.ITEM) {
			String id = ItemValueBook.id(item);
			if (!id.startsWith("minecraft:") || ValueExclusions.excluded(id)) continue;
			checked++;
			if (values.value(id).isEmpty()) missing.add(id);
		}
		h.assertTrue(missing.isEmpty(), missing.size() + " items have no value: " + missing);
		h.assertTrue(checked > 1200, "walked the registry: " + checked);
		double ingot = values.value("minecraft:iron_ingot").orElseThrow();
		h.assertTrue(values.value("minecraft:iron_chestplate").orElseThrow() > 8 * ingot, "armour is worth more than its ingots");
		h.assertTrue(values.value("minecraft:bedrock").isEmpty(), "bedrock has no value");
		System.out.println("[caravan] values: " + checked + " items, iron ingot " + ingot + ", chestplate " + values.value("minecraft:iron_chestplate").getAsDouble()
				+ ", oak planks " + values.value("minecraft:oak_planks").getAsDouble() + ", glass " + values.value("minecraft:glass").getAsDouble());
		h.succeed();
	}
}
