package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.ProfileHolder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class AssemblyView {
    public record Part(String role, String substance, double fraction, String formula) {
    }

    private AssemblyView() {
    }

    public static List<Part> parts(ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return List.of();
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        Bundle bundle = BundleHolder.bundleOf(id);
        if (bundle == null || bundle.fractions().isEmpty()) {
            return List.of();
        }
        List<Part> parts = new ArrayList<>();
        boolean tool = item.getDefaultInstance().has(
                DataComponents.TOOL)
                || item.getDefaultInstance().getMaxDamage() > 0;
        if (bundle.fractions().size() == 1) {
            parts.add(new Part(tool ? "head" : "bulk", bundle.dominant(), 1.0,
                    BindingSolver.substanceFormula(bundle.dominant())));
            return List.copyOf(parts);
        }
        if (!tool) {
            parts.add(new Part("mixture", bundle.dominant(), 1.0,
                    BindingSolver.substanceFormula(bundle.dominant())));
            return List.copyOf(parts);
        }
        List<Map.Entry<String, Double>> entries = new ArrayList<>(bundle.fractions().entrySet());
        entries.sort((left, right) -> Double.compare(right.getValue(), left.getValue()));
        double bestCohesion = -Double.MAX_VALUE;
        double worstCohesion = Double.MAX_VALUE;
        String head = entries.get(0).getKey();
        String handle = entries.get(entries.size() - 1).getKey();
        for (Map.Entry<String, Double> entry : entries) {
            double cohesion = meanCohesion(entry.getKey());
            if (cohesion > bestCohesion) {
                bestCohesion = cohesion;
                head = entry.getKey();
            }
            if (cohesion < worstCohesion) {
                worstCohesion = cohesion;
                handle = entry.getKey();
            }
        }
        for (Map.Entry<String, Double> entry : entries) {
            String role = entry.getKey().equals(head) ? "head"
                    : entry.getKey().equals(handle) ? "handle" : "part";
            if ("part".equals(role)) {
                continue;
            }
            parts.add(new Part(role, entry.getKey(), entry.getValue(),
                    BindingSolver.substanceFormula(entry.getKey())));
        }
        return List.copyOf(parts);
    }

    public static String stoichiometry(ResourceLocation id) {
        return stoichiometry(id, part -> BindingSolver.resolve(part).formula());
    }

    public static String stoichiometry(ResourceLocation id, java.util.function.Function<ResourceLocation, String> formulaOf) {
        List<ResourceLocation> slots = PartLedger.slotsOf(id);
        if (slots.size() < 2) {
            return "";
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ResourceLocation part : slots) {
            String formula = formulaOf.apply(part);
            if (!formula.isEmpty()) {
                counts.merge(formula, 1, Integer::sum);
            }
        }
        if (counts.size() < 2) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (builder.length() > 0) {
                builder.append('·');
            }
            if (entry.getValue() > 1) {
                builder.append(entry.getValue());
            }
            builder.append(entry.getKey());
        }
        return builder.toString();
    }

    public static Map<String, Integer> roles(ResourceLocation id) {        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Part part : parts(id)) {
            counts.merge(part.role(), 1, Integer::sum);
        }
        return counts;
    }

    private static double meanCohesion(String substance) {
        Map<String, Double> profile = ProfileHolder.profileOf(substance);
        if (profile.containsKey("cohesion")) {
            return profile.get("cohesion");
        }
        for (var projection : BindingRulesHolder.get().projections()) {
            if (projection.id().equals(substance) && projection.profile().containsKey("cohesion")) {
                return projection.profile().get("cohesion");
            }
        }
        return 0.0;
    }
}
