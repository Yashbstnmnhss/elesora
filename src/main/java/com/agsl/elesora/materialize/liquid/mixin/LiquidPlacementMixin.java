package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.LiquidPlacement;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class LiquidPlacementMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/neoforged/neoforge/common/CommonHooks;onPlaceItemIntoWorld(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult elesora$settlePlacement(UseOnContext context, Operation<InteractionResult> original) {
        if (!(context.getLevel() instanceof ServerLevel level)
                || FluidServerRuntime.deferOldChain(level)) {
            return original.call(context);
        }
        try (var placement = new LiquidPlacement(level)) {
            InteractionResult result = original.call(context);
            if (result.consumesAction()) {
                placement.accept();
            }
            return result;
        }
    }
}
