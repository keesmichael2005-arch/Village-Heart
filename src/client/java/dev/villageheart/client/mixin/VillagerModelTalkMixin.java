package dev.villageheart.client.mixin;

import dev.villageheart.client.talk.PlainTalk;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** #162: a talking villager nods and lifts its arms when no resource pack animates it. */
@Mixin(VillagerModel.class)
abstract class VillagerModelTalkMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)V", at = @At("TAIL"))
	private void villageheart$talk(VillagerRenderState state, CallbackInfo ci) { PlainTalk.pose((VillagerModel) (Object) this, state); }
}
