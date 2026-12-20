package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StonecutterMenu.class)
public abstract class StonecutterInventoryMixin {
    @Shadow private ItemStack input;

    @Inject(method = "slotsChanged", at = @At("HEAD"), cancellable = true)
    private void elesora$guardChanged(Container container, CallbackInfo callback) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (CraftingInventoryGuard.containsSlots(menu, 1)) {
            input = ItemStack.EMPTY;
            CraftingInventoryGuard.clearResult(menu, 1);
            callback.cancel();
        }
    }

    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void elesora$guardResult(CallbackInfo callback) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (CraftingInventoryGuard.containsSlots(menu, 1)) {
            CraftingInventoryGuard.clearResult(menu, 1);
            callback.cancel();
        }
    }
}
