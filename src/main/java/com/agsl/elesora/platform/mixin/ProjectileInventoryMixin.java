package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.ProjectileDispenseBehavior;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProjectileDispenseBehavior.class)
public abstract class ProjectileInventoryMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private void elesora$guardDispense(BlockSource source, ItemStack stack,
                                       CallbackInfoReturnable<ItemStack> callback) {
        if (CraftingInventoryGuard.ownsInventory(stack)) {
            callback.setReturnValue(stack);
        }
    }
}
