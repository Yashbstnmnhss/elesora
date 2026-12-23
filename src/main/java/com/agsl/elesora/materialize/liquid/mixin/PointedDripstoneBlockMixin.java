package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.compat.DripstoneCompat;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PointedDripstoneBlock.class)
public abstract class PointedDripstoneBlockMixin {
    @Inject(method = "maybeTransferFluid", at = @At("HEAD"), cancellable = true)
    private static void elesora$maybeTransferFluid(BlockState state, ServerLevel level, BlockPos pos,
                                                   float randChance, CallbackInfo callback) {
        if (level != null && FluidServerRuntime.deferOldChain(level)) {
            callback.cancel();
            DripstoneCompat.maybeDrip(level, pos, state, randChance);
        }
    }
}
