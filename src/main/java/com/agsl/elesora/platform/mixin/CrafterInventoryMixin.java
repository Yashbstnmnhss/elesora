package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import com.agsl.elesora.materialize.form.CraftingInventoryOutput;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CrafterBlock.class)
public abstract class CrafterInventoryMixin {
    @Redirect(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack elesora$attachInventory(CraftingRecipe recipe, RecipeInput input, HolderLookup.Provider registries,
                                              BlockState state, ServerLevel level, BlockPos pos) {
        ItemStack output = recipe.assemble((CraftingInput) input, registries);
        if (!(level.getBlockEntity(pos) instanceof CrafterBlockEntity crafter)) {
            return output;
        }
        var selected = CrafterBlock.getPotentialResults(level, (CraftingInput) input).orElse(null);
        ItemStack attached = selected != null && selected.value() == recipe
                ? CraftingInventoryOutput.attach(level, crafter, selected, output) : output;
        return attached == output && CraftingInventoryGuard.containsInventory(crafter) ? ItemStack.EMPTY : attached;
    }
}
