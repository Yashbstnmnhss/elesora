package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class EquipmentDerivation {
    public record Stats(double durability, double speed, double defense, double toughness) {
    }

    private EquipmentDerivation() {
    }

    public static double massFactor(Bundle bundle, EquipmentRules rules) {
        double total = 0.0;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            total += entry.getValue() * (id == null ? rules.referenceDensity()
                    : rules.density(id.toString()));
        }
        return total;
    }

    private static double weight(Bundle bundle, EquipmentRules rules, Map<String, Double> weights) {
        double total = 0.0;
        for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            String role = id == null ? "" : rules.componentRoles().getOrDefault(id.toString(), "");
            total += entry.getValue() * weights.getOrDefault(role, 0.0);
        }
        return total;
    }

    public static Bundle compositionBundle(EquipmentSpec spec, Bundle base, EquipmentRules rules) {
        Bundle result = base;
        for (ResourceLocation trim : spec.trimMaterials()) {
            result = result.scaled(trim.toString(), rules.trimWeight());
        }
        return result;
    }

    public static Stats derive(Bundle bundle, EquipmentRules rules) {
        double factor = massFactor(bundle, rules);
        double durabilityWeight = weight(bundle, rules, rules.roleDurability());
        double speedWeight = weight(bundle, rules, rules.roleSpeed());
        return new Stats(round(rules.durabilityBase() * factor * durabilityWeight),
                round(rules.speedBase() * speedWeight),
                round(rules.defenseBase() * factor),
                round(rules.toughnessBase() * factor));
    }

    public static List<String> audit(EquipmentSpec spec, Bundle composition, EquipmentRules rules) {
        Stats derived = derive(composition, rules);
        List<String> deviations = new ArrayList<>();
        if (EquipmentSpec.TIER.equals(spec.kind())) {
            compare(deviations, "durability", derived.durability(), spec.durability(), rules.tolerance());
            compare(deviations, "speed", derived.speed(), spec.speed(), rules.tolerance());
        } else {
            compare(deviations, "defense", derived.defense(), spec.totalDefense(), rules.tolerance());
            compare(deviations, "toughness", derived.toughness(), spec.toughness(), rules.tolerance());
        }
        EquipmentRules.Constraint constraint = rules.constraint(spec.id().toString());
        if (!constraint.min(derived.durability(), constraint.durabilityMin())
                || !constraint.max(derived.durability(), constraint.durabilityMax())) {
            deviations.add("durability outside hard constraint");
        }
        if (!constraint.min(derived.speed(), constraint.speedMin())
                || !constraint.max(derived.speed(), constraint.speedMax())) {
            deviations.add("speed outside hard constraint");
        }
        if (!constraint.min(derived.defense(), constraint.defenseMin())
                || !constraint.max(derived.defense(), constraint.defenseMax())) {
            deviations.add("defense outside hard constraint");
        }
        return List.copyOf(deviations);
    }

    private static void compare(List<String> deviations, String field, double derived, double vanilla,
                                double tolerance) {
        double scale = Math.max(1.0, Math.abs(vanilla));
        if (Math.abs(derived - vanilla) / scale > tolerance) {
            deviations.add(field + " derived=" + derived + " vanilla=" + vanilla);
        }
    }

    public static double repairBonus(EquipmentSpec spec, EquipmentRules rules) {
        ResourceLocation provider = ResourceLocation.tryParse(rules.repairBonus());
        return provider == null ? 0.0 : NumberProviders.value(provider, spec.id(), "repair_bonus");
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
