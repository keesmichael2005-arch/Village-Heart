package dev.villageheart.client.mixin;

import dev.villageheart.client.talk.PlainTalk;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** #162: who is being drawn and how loud it talks, for {@link VillagerModelTalkMixin}. */
@Mixin(VillagerRenderer.class)
abstract class VillagerRendererTalkMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/npc/villager/Villager;Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;F)V",
			at = @At("TAIL"))
	private void villageheart$talk(Villager villager, VillagerRenderState state, float partialTick, CallbackInfo ci) {
		PlainTalk.extract(villager, state);
	}
}
