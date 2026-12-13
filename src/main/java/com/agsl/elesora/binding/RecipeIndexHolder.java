package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Set;

public final class RecipeIndexHolder {
    private static volatile Set<ResourceLocation> outputs = Set.of();
    private static volatile Set<ResourceLocation> inputs = Set.of();

    private RecipeIndexHolder() {
    }

    public static void set(Set<ResourceLocation> newOutputs, Set<ResourceLocation> newInputs) {
        outputs = newOutputs == null ? Set.of() : newOutputs;
        inputs = newInputs == null ? Set.of() : newInputs;
    }

    public static boolean isOutput(ResourceLocation id) {
        return outputs.contains(id);
    }

    public static boolean isInput(ResourceLocation id) {
        return inputs.contains(id);
    }

    public static Set<ResourceLocation> inputs() {
        return inputs;
    }
}
