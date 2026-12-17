package dev.villageheart.mixin;

import dev.villageheart.worker.job.AwayTrips;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * #24: a hidden miner is untouchable (invulnerable, out of reach), but vanilla's {@code Villager.thunderHit} ignores that and turns a
 * villager struck by lightning into a witch, so a bolt down an open shaft lost the miner. While away, lightning does nothing to it.
 */
@Mixin(Villager.class)
abstract class HiddenAwayThunderMixin {
	@Inject(method = "thunderHit", at = @At("HEAD"), cancellable = true)
	private void villageheart$hiddenAwayIgnoresLightning(ServerLevel level, LightningBolt bolt, CallbackInfo ci) {
		if (AwayTrips.isAway((Villager) (Object) this)) ci.cancel();
	}
}
