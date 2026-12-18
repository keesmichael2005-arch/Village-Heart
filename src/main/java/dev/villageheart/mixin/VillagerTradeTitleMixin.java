package dev.villageheart.mixin;

import dev.villageheart.core.heart.VillagerNames;
import dev.villageheart.worker.WorkerAttachments;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * #111: an unhired villager's trade window is titled {@code <name> · <profession>}, the name the Heart's Villagers tab shows, so the
 * player can match the villager they trade with to its row. Only the title changes: the offers, the level and vanilla's level text
 * after the title are untouched. A hired worker keeps vanilla's title.
 */
@Mixin(Villager.class)
abstract class VillagerTradeTitleMixin {
	@ModifyArg(method = "startTrading", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/npc/villager/Villager;openTradingScreen(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;I)V"),
			index = 1)
	private Component villageheart$nameInTradeTitle(Component vanilla) {
		Villager self = (Villager) (Object) this;
		if (WorkerAttachments.isWorker(self)) return vanilla;
		String custom = self.hasCustomName() ? self.getCustomName().getString() : "";
		String name = VillagerNames.shown(custom, self.getUUID());
		return Component.literal(name + VillagerNames.TRADE_SEPARATOR).append(self.getVillagerData().profession().value().name());
	}
}
