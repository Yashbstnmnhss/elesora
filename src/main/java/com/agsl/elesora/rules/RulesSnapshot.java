package com.agsl.elesora.rules;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.AxisMap;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.ContinuityRules;
import com.agsl.elesora.binding.EnchantRules;
import com.agsl.elesora.binding.EquipmentRules;
import com.agsl.elesora.binding.EquipmentSpec;
import com.agsl.elesora.binding.GeoEnvironmentSpec;
import com.agsl.elesora.binding.MaterialClasses;
import com.agsl.elesora.binding.MassRules;
import com.agsl.elesora.binding.MineralRules;
import com.agsl.elesora.binding.NicheSpec;
import com.agsl.elesora.binding.NumberProvider;
import com.agsl.elesora.binding.ObjectRules;
import com.agsl.elesora.binding.PropertyRules;
import com.agsl.elesora.binding.StorageSpec;
import com.agsl.elesora.binding.VolumeRules;
import com.agsl.elesora.binding.biology.EnvironmentSpec;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.container.AmbientProfile;
import com.agsl.elesora.container.ContainerRules;
import com.agsl.elesora.presentation.lang.NamingRules;
import com.agsl.elesora.reaction.KineticsRules;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.TagRules;
import com.agsl.elesora.thermo.ThermoRules;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

record RulesSnapshot(PeriodicLaw law, MarkovNames names, TagRules tags,
                     Map<String, Map<String, String>> localized,
                     ThermoRules thermo, KineticsRules kinetics, BindingRules binding,
                     AmbientProfile ambient, ContainerRules containers,
                     MassRules mass, PropertyRules properties,
                     BiologyRules biology, ObjectRules objects,
                     ContinuityRules continuity, AxisMap axes, List<NicheSpec> niches,
                     VolumeRules volumes, MineralRules minerals,
                     Set<ResourceLocation> lootItems,
                     Set<ResourceLocation> entityDrops,
                     Map<ResourceLocation, NumberProvider> values,
                     Map<ResourceLocation, NumberProvider> counts,
                     Map<ResourceLocation, JsonElement> predicates,
                     MaterialClasses materialClasses,
                     FormRules forms,
                     List<AlloySpec> alloys,
                     List<StorageSpec> storage,
                     List<GeoEnvironmentSpec> geoEnvironments,
                     EquipmentRules equipmentRules,
                     Map<ResourceLocation, EquipmentSpec> equipment,
                     ViewSpecs views,
                     List<OrganSpec> organs,
                     List<EnvironmentSpec> environments,
                     EnchantRules enchantRules,
                     NamingRules namingRules,
                     boolean biomassGenerated,
                     Map<ResourceLocation, Set<ResourceLocation>> entitySources) {
}
