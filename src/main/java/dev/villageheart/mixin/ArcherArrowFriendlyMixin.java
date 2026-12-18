package dev.villageheart.mixin;

import dev.villageheart.worker.guard.Guards;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * #52 (Kees, 2026-12-18): an archer's arrow never hurts a villager, a player or an iron golem. It is cancelled before vanilla's hit
 * (damage, a Flame bow's fire, knockback) and the arrow is gone.
 */
@Mixin(AbstractArrow.class)
abstract class ArcherArrowFriendlyMixin {
	@Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
	private void villageheart$noFriendlyFire(EntityHitResult hit, CallbackInfo ci) {
		AbstractArrow self = (AbstractArrow) (Object) this;
		Entity target = hit.getEntity();
		if (!(self.getOwner() instanceof Villager owner) || !Guards.isGuard(owner)) return;
		if (target instanceof Villager || target instanceof Player || target instanceof IronGolem) {
			self.discard();
			ci.cancel();
		}
	}
}
