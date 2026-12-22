package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.NativeLiquidBridge;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelLiquidProjectionMixin {
    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void elesora$projectOwnedFluid(BlockPos pos, CallbackInfoReturnable<FluidState> result) {
        if (!((Object) this instanceof ServerLevel level)) {
            return;
        }
        if (FluidServerRuntime.deferOldChain(level)) {
            return;
        }
        ContentField field = ContentField.active(level);
        if (field == null || !field.nativeOwned(pos) || !level.hasChunkAt(pos)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LiquidBlock) || state.getBlock() instanceof SubstanceLiquidBlock) {
            return;
        }
        var cell = field.cell(pos);
        if (cell.empty()) {
            result.setReturnValue(Fluids.EMPTY.defaultFluidState());
        } else if (cell.volume() >= LiquidVolume.FULL - 1.0e-9) {
            result.setReturnValue(ModFluids.SUBSTANCE.get().getSource(false));
        } else {
            int amount = Math.max(1, Math.min(7, (int) Math.ceil(cell.volume() * LiquidVolume.LEVELS)));
            result.setReturnValue(ModFluids.SUBSTANCE.get().getFlowing(amount, false));
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void elesora$protectOwnedFluid(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                           CallbackInfoReturnable<Boolean> result) {
        if (!((Object) this instanceof ServerLevel level)) {
            return;
        }
        if (FluidServerRuntime.deferOldChain(level)) {
            return;
        }
        ContentField field = ContentField.active(level);
        if (field != null && field.nativeOwned(pos)) {
            if (state.getBlock() instanceof LiquidBlock && !(state.getBlock() instanceof SubstanceLiquidBlock)
                    && !NativeLiquidBridge.allowNativeProjection(level, pos, state)) {
                result.setReturnValue(false);
                return;
            }
            NativeLiquidBridge.recordProjectionChange(level, pos, state);
        }
    }
}
