package dev.villageheart.mixin;

import dev.villageheart.core.path.PathDrop;
import dev.villageheart.worker.WorkerAttachments;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hired villagers will not plan a path that drops more than one block, so they do not walk off roofs and take fall damage.
 */
@Mixin(Mob.class)
abstract class MobMaxFallMixin {
	@Inject(method = "getMaxFallDistance", at = @At("HEAD"), cancellable = true)
	private void villageheart$noLongDrops(CallbackInfoReturnable<Integer> cir) {
		if (!((Object) this instanceof Villager v)) return;
		if (!WorkerAttachments.isWorker(v)) return;
		cir.setReturnValue(PathDrop.maxBlocks());
	}
}
