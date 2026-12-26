package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.minecraft.world.item.crafting.FireworkStarRecipe;
import net.minecraft.world.item.crafting.FireworkStarFadeRecipe;
import net.minecraft.world.item.crafting.SuspiciousStewRecipe;
import net.minecraft.world.item.crafting.DecoratedPotRecipe;
import net.minecraft.world.item.crafting.ArmorDyeRecipe;

public final class CraftingInventoryOutput {
    private CraftingInventoryOutput() {
    }

    public static ItemStack attach(ServerLevel level, CraftingContainer grid,
                                   RecipeHolder<?> recipe, ItemStack output) {
        if (level == null || grid == null || recipe == null || output == null || output.isEmpty()
                || !(recipe.value() instanceof CraftingRecipe crafting)) {
            return output;
        }
        var table = ElementTableHolder.get();
        if (table == null) {
            return output;
        }
        if (BindingSavedData.get(level.getServer().overworld()).hasSnapshot())
            com.agsl.elesora.binding.MaterialEvidenceAudit.snapshot(level.getServer());
        var positioned = grid.asPositionedCraftInput();
        var remainder = crafting.getRemainingItems(positioned.input());
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElse(null);
        if (basis == null) {
            return CraftingWitnessOutput.attach(level, recipe, crafting, positioned.input(), remainder, output);
        }
        // The actual two-slot vanilla wax recipe keeps the measured base and the
        // separately counted, uncalibrated honeycomb. No fictitious mole value.
        if (output.getCount()==1 && output.getItem() instanceof net.minecraft.world.item.BlockItem block
                && remainder.stream().allMatch(ItemStack::isEmpty)) {
            var inputs=positioned.input().items().stream().filter(stack->!stack.isEmpty()).toList();
            if(inputs.size()==2) {
                var base=inputs.stream().filter(stack->stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())).toList();
                var wax=inputs.stream().filter(stack->stack.is(net.minecraft.world.item.Items.HONEYCOMB)).toList();
                if(base.size()==1 && wax.size()==1 && base.getFirst()!=wax.getFirst()) {
                    var coated=OwnedCopperReaction.wax(level,base.getFirst(),wax.getFirst(),block.getBlock().defaultBlockState());
                    if(coated.isPresent())return coated.orElseThrow();
                }
            }
        }
        if (!supported(crafting)) {
            return CraftingWitnessOutput.attach(level, recipe, crafting, positioned.input(), remainder, output);
        }
        ItemStack candidateOutput = output;
        if (output.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            var inherited = output.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            boolean found = (crafting.getClass() == FireworkStarFadeRecipe.class || crafting.getClass()==ArmorDyeRecipe.class)
                    && output.getCount()==1 && positioned.input().items().stream().anyMatch(stack -> !stack.isEmpty()
                    && stack.is(output.getItem()) && inherited.equals(stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get())));
            if (!found) {
                return output;
            }
            candidateOutput = output.copy();
            candidateOutput.remove(ElesoraComponents.INGREDIENT_INVENTORY.get());
        }
        long fingerprint = BindingSavedData.get(level.getServer().overworld()).witnessFingerprint();
        var capture = CraftingAllocation.capture(recipe.id(), positioned, candidateOutput, remainder, table,
                basis, WorldFormUnits.get(level), stack -> CraftingWitnessOutput.calibratedTraits(stack, fingerprint));
        if (capture.status() != CraftingAllocation.Status.READY || capture.candidate() == null) {
            return CraftingWitnessOutput.attach(level, recipe, crafting, positioned.input(), remainder, output);
        }
        ItemStack result = output.copy();
        result.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), capture.candidate().inventory().orElseThrow());
        FoodReturnInventory.attach(result, positioned.input(), remainder);
        return result;
    }

    private static boolean supported(CraftingRecipe recipe) {
        Class<?> type = recipe.getClass();
        return type == ShapedRecipe.class || type == ShapelessRecipe.class
                || type == FireworkRocketRecipe.class || type == FireworkStarRecipe.class
                || type == FireworkStarFadeRecipe.class || type == SuspiciousStewRecipe.class
                || type == DecoratedPotRecipe.class || type==ArmorDyeRecipe.class;
    }
}
