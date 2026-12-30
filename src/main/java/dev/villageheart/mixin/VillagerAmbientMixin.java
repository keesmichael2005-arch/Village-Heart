package dev.villageheart.mixin;

import dev.villageheart.talk.Talks;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** #162: no "hrmm" through its own words: a villager that is talking makes no ambient sound (the server plays them). */
@Mixin(Villager.class)
abstract class VillagerAmbientMixin {
	@Inject(method = "getAmbientSound", at = @At("HEAD"), cancellable = true)
	private void villageheart$quietWhileTalking(CallbackInfoReturnable<SoundEvent> cir) {
		Villager self = (Villager) (Object) this;
		if (!self.level().isClientSide() && Talks.talking(self)) cir.setReturnValue(null);
	}
}
