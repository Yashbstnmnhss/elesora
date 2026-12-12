package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class MassAudit {
    private static final double DEFAULT_CONSERVED = 0.05;
    private static final double DEFAULT_TOLERANCE = 0.25;

    public record Report(int conserved, int loss, int gain, int unstable, List<String> samples) {
    }

    private static volatile Set<ResourceLocation> unstable = Set.of();

    private MassAudit() {
    }

    public static boolean unstable(ResourceLocation id) {
        return unstable.contains(id);
    }

    public static int unstableCount() {
        return unstable.size();
    }

    public static Report classify() {
        int conserved = 0;
        int loss = 0;
        int gain = 0;
        Set<ResourceLocation> flagged = new LinkedHashSet<>();
        List<String> samples = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<RecipeGraph.Edge>> entry : RecipeGraph.edges().entrySet()) {
            ResourceLocation output = entry.getKey();
            if (BindingSolver.ignored(output)) {
                continue;
            }
            Binding binding = BindingSolver.resolve(output);
            if (binding.opaque()) {
                continue;
            }
            double worst = 0.0;
            for (RecipeGraph.Edge edge : entry.getValue()) {
                double input = 0.0;
                boolean complete = true;
                for (RecipeGraph.Slot slot : edge.slots()) {
                    double sum = 0.0;
                    int seen = 0;
                    for (ResourceLocation candidate : slot.candidates()) {
                        Binding in = BindingSolver.resolve(candidate);
                        if (!in.opaque()) {
                            sum += in.mass();
                            seen++;
                        }
                    }
                    if (seen == 0) {
                        complete = false;
                        break;
                    }
                    input += sum / seen;
                }
                if (!complete || input <= 0.0) {
                    continue;
                }
                double ratio = binding.mass() * Math.max(1, edge.count()) / input;
                if (Math.abs(ratio - 1.0) <= conservedBand(output)) {
                    conserved++;
                } else if (ratio < 1.0) {
                    loss++;
                } else {
                    gain++;
                }
                worst = Math.max(worst, Math.abs(ratio - 1.0));
            }
            if (worst > tolerance(output)) {
                flagged.add(output);
                if (samples.size() < 6) {
                    samples.add(output.getPath() + " ±" + Math.round(worst * 100) + "%");
                }
            }
        }
        unstable = Set.copyOf(flagged);
        return new Report(conserved, loss, gain, flagged.size(), List.copyOf(samples));
    }

    public static void clear() {
        unstable = Set.of();
    }

    public static double conservedBand(ResourceLocation id) {
        return threshold("mass_audit_conserved", id, DEFAULT_CONSERVED);
    }

    public static double tolerance(ResourceLocation id) {
        return threshold("mass_audit_tolerance", id, DEFAULT_TOLERANCE);
    }

    private static double threshold(String key, ResourceLocation id, double fallback) {
        ResourceLocation providerId = ResourceLocation.fromNamespaceAndPath("elesora", "values/" + key);
        if (!NumberProviders.has(providerId)) {
            return fallback;
        }
        double value = NumberProviders.value(providerId, id, "mass_audit");
        return value > 0.0 ? value : fallback;
    }

    public static Set<ResourceLocation> flagged() {
        return Set.copyOf(new HashSet<>(unstable));
    }

    public static java.nio.file.Path write(java.nio.file.Path root) {
        if (unstable.isEmpty() || root == null) {
            return null;
        }
        try {
            java.nio.file.Path dir = root.resolve("elesora");
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Path file = dir.resolve("non_synthesis.json");
            com.google.gson.JsonObject json = new com.google.gson.JsonObject();
            com.google.gson.JsonArray array = new com.google.gson.JsonArray();
            unstable.stream().map(ResourceLocation::toString).sorted().forEach(array::add);
            json.add("non_synthesis", array);
            java.nio.file.Files.writeString(file, new com.google.gson.GsonBuilder()
                    .setPrettyPrinting().create().toJson(json));
            return file;
        } catch (java.io.IOException error) {
            return null;
        }
    }
}
