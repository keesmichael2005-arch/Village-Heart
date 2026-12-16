package dev.villageheart.mixin;

import dev.villageheart.worker.walk.WalkMaps;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the walk map current: {@code Level.setBlock} calls {@code updatePOIOnBlockStateChange} for every block that changed, so the walk map
 * reads that column again on the next tick (only when it holds that column's piece and the block's shape or kind changed).
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelWalkMapMixin {
	@Inject(method = "updatePOIOnBlockStateChange", at = @At("HEAD"))
	private void villageheart$walkMapColumn(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
		WalkMaps.blockChanged((ServerLevel) (Object) this, pos, oldState, newState);
	}
}
