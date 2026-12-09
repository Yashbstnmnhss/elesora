package com.agsl.elesora.element;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.lang.LanguageRules;
import com.agsl.elesora.lang.LocalizedNames;
import com.agsl.elesora.reaction.TransformRegistry;
import com.agsl.elesora.reaction.TransformRules;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;

public final class RulesReloadListener implements PreparableReloadListener {
    public static final RulesReloadListener INSTANCE = new RulesReloadListener();

    private RulesReloadListener() {
    }

    @Override
    public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager,
                                          ProfilerFiller prepareProfiler, ProfilerFiller applyProfiler,
                                          Executor prepareExecutor, Executor applyExecutor) {
        CompletableFuture<RulesSnapshot> prepared = CompletableFuture.supplyAsync(() -> {
            PeriodicLaw law = load(manager, "rules/periodic_law.json", PeriodicLaw.CODEC, PeriodicLaw.DEFAULT);
            MarkovNames names = load(manager, "rules/markov_en.json", MarkovNames.CODEC, MarkovNames.DEFAULT);
            TagRules tags = load(manager, "rules/tags.json", TagRules.CODEC, TagRules.DEFAULT);
            LanguageRules languages = load(manager, "rules/languages.json", LanguageRules.CODEC, LanguageRules.DEFAULT);
            Map<String, Map<String, String>> localized = new HashMap<>();
            for (String code : languages.codes()) {
                localized.put(code, load(manager, "lang/" + code + ".json",
                        Codec.unboundedMap(Codec.STRING, Codec.STRING), Map.of()));
            }
            ThermoRules thermo = load(manager, "rules/thermodynamics.json", ThermoRules.CODEC, ThermoRules.DEFAULT);
            TransformRules transforms = load(manager, "rules/transforms.json", TransformRules.CODEC, TransformRules.DEFAULT);
            return new RulesSnapshot(law, names, tags, Map.copyOf(localized), thermo, transforms);
        }, prepareExecutor);

        CompletableFuture<?> waited = barrier.wait(prepared);
        return waited.thenRunAsync(() -> {
            RulesSnapshot snapshot = prepared.join();
            ElesoraRules.set(snapshot.law(), snapshot.names());
            TagRegistry.set(snapshot.tags());
            LocalizedNames.set(snapshot.localized());
            ThermoHolder.set(snapshot.thermo());
            TransformRegistry.set(snapshot.transforms());
        }, applyExecutor);
    }

    private record RulesSnapshot(PeriodicLaw law, MarkovNames names, TagRules tags,
                                 Map<String, Map<String, String>> localized,
                                 ThermoRules thermo, TransformRules transforms) {
    }

    private static <T> T load(ResourceManager manager, String path, Codec<T> codec, T fallback) {
        ResourceLocation id = ResourceLocation.parse("elesora:" + path);
        try {
            if (manager.getResource(id).isEmpty()) {
                return fallback;
            }
            try (InputStream stream = manager.getResource(id).get().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return codec.parse(JsonOps.INSTANCE, json).result().orElseGet(() -> {
                    Elesora.LOGGER.warn("Failed to parse {}, using defaults", id);
                    return fallback;
                });
            }
        } catch (Exception e) {
            Elesora.LOGGER.warn("Failed to load {}, using defaults: {}", id, e.getMessage());
            return fallback;
        }
    }
}
