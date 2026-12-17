package dev.villageheart.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * #97: a valid pen's fence gate is a closed gate for animals even while a worker holds it open. {@code WalkNodeEvaluatorMixin} keeps
 * animals from planning a path through it, but a cull hit knocks an animal back about 2.7 blocks and a crowded pen pushes animals about,
 * so one could still fly or be shoved out through the open gateway. Animals on a lead or carrying a rider pass as before (a player leads
 * animals in and out). Server side only: the client never moves these animals itself.
 */
@Mixin(FenceGateBlock.class)
abstract class PenGateCollisionMixin {
	@Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
	private void villageheart$penGateHoldsAnimals(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
			CallbackInfoReturnable<VoxelShape> cir) {
		if (!state.getValue(FenceGateBlock.OPEN) || !dev.villageheart.worker.ranch.PenGates.any()) return;
		if (!(context instanceof EntityCollisionContext ec) || !(ec.getEntity() instanceof Animal a)) return;
		if (a.isLeashed() || a.isVehicle() || !(a.level() instanceof ServerLevel server)) return;
		if (!dev.villageheart.worker.ranch.PenGates.isPenGate(server, pos)) return;
		cir.setReturnValue(state.setValue(FenceGateBlock.OPEN, false).getCollisionShape(level, pos, context));
	}
}
