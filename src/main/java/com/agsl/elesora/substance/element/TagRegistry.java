package com.agsl.elesora.substance.element;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.util.RandomSource;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;

public final class TagRegistry {
    private static TagRules rules = TagRules.DEFAULT;

    private TagRegistry() {
    }

    public static void set(TagRules newRules) {
        rules = newRules;
    }

    public static TagRules get() {
        return rules;
    }

    public static List<String> sampleTags(long seed, int index, int group, PeriodicLaw law) {
        boolean weighted = RandomSource.create(salted(seed, "tag_mode:" + index)).nextDouble() < law.tagMatchChance();
        Map<String, Integer> weights = new LinkedHashMap<>();
        for (TagDefinition definition : rules.tags()) {
            int weight = 1;
            if (weighted && group - 1 < definition.groupWeights().size()) {
                weight = Math.max(1, definition.groupWeights().get(group - 1));
            }
            weights.put(definition.id(), weight);
        }

        List<String> tags = new ArrayList<>();
        String primary = pick(weights, RandomSource.create(salted(seed, "tag_primary:" + index)));
        if (primary != null) {
            tags.add(primary);
            weights.remove(primary);
        }
        if (RandomSource.create(salted(seed, "tag_secondary:" + index)).nextDouble() < law.minorTagChance()) {
            String secondary = pick(weights, RandomSource.create(salted(seed, "tag_second:" + index)));
            if (secondary != null) {
                tags.add(secondary);
            }
        }
        return List.copyOf(tags);
    }

    public static Map<String, Double> resolveEffects(Collection<String> tags) {
        Set<String> present = new HashSet<>(tags);
        Map<String, TagDefinition> byId = new HashMap<>();
        for (TagDefinition definition : rules.tags()) {
            byId.put(definition.id(), definition);
        }

        Map<String, Double> result = new TreeMap<>();
        Set<String> active = new LinkedHashSet<>();
        for (String id : present) {
            TagDefinition definition = byId.get(id);
            if (definition == null || suppressed(definition, present)) {
                continue;
            }
            active.add(id);
            for (Map.Entry<String, Double> effect : definition.effects().entrySet()) {
                result.merge(effect.getKey(), effect.getValue(), Double::sum);
            }
        }
        for (String id : active) {
            TagDefinition definition = byId.get(id);
            if (definition == null) {
                continue;
            }
            for (Map.Entry<String, Map<String, Double>> synergy : definition.synergies().entrySet()) {
                String[] parts = synergy.getKey().split("\\+");
                if (parts.length != 2 || !present.contains(parts[0]) || !present.contains(parts[1])) {
                    continue;
                }
                for (Map.Entry<String, Double> effect : synergy.getValue().entrySet()) {
                    result.merge(effect.getKey(), effect.getValue(), Double::sum);
                }
            }
        }
        return result;
    }

    public static List<String> compoundTags(ElementTable table, Compound compound) {
        Set<String> tags = new LinkedHashSet<>();
        for (ElementCount entry : compound.composition()) {
            tags.addAll(table.at(entry.elementIndex()).tags());
        }
        return List.copyOf(tags);
    }

    private static boolean suppressed(TagDefinition definition, Set<String> present) {
        for (String antagonist : definition.antagonists()) {
            if (present.contains(antagonist)) {
                return true;
            }
        }
        return false;
    }

    private static String pick(Map<String, Integer> weights, RandomSource random) {
        int total = 0;
        for (int weight : weights.values()) {
            total += weight;
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            roll -= entry.getValue();
            if (roll < 0) {
                return entry.getKey();
            }
        }
        return weights.keySet().iterator().next();
    }

    private static long salted(long seed, String key) {
        return seed ^ Long.rotateLeft(key.hashCode() * 0x9E3779B9L, 21);
    }
}
