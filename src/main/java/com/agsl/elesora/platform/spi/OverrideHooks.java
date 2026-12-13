package com.agsl.elesora.platform.spi;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonElement;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

public final class OverrideHooks {
    public record Outcome(boolean handled, List<ItemStack> outputs) {
        public static final Outcome PASS = new Outcome(false, List.of());
    }

    public interface ProcessOverride {
        boolean applies(ResourceLocation target, JsonElement when);

        Outcome apply(ServerLevel level, ResourceLocation target, JsonElement when);
    }

    public interface RecipeOverride {
        Optional<List<ItemStack>> resolve(ServerLevel level, ResourceLocation recipeId);
    }

    public interface LootOverride {
        Optional<List<ItemStack>> resolve(ServerLevel level, ResourceLocation tableId,
                                          LootContext context);
    }

    private static final List<ProcessOverride> PROCESS = new ArrayList<>();
    private static final List<RecipeOverride> RECIPE = new ArrayList<>();
    private static final List<LootOverride> LOOT = new ArrayList<>();

    private OverrideHooks() {
    }

    public static void register(ProcessOverride override) {
        PROCESS.add(override);
    }

    public static void register(RecipeOverride override) {
        RECIPE.add(override);
    }

    public static void register(LootOverride override) {
        LOOT.add(override);
    }

    public static List<ProcessOverride> processes() {
        return List.copyOf(PROCESS);
    }

    public static List<RecipeOverride> recipes() {
        return List.copyOf(RECIPE);
    }

    public static List<LootOverride> loot() {
        return List.copyOf(LOOT);
    }

    public static void clear() {
        PROCESS.clear();
        RECIPE.clear();
        LOOT.clear();
    }
}
