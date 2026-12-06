package dev.villageheart.mixin;

import dev.villageheart.build.Sandbox;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nothing changes on its own in the blueprint sandbox: no crop growth, grass spread, leaf decay or melting. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class SandboxGrowthMixin {
	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void villageheart$noSandboxRandomTicks(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (Sandbox.isSandbox(level)) ci.cancel();
	}
}
