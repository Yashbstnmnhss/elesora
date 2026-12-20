package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CampfireBlockEntity.class)
public abstract class CampfireInventoryMixin {
    @Inject(method = "placeFood", at = @At("HEAD"), cancellable = true)
    private void elesora$guardPlace(LivingEntity entity, ItemStack food, int cookTime,
                                    CallbackInfoReturnable<Boolean> callback) {
        if (CraftingInventoryGuard.ownsInventory(food)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "cookTick", at = @At("HEAD"), cancellable = true)
    private static void elesora$guardCooking(Level level, BlockPos pos, BlockState state,
                                              CampfireBlockEntity campfire, CallbackInfo callback) {
        if (campfire.getItems().stream().anyMatch(CraftingInventoryGuard::ownsInventory)) {
            callback.cancel();
        }
    }
}
