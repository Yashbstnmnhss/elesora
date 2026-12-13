package com.agsl.elesora.binding.view;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;

public record ContainerContentSpec(ResourceLocation id, Map<String, Double> profile, Phase phase) {
    public static final ResourceLocation DEFAULT = ResourceLocation.parse("elesora:content/default");

    public static DataResult<ContainerContentSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            Map<String, Double> profile = new LinkedHashMap<>();
            if (object.has("profile") && object.get("profile").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry
                        : object.getAsJsonObject("profile").entrySet()) {
                    profile.put(entry.getKey(), entry.getValue().getAsDouble());
                }
            }
            Phase phase = object.has("phase")
                    ? Phase.valueOf(object.get("phase").getAsString().toUpperCase(Locale.ROOT))
                    : null;
            return DataResult.success(new ContainerContentSpec(id, Map.copyOf(profile), phase));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad container content: " + error.getMessage());
        }
    }

    public static Optional<List<ElementCount>> composition(ElementTable table, String content) {
        ContainerContentSpec spec = Holder.get(ResourceLocation.parse("elesora:content/" + content));
        if (spec == null) {
            spec = Holder.get(DEFAULT);
        }
        if (spec == null) {
            Holder.missing(content);
            return Optional.empty();
        }
        return CompositionSolver.solve(table, spec.id().toString(), spec.profile(), spec.phase());
    }

    public static final class Holder {
        private static volatile Map<ResourceLocation, ContainerContentSpec> specs = Map.of();
        private static final Set<String> missing = ConcurrentHashMap.newKeySet();

        private Holder() {
        }

        public static void set(List<ContainerContentSpec> value) {
            Map<ResourceLocation, ContainerContentSpec> map = new LinkedHashMap<>();
            if (value != null) {
                for (ContainerContentSpec spec : value) {
                    map.put(spec.id(), spec);
                }
            }
            specs = Map.copyOf(map);
        }

        public static ContainerContentSpec get(ResourceLocation id) {
            return specs.get(id);
        }

        public static int size() {
            return specs.size();
        }

        static void missing(String content) {
            missing.add(content);
        }

        public static Set<String> missingNames() {
            return Set.copyOf(missing);
        }
    }
}
