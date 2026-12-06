package dev.villageheart.mixin;

import dev.villageheart.build.Sandbox;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Portals built in the blueprint sandbox lead nowhere: the only ways out give players their own things back. */
@Mixin(Entity.class)
abstract class SandboxPortalMixin {
	@Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
	private void villageheart$noSandboxPortals(boolean allowPassengers, CallbackInfoReturnable<Boolean> cir) {
		if (Sandbox.isSandbox(((Entity) (Object) this).level())) cir.setReturnValue(false);
	}
}
