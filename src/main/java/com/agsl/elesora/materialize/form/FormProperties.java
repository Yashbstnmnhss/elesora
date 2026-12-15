package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.binding.form.PropertyPredicate;
import com.agsl.elesora.container.InsulationModel;
import com.agsl.elesora.container.PhaseEnvelope;
import com.agsl.elesora.container.PhaseEnvelopeHolder;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.GraphDescriptors;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.PropertyCalculator;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public record FormProperties(
        ResourceLocation form,
        Phase phase,
        boolean envelopeSolid,
        double hardness,
        double blastResistance,
        int light,
        double friction,
        double soundVolume,
        double soundPitch,
        double thermalConductivity,
        double solidThermalConductivity,
        double heatCapacity,
        double conductivity,
        double flammability,
        double porosity,
        double energy,
        double stability,
        boolean formValid
) {
    public static final FormProperties NEUTRAL = new FormProperties(
            null, Phase.SOLID, true, 1.0, 1.0, 0, 0.6, 0.8, 0.7, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, true);

    public static FormProperties neutral(ResourceLocation form) {
        return new FormProperties(form, NEUTRAL.phase(), NEUTRAL.envelopeSolid(), NEUTRAL.hardness(),
                NEUTRAL.blastResistance(), NEUTRAL.light(), NEUTRAL.friction(), NEUTRAL.soundVolume(),
                NEUTRAL.soundPitch(), NEUTRAL.thermalConductivity(), NEUTRAL.solidThermalConductivity(),
                NEUTRAL.heatCapacity(), NEUTRAL.conductivity(), NEUTRAL.flammability(), NEUTRAL.porosity(),
                NEUTRAL.energy(), NEUTRAL.stability(), true);
    }

    public static FormProperties of(ResourceLocation form, CompositionData material) {
        return of(form, material, StructureKind.AMORPHOUS);
    }

    public static FormProperties of(ResourceLocation form, CompositionData material,
                                    StructureKind structure) {
        ElementTable table = ElementTableHolder.get();
        if (form == null || material == null || material.empty() || table == null || table.elements().isEmpty()) {
            return neutral(form);
        }
        return of(form, material, table, FormPropertiesRules.Holder.get(), structure);
    }

    public static FormProperties of(ResourceLocation form, CompositionData material,
                                    ElementTable table, FormPropertiesRules rules) {
        return of(form, material, table, rules, StructureKind.AMORPHOUS);
    }

    public static FormProperties of(ResourceLocation form, CompositionData material,
                                    ElementTable table, FormPropertiesRules rules,
                                    StructureKind structure) {
        if (form == null || material == null || material.empty() || table == null || table.elements().isEmpty()) {
            return neutral(form);
        }
        FormPropertiesRules.Profile profile = rules.profile(form.getPath());
        FormPropertiesRules.Base base = rules.base();
        Compound compound = CompoundGenerator.create(table, material.counts());
        CompoundMetrics metrics = CompoundMetrics.of(table, material.counts());
        var thermo = ThermoHolder.get();
        Phase phase = PhaseResolver.resolve(compound, thermo.standardTemperature(),
                thermo.standardPressure(), thermo);
        PhaseEnvelope envelope = PhaseEnvelopeHolder.get();
        boolean envelopeSolid = PhaseResolver.resolve(compound, envelope.minTemperature(),
                thermo.standardPressure(), thermo) == Phase.SOLID
                && PhaseResolver.resolve(compound, envelope.maxTemperature(),
                thermo.standardPressure(), thermo) == Phase.SOLID;
        Map<String, Double> properties = PropertyCalculator.all(compound, table, Phase.SOLID, thermo);
        double porosity = porosity(compound, structure == null ? StructureKind.AMORPHOUS : structure);
        double hardnessProp = properties.getOrDefault("hardness", 0.0);
        double strength = properties.getOrDefault("strength", 0.0);
        double lightProp = properties.getOrDefault("light", 0.0);
        double conductivityProp = properties.getOrDefault("conductivity", 0.0);
        double volatility = properties.getOrDefault("volatility", 0.0);
        double stability = properties.getOrDefault("stability", 0.0);
        double energy = compound.energy();
        double hardness = clamp(
                (hardnessProp * base.get("hardness_scale") + strength * base.get("hardness_strength_weight"))
                        * profile.hardness()
                        * (1.0 - porosity * base.get("porosity_hardness_reduction")),
                base.get("hardness_min"), base.get("hardness_max"));
        double blast = clamp(
                (strength * base.get("blast_strength_scale") + hardnessProp * base.get("blast_hardness_scale"))
                        * profile.blast()
                        * (1.0 - porosity * base.get("porosity_blast_reduction")),
                base.get("blast_min"), base.get("blast_max"));
        int light = (int) Math.round(clamp(
                lightProp * base.get("light_scale") * profile.light(), 0.0, base.intValue("light_max")));
        double friction = clamp(
                (base.get("friction_base") + metrics.cohesion() * base.get("friction_cohesion")
                        - porosity * base.get("friction_porosity")) * profile.friction(),
                base.get("friction_min"), base.get("friction_max"));
        double soundVolume = clamp(
                (base.get("sound_volume_base") + hardnessProp * base.get("sound_volume_hardness")
                        - porosity * base.get("sound_volume_porosity")) * profile.soundVolume(),
                base.get("sound_volume_min"), base.get("sound_volume_max"));
        double soundPitch = clamp(
                (base.get("sound_pitch_base") + metrics.cohesion() * base.get("sound_pitch_cohesion")
                        - metrics.mass() * base.get("sound_pitch_mass")) * profile.soundPitch(),
                base.get("sound_pitch_min"), base.get("sound_pitch_max"));
        double solidThermal = clamp(
                ((conductivityProp + energy * base.get("thermal_energy")) * base.get("thermal_scale")
                        * profile.thermalConductivity()),
                base.get("thermal_min"), base.get("thermal_max"));
        double thermal = clamp(
                InsulationModel.porosityConductivity(solidThermal, porosity),
                base.get("thermal_min"), base.get("thermal_max"));
        double heatCapacity = HeatCapacity.of(table, material.counts(), "solid") * profile.heatCapacity();
        double conductivity = clamp(
                (conductivityProp + energy * base.get("conductivity_energy")) * profile.conductivity(),
                base.get("conductivity_min"), base.get("conductivity_max"));
        double flammability = clamp(
                (energy * base.get("flammability_energy")
                        + volatility * base.get("flammability_volatility")
                        - stability * base.get("flammability_stability")) * profile.flammability(),
                base.get("flammability_min"), base.get("flammability_max"));
        boolean valid = envelopeSolid
                && metrics.cohesion() >= profile.minCohesion()
                && stability >= profile.minStability()
                && porosity <= profile.maxPorosity()
                && metrics.polarity() <= profile.maxPolarity()
                && conductivity <= profile.maxConductivity()
                && hardness <= profile.maxHardness();
        FormRules.Rule rule = FormRulesHolder.get().byId(form);
        if (valid && rule != null && rule.requires() != null) {
            Map<String, Double> requirements = new TreeMap<>();
            requirements.put("cohesion", metrics.cohesion());
            requirements.put("polarity", metrics.polarity());
            requirements.put("stability", stability);
            requirements.put("porosity", porosity);
            requirements.put("conductivity", conductivity);
            requirements.put("hardness", hardness);
            requirements.put("blast_resistance", blast);
            requirements.put("energy", energy);
            requirements.put("thermal_conductivity", thermal);
            requirements.put("solid_thermal_conductivity", solidThermal);
            requirements.put("heat_capacity", heatCapacity);
            requirements.put("light", (double) light);
            requirements.put("friction", friction);
            requirements.put("sound_volume", soundVolume);
            requirements.put("sound_pitch", soundPitch);
            requirements.put("flammability", flammability);
            valid = PropertyPredicate.test(rule.requires(), requirements);
        }
        return new FormProperties(form, phase, envelopeSolid, hardness, blast, light, friction,
                soundVolume, soundPitch, thermal, solidThermal, heatCapacity, conductivity,
                flammability, porosity, energy, stability, valid);
    }

    private static double porosity(Compound compound, StructureKind structure) {
        MoleculeGraph graph = compound.graph();
        int atoms = Math.max(1, graph.size());
        GraphDescriptors descriptors = GraphDescriptors.of(graph, Collections.nCopies(atoms, 1.0));
        PorosityRules rules = PorosityRules.Holder.get();
        double ring = descriptors.ringCount() / (double) atoms;
        double branch = descriptors.branchAtoms() / (double) atoms;
        double packing = clamp(descriptors.crowding(), 0.0, 1.0);
        double base = rules.base().getOrDefault(structure.name(),
                rules.base().getOrDefault(StructureKind.AMORPHOUS.name(), 0.0));
        double phi = base + rules.ring() * ring - rules.branch() * branch - rules.packing() * packing;
        return clamp(phi, rules.min(), rules.max());
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
