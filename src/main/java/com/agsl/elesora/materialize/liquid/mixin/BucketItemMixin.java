package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.compat.BucketDispenseCompat;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BucketItem.class)
public abstract class BucketItemMixin {
    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private void elesora$emptyContents(Player player, Level level, BlockPos pos,
                                       BlockHitResult result, ItemStack container,
                                       CallbackInfoReturnable<Boolean> callback) {
        if (!(level instanceof ServerLevel server) || !FluidServerRuntime.active(server)) {
            return;
        }
        ItemStack actual = container;
        if (actual == null || actual.isEmpty()) {
            actual = ((BucketItem) (Object) this).getDefaultInstance();
        }
        if (!BucketDispenseCompat.handles(actual)) {
            return;
        }
        callback.setReturnValue(BucketDispenseCompat.place(server, pos, actual));
        callback.cancel();
    }
}
