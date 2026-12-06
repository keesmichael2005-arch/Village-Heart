package dev.villageheart.build;

import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.BuildTexts;
import dev.villageheart.core.blueprint.Blueprints;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.LampLight;
import dev.villageheart.core.blueprint.MaterialList;
import dev.villageheart.core.blueprint.PlacementMode;
import dev.villageheart.core.blueprint.TableTexts;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A blueprint to build (docs/plans/M20.md 3.7; village plans: docs/plans/player-blueprints.md). Click the ground to lock the site, sneak-use
 * to rotate, arrow keys to nudge, click again to confirm. The server decides everything ({@link BlueprintUse}); the client draws from the
 * item's components.
 */
public final class BlueprintItem extends Item {
	public BlueprintItem(Properties properties) { super(properties); }

	/** The material lines of a village plan, for the tooltip. Only the client knows them; it sets this. */
	public static Function<String, List<String>> planMaterials = id -> List.of();

	/** A Blueprint Book armed with {@code bp}: the only blueprint item a player can hold now. */
	public static ItemStack of(Blueprint bp) {
		ItemStack stack = BlueprintBookItem.empty();
		arm(stack, bp);
		return stack;
	}

	/** Puts this blueprint on the stack and forgets any site it showed. */
	public static void arm(ItemStack stack, Blueprint bp) {
		stack.set(ModComponents.BLUEPRINT, bp.id());
		if (PlayerBlueprintCapture.isPlayerPlanId(bp.id())) stack.set(ModComponents.BLUEPRINT_NAME, bp.name());
		else stack.remove(ModComponents.BLUEPRINT_NAME);
		stack.remove(ModComponents.BLUEPRINT_SITE);
		stack.remove(ModComponents.BLUEPRINT_TURN);
	}

	public static void disarm(ItemStack stack) {
		stack.remove(ModComponents.BLUEPRINT);
		stack.remove(ModComponents.BLUEPRINT_NAME);
		stack.remove(ModComponents.BLUEPRINT_SITE);
		stack.remove(ModComponents.BLUEPRINT_TURN);
	}

	/** The blueprint or plan id on the stack, or null. */
	@Nullable
	public static String idOf(ItemStack stack) { return stack.get(ModComponents.BLUEPRINT); }

	/** The name to show for what the stack holds. */
	public static Component shownName(ItemStack stack, String id) {
		var stock = Blueprints.byId(id);
		if (stock.isPresent()) {
			var line = BuildTexts.blueprintName(stock.get());
			return Component.translatableWithFallback(line.key(), line.fallback());
		}
		return Component.literal(stack.getOrDefault(ModComponents.BLUEPRINT_NAME, id));
	}

	@Override
	public Component getName(ItemStack stack) {
		String id = idOf(stack);
		return id == null ? Component.translatable("item.villageheart.blueprint")
				: Component.translatable("item.villageheart.blueprint.named", shownName(stack, id));
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		String id = idOf(stack);
		if (id == null) return;
		Blueprint bp = Blueprints.byId(id).orElse(null);
		if (bp == null) {
			for (String line : planMaterials.apply(id)) out.accept(Component.literal(line).withStyle(ChatFormatting.GRAY));
			return;
		}
		if (bp.mode() == PlacementMode.LINE) {
			out.accept(Component.translatable(TableTexts.key("line_hint")).withStyle(ChatFormatting.DARK_GRAY));
			out.accept(Component.translatable(TableTexts.key(bp.id().equals("gate") ? "materials_gate" : "materials_wall")).withStyle(ChatFormatting.DARK_GRAY));
		}
		for (MaterialList.Line l : bp.materials().lines()) {
			out.accept(Component.literal(l.material().words(l.count())).withStyle(ChatFormatting.GRAY));
		}
		if (bp.id().equals("lamp_post")) {
			out.accept(Component.translatable("item.villageheart.blueprint.lamp_radius", LampLight.radius(LampLight.LANTERN_EMISSION, 2))
					.withStyle(ChatFormatting.DARK_GRAY));
		}
		if (bp.id().equals("gate")) out.accept(Component.translatable(TableTexts.key("gate_note")).withStyle(ChatFormatting.DARK_GRAY));
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		if (!(ctx.getLevel() instanceof ServerLevel level) || !(ctx.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
		return BlueprintUse.click(player, level, ctx.getItemInHand(), ctx.getClickedPos(), ctx.isSecondaryUseActive());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
		ItemStack stack = player.getItemInHand(hand);
		String id = idOf(stack);
		// in the air: sneaking turns; a village plan that is locked is let go
		boolean letGo = id != null && PlayerBlueprintCapture.isPlayerPlanId(id) && stack.get(ModComponents.BLUEPRINT_SITE) != null;
		if (!player.isSecondaryUseActive() && !letGo) return InteractionResult.PASS;
		return BlueprintUse.click(sp, server, stack, null, player.isSecondaryUseActive());
	}
}
