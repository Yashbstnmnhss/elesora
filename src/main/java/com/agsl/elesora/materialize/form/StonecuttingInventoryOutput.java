package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;

import java.util.List;

public final class StonecuttingInventoryOutput {
    private StonecuttingInventoryOutput() {}

    public static ItemStack attach(ServerLevel level,RecipeHolder<StonecutterRecipe> recipe,
                                   ItemStack input,ItemStack output) {
        if(!input.has(ElesoraComponents.INGREDIENT_INVENTORY.get()))return output;
        if(recipe==null || output.isEmpty() || !recipe.value().matches(new SingleRecipeInput(input),level))return ItemStack.EMPTY;
        var source=CompositionStore.identityOf(BuiltInRegistries.ITEM.getKey(input.getItem()));
        var target=CompositionStore.identityOf(BuiltInRegistries.ITEM.getKey(output.getItem()));
        if(source.isEmpty() || !source.equals(target))return ItemStack.EMPTY;
        var table=ElementTableHolder.get();
        var basis=table==null?null:WorldMassBasisSavedData.get(level).compatible(table).orElse(null);
        if(basis==null)return ItemStack.EMPTY;
        var positioned=CraftingInput.ofPositioned(1,1,List.of(input));
        var result=CraftingAllocation.capture(recipe.id(),positioned,output,List.of(ItemStack.EMPTY),table,basis,WorldFormUnits.get(level));
        if(result.status()!=CraftingAllocation.Status.READY || result.candidate()==null)return ItemStack.EMPTY;
        var attached=output.copy();
        attached.set(ElesoraComponents.INGREDIENT_INVENTORY.get(),result.candidate().inventory().orElseThrow());
        return attached;
    }
}
