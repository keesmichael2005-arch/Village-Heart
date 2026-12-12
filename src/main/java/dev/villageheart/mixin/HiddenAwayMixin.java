package dev.villageheart.mixin;

import dev.villageheart.worker.job.AwayTrips;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A miner on an away trip (or an old world's hunter, until it is restored) is hidden. {@code isPickable} lives on {@link LivingEntity}, not {@link net.minecraft.world.entity.Entity},
 * so the inject has to sit here or the villager's override would still catch the crosshair.
 */
@Mixin(LivingEntity.class)
abstract class HiddenAwayMixin {
	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void villageheart$hiddenAwayNotPickable(CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof Villager v && AwayTrips.isAway(v)) cir.setReturnValue(false);
	}

	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private void villageheart$hiddenAwayNotPushable(CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof Villager v && AwayTrips.isAway(v)) cir.setReturnValue(false);
	}
}
