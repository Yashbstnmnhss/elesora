package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
public abstract class CrossbowInventoryMixin {
    @Inject(method = "tryLoadProjectiles", at = @At("HEAD"), cancellable = true)
    private static void elesora$guardLoad(LivingEntity shooter, ItemStack crossbow,
                                          CallbackInfoReturnable<Boolean> callback) {
        if (CraftingInventoryGuard.ownsInventory(shooter.getProjectile(crossbow))) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "performShooting", at = @At("HEAD"), cancellable = true)
    private void elesora$guardShoot(Level level, LivingEntity shooter, InteractionHand hand, ItemStack weapon,
                                    float velocity, float inaccuracy, LivingEntity target, CallbackInfo callback) {
        ChargedProjectiles projectiles = weapon.get(DataComponents.CHARGED_PROJECTILES);
        if (projectiles != null && projectiles.getItems().stream().anyMatch(CraftingInventoryGuard::ownsInventory)) {
            callback.cancel();
        }
    }
}
