package com.agsl.elesora.platform.mixin;
import com.agsl.elesora.materialize.form.DyeAcquisition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(CauldronInteraction.class)
public interface DyeWashWitnessMixin {
    // The native cauldron has no owned dye/solvent transfer. Fail closed for measured stacks.
    @Inject(method="lambda$static$5",at=@At("HEAD"),cancellable=true)
    private static void elesora$guardOwnedWash(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,ItemStack stack,CallbackInfoReturnable<ItemInteractionResult> cir) {
        if(stack.has(com.agsl.elesora.content.ElesoraComponents.INGREDIENT_INVENTORY.get()) && stack.has(net.minecraft.core.component.DataComponents.DYED_COLOR))cir.setReturnValue(ItemInteractionResult.FAIL);
    }
    // Native interaction removes the color first and lowers the water level; record only actual success.
    @Inject(method="lambda$static$5",at=@At("RETURN"))
    private static void elesora$recordWash(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,ItemStack stack,CallbackInfoReturnable<ItemInteractionResult> cir) {
        if(!level.isClientSide && cir.getReturnValue().consumesAction())DyeAcquisition.washed(stack);
    }
}
