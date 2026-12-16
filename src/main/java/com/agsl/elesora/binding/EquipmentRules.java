package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record EquipmentRules(double durabilityBase, double speedBase, double defenseBase,
                             double toughnessBase, double referenceDensity, double tolerance,
                             double trimWeight, String repairBonus,
                             Map<String, Double> densities,
                             Map<String, String> componentRoles,
                             Map<String, Double> roleDurability,
                             Map<String, Double> roleSpeed,
                             Map<String, Constraint> constraints,
                             Map<String, String> views) {
    public record Constraint(double durabilityMin, double durabilityMax, double speedMin, double speedMax,
                             double defenseMin, double defenseMax) {
        public static final Codec<Constraint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("durability_min", -1.0).forGetter(Constraint::durabilityMin),
                Codec.DOUBLE.optionalFieldOf("durability_max", -1.0).forGetter(Constraint::durabilityMax),
                Codec.DOUBLE.optionalFieldOf("speed_min", -1.0).forGetter(Constraint::speedMin),
                Codec.DOUBLE.optionalFieldOf("speed_max", -1.0).forGetter(Constraint::speedMax),
                Codec.DOUBLE.optionalFieldOf("defense_min", -1.0).forGetter(Constraint::defenseMin),
                Codec.DOUBLE.optionalFieldOf("defense_max", -1.0).forGetter(Constraint::defenseMax)
        ).apply(instance, Constraint::new));

        public static final Constraint NONE = new Constraint(-1.0, -1.0, -1.0, -1.0, -1.0, -1.0);

        public boolean min(double value, double bound) {
            return bound < 0.0 || value >= bound;
        }

        public boolean max(double value, double bound) {
            return bound < 0.0 || value <= bound;
        }
    }

    public static final Codec<EquipmentRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("durability_base", 1.0).forGetter(EquipmentRules::durabilityBase),
            Codec.DOUBLE.optionalFieldOf("speed_base", 1.0).forGetter(EquipmentRules::speedBase),
            Codec.DOUBLE.optionalFieldOf("defense_base", 1.0).forGetter(EquipmentRules::defenseBase),
            Codec.DOUBLE.optionalFieldOf("toughness_base", 0.0).forGetter(EquipmentRules::toughnessBase),
            Codec.DOUBLE.optionalFieldOf("reference_density", 1.0).forGetter(EquipmentRules::referenceDensity),
            Codec.DOUBLE.optionalFieldOf("tolerance", 0.25).forGetter(EquipmentRules::tolerance),
            Codec.DOUBLE.optionalFieldOf("trim_weight", 0.0).forGetter(EquipmentRules::trimWeight),
            Codec.STRING.optionalFieldOf("repair_bonus", "elesora:values/repair_bonus")
                    .forGetter(EquipmentRules::repairBonus),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("densities", Map.of())
                    .forGetter(EquipmentRules::densities),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("component_roles", Map.of())
                    .forGetter(EquipmentRules::componentRoles),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("role_durability", Map.of())
                    .forGetter(EquipmentRules::roleDurability),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("role_speed", Map.of())
                    .forGetter(EquipmentRules::roleSpeed),
            Codec.unboundedMap(Codec.STRING, Constraint.CODEC).optionalFieldOf("constraints", Map.of())
                    .forGetter(EquipmentRules::constraints),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("views", Map.of())
                    .forGetter(EquipmentRules::views)
    ).apply(instance, EquipmentRules::new));

    public static final EquipmentRules DEFAULT = new EquipmentRules(1.0, 1.0, 1.0, 0.0, 1.0, 0.25,
            0.0, "elesora:values/repair_bonus", Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

    public double density(String item) {
        return densities.getOrDefault(item, referenceDensity);
    }

    public String view(String concept) {
        return views.getOrDefault(concept, "");
    }

    public Constraint constraint(String id) {
        return constraints.getOrDefault(id, Constraint.NONE);
    }
}
