package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.core.Holder;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoomMenu.class)
public abstract class LoomInventoryMixin {
    @Inject(method = "slotsChanged", at = @At("HEAD"), cancellable = true)
    private void elesora$guardChanged(Container container, CallbackInfo callback) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (CraftingInventoryGuard.containsSlots(menu, 3)) {
            CraftingInventoryGuard.clearResult(menu, 3);
            callback.cancel();
        }
    }

    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void elesora$guardResult(Holder<BannerPattern> pattern, CallbackInfo callback) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (CraftingInventoryGuard.containsSlots(menu, 3)) {
            CraftingInventoryGuard.clearResult(menu, 3);
            callback.cancel();
        }
    }
}
