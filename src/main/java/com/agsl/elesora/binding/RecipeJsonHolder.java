package com.agsl.elesora.binding;

import java.util.List;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;

public final class RecipeJsonHolder {
    public record JsonRecipe(ResourceLocation output, List<ResourceLocation> inputs) {
    }

    private static volatile Set<ResourceLocation> outputs = Set.of();
    private static volatile Set<ResourceLocation> inputs = Set.of();
    private static volatile List<JsonRecipe> recipes = List.of();

    private RecipeJsonHolder() {
    }

    public static void set(Set<ResourceLocation> newOutputs, Set<ResourceLocation> newInputs,
                           List<JsonRecipe> newRecipes) {
        outputs = newOutputs == null ? Set.of() : newOutputs;
        inputs = newInputs == null ? Set.of() : newInputs;
        recipes = newRecipes == null ? List.of() : newRecipes;
    }

    public static Set<ResourceLocation> outputs() {
        return outputs;
    }

    public static Set<ResourceLocation> inputs() {
        return inputs;
    }

    public static List<JsonRecipe> recipes() {
        return recipes;
    }
}
