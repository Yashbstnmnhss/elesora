package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceInventoryMixin {
    @Inject(method = "canBurn", at = @At("HEAD"), cancellable = true)
    private static void elesora$guardBurn(RegistryAccess registryAccess, RecipeHolder<?> recipe,
                                          NonNullList<ItemStack> inventory, int maxStackSize,
                                          AbstractFurnaceBlockEntity furnace, CallbackInfoReturnable<Boolean> callback) {
        if (inventory.size() >= 2 && (CraftingInventoryGuard.ownsInventory(inventory.get(0))
                || CraftingInventoryGuard.ownsInventory(inventory.get(1)))) {
            callback.setReturnValue(false);
        }
    }
}
