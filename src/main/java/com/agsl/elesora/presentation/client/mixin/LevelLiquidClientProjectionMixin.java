package com.agsl.elesora.presentation.client.mixin;

import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import com.agsl.elesora.presentation.client.LiquidFieldState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelLiquidClientProjectionMixin {
    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void elesora$projectClientOwnedFluid(BlockPos pos, CallbackInfoReturnable<FluidState> result) {
        if (!((Object) this instanceof ClientLevel level)) {
            return;
        }
        if (LiquidFieldState.isView(pos)) {
            return;
        }
        var cell = LiquidFieldState.cellAt(pos);
        if (cell == null) {
            return;
        }
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LiquidBlock) || state.getBlock() instanceof SubstanceLiquidBlock) {
            return;
        }
        if (cell.volume() >= LiquidVolume.FULL - 1.0e-6) {
            result.setReturnValue(ModFluids.SUBSTANCE.get().getSource(false));
        } else if (cell.volume() > 0.0F) {
            int amount = Math.max(1, Math.min(7, (int) Math.ceil(cell.volume() * LiquidVolume.LEVELS)));
            result.setReturnValue(ModFluids.SUBSTANCE.get().getFlowing(amount, false));
        }
    }
}
