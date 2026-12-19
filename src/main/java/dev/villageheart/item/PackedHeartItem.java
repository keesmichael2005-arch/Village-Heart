package dev.villageheart.item;

import dev.villageheart.heart.HeartMoves;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

/**
 * The Packed Village Heart (#146): what the Heart becomes when an Owner or Steward presses Move on the Heart screen. Placed like a block,
 * near a bell inside the current claim, it stands there as the village's Heart again ({@link HeartMoves#place}). Destroyed (lava, fire, the
 * void, an explosion, a cactus, despawning), it sends the Heart home ({@link HeartMoves#sendHome}).
 */
public final class PackedHeartItem extends Item {
	public PackedHeartItem(Properties properties) { super(properties); }

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		if (!(ctx.getLevel() instanceof ServerLevel level) || !(ctx.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
		BlockPlaceContext place = new BlockPlaceContext(ctx);
		return HeartMoves.placeFromItem(player, level, place, ctx.getItemInHand());
	}

	/** Burnt, blown up, pricked: the Heart goes home. The void, despawning and {@code /kill} are seen by {@link HeartMoves#register}. */
	@Override
	public void onDestroyed(ItemEntity entity) {
		if (entity.level() instanceof ServerLevel level) HeartMoves.onLost(entity.getItem(), level.getServer());
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		PackedHeart p = stack.get(ModItems.PACKED_HEART);
		if (p == null) {
			out.accept(Component.translatable("item.villageheart.packed_village_heart.untied").withStyle(ChatFormatting.DARK_GRAY));
			return;
		}
		out.accept(Component.translatable("item.villageheart.packed_village_heart.village", p.owner()).withStyle(ChatFormatting.GRAY));
		out.accept(Component.translatable("item.villageheart.packed_village_heart.from", p.x(), p.y(), p.z()).withStyle(ChatFormatting.DARK_GRAY));
		out.accept(Component.translatable("item.villageheart.packed_village_heart.hint").withStyle(ChatFormatting.DARK_GRAY));
	}
}
