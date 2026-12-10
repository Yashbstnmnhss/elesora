package com.agsl.elesora.element;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.AnchorSpec;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.ContributionFile;
import com.agsl.elesora.binding.ContributionSpec;
import com.agsl.elesora.binding.Observables;
import com.agsl.elesora.binding.ProjectionSpec;
import com.agsl.elesora.container.AmbientProfile;
import com.agsl.elesora.container.AmbientProfileHolder;
import com.agsl.elesora.container.ContainerRules;
import com.agsl.elesora.container.ContainerRulesHolder;
import com.agsl.elesora.lang.LanguageRules;
import com.agsl.elesora.lang.LocalizedNames;
import com.agsl.elesora.reaction.KineticsHolder;
import com.agsl.elesora.reaction.KineticsRules;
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
            KineticsRules kinetics = load(manager, "rules/kinetics.json", KineticsRules.CODEC, KineticsRules.DEFAULT);
            Observables observables = load(manager, "binding/observables.json", Observables.CODEC, Observables.EMPTY);
            List<ProjectionSpec> projections = loadAll(manager, "binding/projections",
                    json -> ProjectionSpec.CODEC.parse(JsonOps.INSTANCE, json));
            List<AnchorSpec> anchors = loadAll(manager, "binding/anchors", AnchorSpec::decode);
            List<ContributionSpec> contributions = new ArrayList<>();
            for (ContributionFile file : loadAll(manager, "binding/contributions",
                    json -> ContributionFile.CODEC.parse(JsonOps.INSTANCE, json))) {
                contributions.addAll(file.contributions());
            }
            BindingRules binding = new BindingRules(observables, projections, anchors, List.copyOf(contributions),
                    loadItems(manager));
            AmbientProfile ambient = load(manager, "world/ambient.json", AmbientProfile.CODEC, AmbientProfile.EMPTY);
            ContainerRules containers = load(manager, "world/containers.json",
                    ContainerRules.CODEC, ContainerRules.EMPTY);
            return new RulesSnapshot(law, names, tags, Map.copyOf(localized), thermo, kinetics, binding,
                    ambient, containers);
        }, prepareExecutor);

        CompletableFuture<?> waited = barrier.wait(prepared);
        return waited.thenRunAsync(() -> {
            RulesSnapshot snapshot = prepared.join();
            ElesoraRules.set(snapshot.law(), snapshot.names());
            TagRegistry.set(snapshot.tags());
            LocalizedNames.set(snapshot.localized());
            ThermoHolder.set(snapshot.thermo());
            KineticsHolder.set(snapshot.kinetics());
            BindingRulesHolder.set(snapshot.binding());
            AmbientProfileHolder.set(snapshot.ambient());
            ContainerRulesHolder.set(snapshot.containers());
            for (String error : snapshot.containers().validate()) {
                Elesora.LOGGER.warn("container rules: {}", error);
            }
            Elesora.LOGGER.info("binding rules loaded: {} projections, {} anchors, {} contributions, {} observables, {} containers",
                    snapshot.binding().projections().size(),
                    snapshot.binding().anchors().size(),
                    snapshot.binding().contributions().size(),
                    snapshot.binding().observables().weights().size(),
                    snapshot.containers().containers().size());
            for (String error : snapshot.binding().validate()) {
                Elesora.LOGGER.warn("binding rules: {}", error);
            }
        }, applyExecutor);
    }

    private record RulesSnapshot(PeriodicLaw law, MarkovNames names, TagRules tags,
                                 Map<String, Map<String, String>> localized,
                                 ThermoRules thermo, KineticsRules kinetics, BindingRules binding,
                                 AmbientProfile ambient, ContainerRules containers) {
    }

    private static <T> List<T> loadAll(ResourceManager manager, String directory,                                       Function<JsonElement, DataResult<T>> decoder) {
        List<T> result = new ArrayList<>();
        manager.listResourceStacks(directory, id -> id.getPath().endsWith(".json"))
                .forEach((id, stack) -> {
                    if (stack.isEmpty()) {
                        return;
                    }
                    Resource resource = stack.get(stack.size() - 1);
                    try (InputStream stream = resource.open()) {
                        JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                        decoder.apply(json).result().ifPresentOrElse(result::add,
                                () -> Elesora.LOGGER.warn("Failed to parse {}", id));
                    } catch (Exception e) {
                        Elesora.LOGGER.warn("Failed to load {}: {}", id, e.getMessage());
                    }
                });
        return List.copyOf(result);
    }

    private static java.util.Map<ResourceLocation, com.agsl.elesora.binding.ItemBindingSpec> loadItems(
            ResourceManager manager) {
        java.util.Map<ResourceLocation, com.agsl.elesora.binding.ItemBindingSpec> result = new HashMap<>();
        manager.listResourceStacks("binding/items", id -> id.getPath().endsWith(".json"))
                .forEach((file, stack) -> {
                    if (stack.isEmpty()) {
                        return;
                    }
                    ResourceLocation itemId = itemIdOf(file);
                    if (itemId == null) {
                        Elesora.LOGGER.warn("bad item binding path: {}", file);
                        return;
                    }
                    try (InputStream stream = stack.get(stack.size() - 1).open()) {
                        JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                        com.agsl.elesora.binding.ItemBindingSpec.CODEC.parse(JsonOps.INSTANCE, json)
                                .result()
                                .ifPresentOrElse(spec -> result.put(itemId, spec),
                                        () -> Elesora.LOGGER.warn("Failed to parse {}", file));
                    } catch (Exception e) {
                        Elesora.LOGGER.warn("Failed to load {}: {}", file, e.getMessage());
                    }
                });
        return java.util.Map.copyOf(result);
    }

    private static ResourceLocation itemIdOf(ResourceLocation file) {
        String path = file.getPath();
        String prefix = "binding/items/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        int slash = tail.indexOf('/');
        if (slash <= 0 || slash == tail.length() - 1) {
            return null;
        }
        return ResourceLocation.tryParse(tail.substring(0, slash) + ":" + tail.substring(slash + 1));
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
