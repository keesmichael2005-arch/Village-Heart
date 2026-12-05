package dev.villageheart.mixin;

import dev.villageheart.core.Balance;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * One player in bed skips the night on a server (Kees, 2026-12-05). {@code sleepersNeeded} is the one number behind the night skip
 * ({@code areEnoughSleeping}, {@code areEnoughDeepSleeping}) and the "N/M players sleeping" line, so the vanilla
 * {@code players_sleeping_percentage} rule no longer applies.
 */
@Mixin(SleepStatus.class)
abstract class SleepStatusMixin {
	@Inject(method = "sleepersNeeded", at = @At("HEAD"), cancellable = true)
	private void villageheart$oneSleeperIsEnough(int percentage, CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(Balance.SLEEPERS_TO_SKIP_NIGHT);
	}
}
