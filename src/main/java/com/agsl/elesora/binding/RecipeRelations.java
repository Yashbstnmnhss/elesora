package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.compile.BindingSolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import com.agsl.elesora.thermo.Phase;

public final class RecipeRelations {
    public record Stat(int total, int unity, int loss, int gain, int multiOut, int phaseChange,
                       List<String> samples) {
    }

    private RecipeRelations() {
    }

    public static Map<String, Stat> collect(MinecraftServer server) {
        Map<String, int[]> counters = new LinkedHashMap<>();
        Map<String, List<String>> samples = new HashMap<>();
        for (var holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
            if (typeId == null) {
                continue;
            }
            String type = typeId.toString();
            int[] counts = counters.computeIfAbsent(type, key -> new int[6]);
            counts[0]++;
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            ResourceLocation outId = BuiltInRegistries.ITEM.getKey(result.getItem());
            double outMass = BindingSolver.resolve(outId).mass() * result.getCount();
            double inMass = 0.0;
            int inCount = 0;
            boolean phasesDiffer = false;
            Phase outPhase = BindingSolver.resolve(outId).phase();
            for (var ingredient : recipe.getIngredients()) {
                var stacks = ingredient.getItems();
                if (stacks.length == 0) {
                    continue;
                }
                ResourceLocation inId = BuiltInRegistries.ITEM.getKey(stacks[0].getItem());
                Binding binding = BindingSolver.resolve(inId);
                inMass += binding.mass();
                inCount++;
                if (outPhase != null && binding.phase() != null && binding.phase() != outPhase) {
                    phasesDiffer = true;
                }
            }
            if (phasesDiffer) {
                counts[5]++;
            }
            if (result.getCount() > 1 || recipe.getIngredients().size() > 1) {
                counts[4]++;
            }
            if (inMass <= 0.0) {
                continue;
            }
            double ratio = outMass / inMass;
            if (Math.abs(ratio - 1.0) <= 0.05) {
                counts[1]++;
            } else if (ratio < 0.95) {
                counts[2]++;
            } else {
                counts[3]++;
            }
            List<String> sample = samples.computeIfAbsent(type, key -> new ArrayList<>());
            if (sample.size() < 3 && inCount > 0) {
                String input = inputName(recipe);
                sample.add(input + "->" + outId.getPath() + " x" + result.getCount()
                        + " r=" + Math.round(ratio * 100) / 100.0
                        + " m=" + Math.round(outMass * 10) / 10.0 + "/" + Math.round(inMass * 10) / 10.0
                        + " v=" + Math.round(VolumeModel.volumeOf(outId) * 1000) / 1000.0
                        + " b=" + BundleHolder.bundleOf(outId));
            }
        }
        Map<String, Stat> stats = new LinkedHashMap<>();
        counters.forEach((type, counts) -> stats.put(type, new Stat(counts[0], counts[1], counts[2],
                counts[3], counts[4], counts[5], List.copyOf(samples.getOrDefault(type, List.of())))));
        return stats;
    }

    private static ResourceLocation recipeInputId(Recipe<?> recipe) {
        var ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            return null;
        }
        var stacks = ingredients.getFirst().getItems();
        if (stacks.length == 0) {
            return null;
        }
        return BuiltInRegistries.ITEM.getKey(stacks[0].getItem());
    }

    private static String inputName(Recipe<?> recipe) {
        ResourceLocation id = recipeInputId(recipe);
        return id == null ? "?" : id.getPath();
    }
}
