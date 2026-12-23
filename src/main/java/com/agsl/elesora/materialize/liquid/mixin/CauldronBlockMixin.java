package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.compat.CauldronWeatherCompat;
import com.agsl.elesora.materialize.liquid.compat.DripstoneCompat;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CauldronBlock.class)
public abstract class CauldronBlockMixin {
    @Inject(method = "handlePrecipitation", at = @At("HEAD"), cancellable = true)
    private void elesora$handlePrecipitation(BlockState state, Level level, BlockPos pos,
                                            Biome.Precipitation precipitation,
                                            CallbackInfo callback) {
        if (level instanceof ServerLevel server && FluidServerRuntime.deferOldChain(server)
                && CauldronWater.isWaterCauldron(state)
                && precipitation == Biome.Precipitation.RAIN) {
            callback.cancel();
            CauldronWeatherCompat.handleRain(server, pos, state, precipitation);
        }
    }

    @Inject(method = "receiveStalactiteDrip", at = @At("HEAD"), cancellable = true)
    private void elesora$receiveStalactiteDrip(BlockState state, Level level, BlockPos pos,
                                               Fluid fluid, CallbackInfo callback) {
        if (!(level instanceof ServerLevel server) || !FluidServerRuntime.deferOldChain(server)
                || !CauldronWater.isWaterCauldron(state)) {
            return;
        }
        callback.cancel();
        if (fluid == null || !fluid.isSame(Fluids.WATER)) {
            return;
        }
        DripstoneCompat.transferDrip(server, pos);
    }
}
