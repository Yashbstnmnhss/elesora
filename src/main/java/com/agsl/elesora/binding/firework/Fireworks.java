package com.agsl.elesora.binding.firework;

import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class Fireworks {
    private static final int DEFAULT_RAYS = 8;
    private static final long FNV_OFFSET = 0xCBF29CE484222325L;
    private static final long FNV_PRIME = 0x100000001B3L;

    private Fireworks() {
    }

    public static long seedOf(List<ElementCount> composition) {
        List<ElementCount> sorted = new ArrayList<>(composition);
        sorted.sort(Comparator.comparingInt(ElementCount::elementIndex)
                .thenComparingInt(ElementCount::variantId)
                .thenComparingInt(ElementCount::count));
        StringBuilder builder = new StringBuilder();
        for (ElementCount count : sorted) {
            builder.append(count.elementIndex()).append(':')
                    .append(count.variantId()).append(':')
                    .append(count.count()).append(';');
        }
        long hash = FNV_OFFSET;
        for (int i = 0; i < builder.length(); i++) {
            hash ^= builder.charAt(i);
            hash *= FNV_PRIME;
        }
        return hash;
    }

    public static FireworkSnapshot compute(FireworkInput input, FireworkRules rules,
                                           FireworkBudget budget) {
        long seed = seedOf(input.composition());
        FireworkSnapshot.Params params = paramsOf(input, budget);
        int layerCount = (int) Math.round(Math.max(1.0,
                (input.parts().size() + input.gunpowderParts()) / 2.0));
        layerCount = clamp(layerCount, 1, budget.maxLayers());
        Map<String, Double> values = valuesOf(params, layerCount);
        FireworkRules.Shape shape = selectShape(params, layerCount, rules);
        int layers = resolve(shape.layers(), values, layerCount, 1, budget.maxLayers());
        int rays = resolve(shape.rays(), values, DEFAULT_RAYS, 1, budget.rayLayerBudget());
        while (rays * layers > budget.rayLayerBudget() && rays > 1) {
            rays--;
        }
        while (rays * layers > budget.rayLayerBudget() && layers > 1) {
            layers--;
        }
        int flight = clamp((int) Math.round(input.flightPerGunpowder() * input.gunpowderParts()), 1, 3);
        boolean trail = hasTag(input.tags(), rules.trailTags());
        boolean twinkle = hasTag(input.tags(), rules.twinkleTags());
        List<Integer> tint = distinctTint(input.tint(), budget.maxColors());
        return new FireworkSnapshot(input.id(), shape.generator(), params, seed, rays, layers,
                params.colors(), flight, trail, twinkle, tint);
    }

    public static FireworkSnapshot.Params paramsOf(FireworkInput input, FireworkBudget budget) {
        int atoms = 0;
        for (ElementCount count : input.composition()) {
            atoms += Math.max(0, count.count());
        }
        int colors = distinctTint(input.tint(), budget.maxColors()).size();
        if (colors == 0) {
            colors = Math.min(budget.maxColors(), new LinkedHashSet<>(input.dyeParts()).size());
        }
        if (atoms <= 0) {
            return new FireworkSnapshot.Params(0.5, 0.5, 0.5, colors);
        }
        Set<Integer> kinds = new TreeSet<>();
        double valence = 0.0;
        double energy = 0.0;
        double cohesion = 0.0;
        for (ElementCount count : input.composition()) {
            kinds.add(count.elementIndex());
            ElementProfile profile = input.profiles().getOrDefault(count.elementIndex(),
                    ElementProfile.DEFAULT);
            int atomsOf = Math.max(0, count.count());
            valence += profile.valence() * atomsOf;
            energy += profile.energy() * atomsOf;
            cohesion += profile.cohesion() * atomsOf;
        }
        double kindRatio = Math.min(1.0, kinds.size() / 3.0);
        double valenceRatio = clamp01(valence / atoms / 8.0);
        double symmetry = clamp01(0.6 * kindRatio + 0.4 * valenceRatio);
        return new FireworkSnapshot.Params(symmetry, clamp01(energy / atoms),
                clamp01(cohesion / atoms), colors);
    }

    public static FireworkRules.Shape selectShape(FireworkSnapshot.Params params, int layerCount,
                                                  FireworkRules rules) {
        Map<String, Double> values = valuesOf(params, layerCount);
        for (FireworkRules.Shape shape : rules.shapes()) {
            boolean matches = true;
            for (Map.Entry<String, FireworkSpec.Range> entry : shape.when().entrySet()) {
                Double value = values.get(entry.getKey());
                if (value == null || !entry.getValue().contains(value)) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return shape;
            }
        }
        for (FireworkRules.Shape shape : rules.shapes()) {
            if (!shape.preset() && "burst".equals(shape.generator())) {
                return shape;
            }
        }
        if (!rules.shapes().isEmpty()) {
            return rules.shapes().getFirst();
        }
        return new FireworkRules.Shape(ResourceLocation.parse("elesora:burst"), "burst", false,
                Map.of(), FireworkSpec.Mapping.EMPTY, FireworkSpec.Mapping.EMPTY);
    }

    public static boolean hasTag(Set<ResourceLocation> tags, List<String> tagIds) {
        for (String tagId : tagIds) {
            ResourceLocation id = parseTag(tagId);
            if (id != null && tags.contains(id)) {
                return true;
            }
        }
        return false;
    }

    public static List<ResourceLocation> partsInTag(List<ResourceLocation> parts,
                                                    Set<ResourceLocation> tagMembers) {
        List<ResourceLocation> result = new ArrayList<>();
        for (ResourceLocation part : parts) {
            if (tagMembers.contains(part)) {
                result.add(part);
            }
        }
        return List.copyOf(result);
    }

    public static ResourceLocation parseTag(String tagId) {
        if (tagId == null || tagId.isEmpty()) {
            return null;
        }
        return ResourceLocation.tryParse(tagId.startsWith("#") ? tagId.substring(1) : tagId);
    }

    private static Map<String, Double> valuesOf(FireworkSnapshot.Params params, int layerCount) {
        Map<String, Double> values = new TreeMap<>();
        values.put("symmetry", params.symmetry());
        values.put("energy", params.energy());
        values.put("cohesion", params.cohesion());
        values.put("colors", (double) params.colors());
        values.put("layer_count", (double) layerCount);
        return Map.copyOf(values);
    }

    private static int resolve(FireworkSpec.Mapping mapping, Map<String, Double> values,
                               int fallback, int min, int max) {
        if (mapping.from().isEmpty()) {
            return clamp(fallback, min, max);
        }
        Double value = values.get(mapping.from());
        double source = value == null ? fallback : value;
        return clamp((int) Math.round(source * mapping.scale()), Math.max(min, mapping.min()),
                Math.min(max, mapping.max()));
    }

    private static List<Integer> distinctTint(List<Integer> tint, int cap) {
        Set<Integer> colors = new LinkedHashSet<>();
        for (Integer color : tint) {
            if (color != null && color >= 0 && colors.size() < cap) {
                colors.add(color);
            }
        }
        return List.copyOf(colors);
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }
}
