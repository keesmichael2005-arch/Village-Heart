package dev.villageheart.build;

import dev.villageheart.item.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * One book of every village plan. Use it in the air to choose a plan. Use it on the ground to lock that plan, and again to build it.
 * The book is not used up.
 */
public final class BlueprintBookItem extends Item {
	public BlueprintBookItem(Properties properties) { super(properties); }

	@Override
	public Component getName(ItemStack stack) {
		String id = BlueprintItem.idOf(stack);
		return id == null ? Component.translatable("item.villageheart.blueprint_book")
				: Component.translatable("item.villageheart.blueprint_book.named", BlueprintItem.shownName(stack, id));
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		ItemStack stack = ctx.getItemInHand();
		if (BlueprintItem.idOf(stack) == null) {
			if (ctx.getLevel().isClientSide() && ctx.getHand() != null) BlueprintBookHooks.openScreen.accept(ctx.getHand());
			return InteractionResult.SUCCESS;
		}
		if (!(ctx.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
				|| !(ctx.getPlayer() instanceof net.minecraft.server.level.ServerPlayer player)) return InteractionResult.SUCCESS;
		return BlueprintUse.click(player, level, stack, ctx.getClickedPos(), ctx.isSecondaryUseActive());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		String id = BlueprintItem.idOf(stack);
		// sneaking in the air turns what is held; otherwise the book opens
		boolean turn = player.isSecondaryUseActive() && id != null
				&& (stack.get(ModComponents.BLUEPRINT_SITE) != null || dev.villageheart.core.blueprint.PlayerBlueprintCapture.isPlayerPlanId(id));
		if (turn) {
			if (level instanceof net.minecraft.server.level.ServerLevel server
					&& player instanceof net.minecraft.server.level.ServerPlayer sp) {
				return BlueprintUse.click(sp, server, stack, null, true);
			}
			return InteractionResult.SUCCESS;
		}
		if (level.isClientSide()) BlueprintBookHooks.openScreen.accept(hand);
		return InteractionResult.SUCCESS;
	}

	public static ItemStack empty() { return new ItemStack(ModItems.BLUEPRINT_BOOK); }
}
