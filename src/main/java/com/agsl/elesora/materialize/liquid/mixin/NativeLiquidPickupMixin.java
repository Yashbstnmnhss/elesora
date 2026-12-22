package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LiquidBlock.class)
public abstract class NativeLiquidPickupMixin {
    @Inject(method = "pickupBlock", at = @At("HEAD"), cancellable = true)
    private void elesora$protectOwnedInventory(Player player, LevelAccessor level, BlockPos pos,
                                               BlockState state, CallbackInfoReturnable<ItemStack> result) {
        if (level instanceof ServerLevel server) {
            if (FluidServerRuntime.deferOldChain(server) && FluidServerRuntime.manages(server, pos)) {
                result.setReturnValue(ItemStack.EMPTY);
                return;
            }
            ContentField field = ContentField.active(server);
            if (field != null && field.nativeOwned(pos)) {
                result.setReturnValue(ItemStack.EMPTY);
            }
        }
    }
}
