package dev.villageheart.mixin;

import dev.villageheart.worker.job.AwayTrips;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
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

	/**
	 * #24: vanilla sets the Invisible flag from the effects whenever they change, so a potion of invisibility ending underground made the
	 * hidden miner visible in its shaft. While away it stays invisible; it comes up visible or not by its effects ({@code AwayTrips.surface}).
	 */
	@Inject(method = "updateInvisibilityStatus", at = @At("RETURN"))
	private void villageheart$hiddenAwayStaysInvisible(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof Villager v && AwayTrips.isAway(v)) v.setInvisible(true);
	}

	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private void villageheart$hiddenAwayNotPushable(CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof Villager v && AwayTrips.isAway(v)) cir.setReturnValue(false);
	}
}
