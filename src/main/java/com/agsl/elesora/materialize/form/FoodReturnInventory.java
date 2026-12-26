package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

import java.util.List;
import java.util.Optional;

public final class FoodReturnInventory {
    private FoodReturnInventory() {
    }

    public static void attach(ItemStack result, CraftingInput input, List<ItemStack> remainders) {
        FoodProperties food = result.get(DataComponents.FOOD);
        IngredientInventory total = result.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        if (result.getCount() != 1 || food == null || total == null || food.usingConvertsTo().isEmpty()
                || input == null || remainders.size() != input.size()) {
            return;
        }
        ItemStack returned = food.usingConvertsTo().get();
        if (returned.isEmpty() || returned.getCount() != 1
                || returned.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return;
        }
        IngredientInventory container = null;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty() || !remainders.get(slot).isEmpty()) {
                continue;
            }
            IngredientInventory inventory = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            if (inventory == null) {
                continue;
            }
            ItemStack comparable = stack.copyWithCount(1);
            comparable.remove(ElesoraComponents.INGREDIENT_INVENTORY.get());
            if (!ItemStack.isSameItemSameComponents(comparable, returned)) {
                continue;
            }
            if (container != null) {
                return;
            }
            container = inventory;
        }
        if (container == null) {
            return;
        }
        try {
            if (IngredientInventory.partitionOwned(total, container, 1, 1).empty()) {
                return;
            }
            ItemStack returnedWithInventory = returned.copy();
            returnedWithInventory.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), container);
            result.set(DataComponents.FOOD, new FoodProperties(food.nutrition(), food.saturation(),
                    food.canAlwaysEat(), food.eatSeconds(), Optional.of(returnedWithInventory), food.effects()));
        } catch (ArithmeticException | IllegalArgumentException ignored) {
        }
    }
}
