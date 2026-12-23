package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.InfiniteWaterSupply;
import com.agsl.elesora.materialize.liquid.NativeLiquidBridge;
import com.agsl.elesora.materialize.liquid.Reservoir;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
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
        if (level instanceof ServerLevel server && FluidServerRuntime.deferOldChain(server)) {
            if (WorldgenWaterInitializer.isMainFluid(state)) {
                callback.cancel();
            }
            return;
        }
        if (level instanceof ServerLevel server && NativeLiquidBridge.tick(server, pos)) {
            callback.cancel();
            return;
        }
        if (level instanceof ServerLevel server && Reservoir.tickLegacy(server, pos, state)) {
            callback.cancel();
            return;
        }
        BlockState block = level.getBlockState(pos);
        if (block.hasProperty(BlockStateProperties.WATERLOGGED)
                && block.getValue(BlockStateProperties.WATERLOGGED)) {
            callback.cancel();
        }
    }

    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
    private void elesora$protectLiquidField(LevelAccessor level, BlockPos pos, BlockState block,
                                            Direction direction, FluidState fluid, CallbackInfo callback) {
        if (level instanceof ServerLevel server && FluidServerRuntime.deferOldChain(server)) {
            if (WorldgenWaterInitializer.isMainFluid(fluid)) {
                callback.cancel();
            }
            return;
        }
        if (level instanceof ServerLevel server && !ContentField.get(server).cell(pos).empty()) {
            callback.cancel();
            return;
        }
        if (level instanceof ServerLevel server && InfiniteWaterSupply.interceptNativeCreation(server, pos, fluid)) {
            callback.cancel();
        }
    }
}
