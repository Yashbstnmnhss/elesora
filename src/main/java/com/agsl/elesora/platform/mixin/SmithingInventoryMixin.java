package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmithingMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SmithingMenu.class)
public abstract class SmithingInventoryMixin {
    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void elesora$guardInventory(CallbackInfo callback) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (CraftingInventoryGuard.containsSlots(menu, 3)) {
            CraftingInventoryGuard.clearResult(menu, 3);
            callback.cancel();
        }
    }
}
