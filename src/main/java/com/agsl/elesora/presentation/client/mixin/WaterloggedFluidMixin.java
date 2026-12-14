package com.agsl.elesora.presentation.client.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
public abstract class WaterloggedFluidMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void elesora$keepWaterloggedContained(Level level, BlockPos pos, FluidState state,
                                                  CallbackInfo callback) {
        BlockState block = level.getBlockState(pos);
        if (block.hasProperty(BlockStateProperties.WATERLOGGED)
                && block.getValue(BlockStateProperties.WATERLOGGED)) {
            callback.cancel();
        }
    }
}
