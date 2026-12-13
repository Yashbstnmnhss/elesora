package com.agsl.elesora.binding;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class Predicates {
    private static volatile HolderLookup.Provider registries;
    private static volatile ServerLevel level;
    private static final Map<String, LootItemCondition> cache = new ConcurrentHashMap<>();

    private Predicates() {
    }

    public static void setRegistries(HolderLookup.Provider value) {
        registries = value;
        cache.clear();
    }

    public static void setLevel(ServerLevel value) {
        level = value;
    }

    public static boolean test(JsonElement element, ResourceLocation target) {
        if (element == null || element.isJsonNull() || target == null) {
            return false;
        }
        LootItemCondition condition = parse(element);
        if (condition == null) {
            return false;
        }
        Item item = BuiltInRegistries.ITEM.get(target);
        if (item == null) {
            return false;
        }
        LootContext context = context(item.getDefaultInstance());
        return context != null && condition.test(context);
    }

    private static LootItemCondition parse(JsonElement spec) {
        HolderLookup.Provider provider = registries;
        if (provider == null) {
            return null;
        }
        return cache.computeIfAbsent(spec.toString(), ignored -> {
            var ops = RegistryOps.create(JsonOps.INSTANCE, provider);
            return LootItemCondition.DIRECT_CODEC.parse(ops, spec).result().orElse(null);
        });
    }

    private static LootContext context(ItemStack stack) {
        ServerLevel serverLevel = level;
        if (serverLevel == null) {
            return null;
        }
        try {
            LootParams params = new LootParams.Builder(serverLevel)
                    .withParameter(LootContextParams.TOOL, stack)
                    .create(LootContextParamSets.EMPTY);
            return new LootContext.Builder(params)
                    .withOptionalRandomSource(serverLevel.getRandom())
                    .create(java.util.Optional.empty());
        } catch (Throwable error) {
            return null;
        }
    }
}
