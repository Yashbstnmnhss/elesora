package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.FinishInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChangeOverTimeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChangeOverTimeBlock.class)
public interface OwnedWeatheringMixin {
    @Inject(method = "lambda$changeOverTime$0", at = @At("HEAD"), cancellable = true)
    private static void elesora$ownedWeathering(ServerLevel level, BlockPos pos, BlockState target, CallbackInfo ci) {
        if (FinishInteractions.weatherOwned(level, pos, target))
            ci.cancel();
    }
}
