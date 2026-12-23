package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.compat.BucketDispenseCompat;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BubbleColumnBlock.class)
public abstract class BubbleColumnBlockMixin {
    @Inject(method = "pickupBlock", at = @At("HEAD"), cancellable = true)
    private void elesora$pickupBlock(Player player, LevelAccessor level, BlockPos pos,
                                     BlockState state, CallbackInfoReturnable<ItemStack> callback) {
        if (level instanceof ServerLevel server && FluidServerRuntime.active(server)) {
            callback.setReturnValue(BucketDispenseCompat.pickup(server, pos));
            callback.cancel();
        }
    }
}
