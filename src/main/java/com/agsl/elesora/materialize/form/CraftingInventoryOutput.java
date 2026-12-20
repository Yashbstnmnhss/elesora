package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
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

public final class CraftingInventoryOutput {
    private CraftingInventoryOutput() {
    }

    public static ItemStack attach(ServerLevel level, CraftingContainer grid,
                                   RecipeHolder<?> recipe, ItemStack output) {
        if (level == null || grid == null || recipe == null || output == null || output.isEmpty()
                || !(recipe.value() instanceof CraftingRecipe crafting)
                || !supported(crafting)) {
            return output;
        }
        var table = ElementTableHolder.get();
        if (table == null) {
            return output;
        }
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElse(null);
        if (basis == null) {
            return output;
        }
        var positioned = grid.asPositionedCraftInput();
        var remainder = crafting.getRemainingItems(positioned.input());
        ItemStack candidateOutput = output;
        if (output.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            var inherited = output.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            boolean found = crafting.getClass() == FireworkStarFadeRecipe.class
                    && positioned.input().items().stream().anyMatch(stack -> !stack.isEmpty()
                    && inherited.equals(stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get())));
            if (!found) {
                return output;
            }
            candidateOutput = output.copy();
            candidateOutput.remove(ElesoraComponents.INGREDIENT_INVENTORY.get());
        }
        var capture = CraftingAllocation.capture(recipe.id(), positioned, candidateOutput, remainder, table,
                basis, WorldFormUnits.get(level));
        if (capture.status() != CraftingAllocation.Status.READY || capture.candidate() == null) {
            return output;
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
                || type == FireworkStarFadeRecipe.class || type == SuspiciousStewRecipe.class;
    }
}
