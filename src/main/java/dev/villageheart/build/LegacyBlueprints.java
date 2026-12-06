package dev.villageheart.build;

import dev.villageheart.core.VillageState;
import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.Blueprints;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.item.ModItems;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The single-use Blueprint item is gone from the game (docs/plans/blueprint-book-only.md): it stays registered so old worlds load, but
 * nobody can get a new one, and one found in an inventory turns into a Blueprint Book. The book is armed with the same plan when the plan
 * still exists in the village; a plan that was deleted leaves a plain book.
 */
public final class LegacyBlueprints {
	private LegacyBlueprints() {}

	/** How often a player's inventory is looked at, in ticks. */
	public static final int CHECK_TICKS = 20;

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(LegacyBlueprints::onEndTick);
	}

	private static void onEndTick(MinecraftServer server) {
		if (server.getTickCount() % CHECK_TICKS != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) convert(server, player);
	}

	/** Replaces every legacy Blueprint in this player's inventory. Returns how many were turned into books. */
	public static int convert(MinecraftServer server, ServerPlayer player) {
		Inventory inv = player.getInventory();
		int turned = 0;
		List<PlayerPlan> plans = null;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (!stack.is(ModItems.BLUEPRINT)) continue;
			if (plans == null) {
				Optional<VillageState> village = VillageClaims.current(server);
				plans = village.map(VillageState::playerPlans).orElse(List.of());
			}
			inv.setItem(i, book(stack, plans));
			turned++;
		}
		if (turned > 0) player.inventoryMenu.broadcastChanges();
		return turned;
	}

	/** The book that takes the place of a legacy Blueprint {@code stack}. */
	public static ItemStack book(ItemStack stack, List<PlayerPlan> plans) {
		ItemStack book = BlueprintBookItem.empty();
		String id = BlueprintItem.idOf(stack);
		if (id != null) {
			Optional<Blueprint> plan = Blueprints.placeable(id, plans);
			plan.ifPresent(bp -> BlueprintItem.arm(book, bp));
		}
		return book;
	}
}
