package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.compat.CauldronWeatherCompat;
import com.agsl.elesora.materialize.liquid.compat.DripstoneCompat;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(LayeredCauldronBlock.class)
public abstract class LayeredCauldronBlockMixin {
    @Inject(method = "lowerFillLevel", at = @At("HEAD"), cancellable = true)
    private static void elesora$lowerFillLevel(BlockState state, Level level, BlockPos pos,
                                               CallbackInfo callback) {
        if (!(level instanceof ServerLevel server) || !FluidServerRuntime.deferOldChain(server)) {
            return;
        }
        if (!CauldronWater.isWaterCauldron(state)) {
            return;
        }
        callback.cancel();
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        FluidContent content = FluidServerRuntime.cell(server, pos);
        double volume = VolumeModel.volume(table, content);
        if (volume <= 0.0) {
            FluidServerRuntime.commit(server, Map.of(pos, FluidContent.EMPTY));
            return;
        }
        double taken = Math.min(CauldronWater.unit(), volume);
        LiquidTransfer.Split split = LiquidTransfer.split(table, content, taken);
        FluidServerRuntime.commit(server, Map.of(pos, split.remaining()));
    }

    @Inject(method = "handlePrecipitation", at = @At("HEAD"), cancellable = true)
    private static void elesora$handlePrecipitation(BlockState state, Level level, BlockPos pos,
                                                    Biome.Precipitation precipitation,
                                                    CallbackInfo callback) {
        if (level instanceof ServerLevel server && FluidServerRuntime.deferOldChain(server)
                && CauldronWater.isWaterCauldron(state)) {
            callback.cancel();
            CauldronWeatherCompat.handleRain(server, pos, state, precipitation);
        }
    }

    @Inject(method = "receiveStalactiteDrip", at = @At("HEAD"), cancellable = true)
    private static void elesora$receiveStalactiteDrip(BlockState state, Level level, BlockPos pos,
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
