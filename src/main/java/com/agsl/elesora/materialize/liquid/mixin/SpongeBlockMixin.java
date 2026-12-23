package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.compat.SpongeCompat;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SpongeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpongeBlock.class)
public abstract class SpongeBlockMixin {
    @Inject(method = "tryAbsorbWater", at = @At("HEAD"), cancellable = true)
    private void elesora$absorbFiniteWater(Level level, BlockPos pos, CallbackInfo callback) {
        if (!(level instanceof ServerLevel server) || !FluidServerRuntime.deferOldChain(server)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        AbsorbentSpec spec = AbsorbentSpec.Holder.match(state.getBlock());
        if (spec == null) {
            return;
        }
        callback.cancel();
        SpongeCompat.absorb(server, pos, spec);
    }
}
