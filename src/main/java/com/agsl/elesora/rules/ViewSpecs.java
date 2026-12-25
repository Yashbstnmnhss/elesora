package com.agsl.elesora.rules;

import com.agsl.elesora.binding.AtmosphereSpec;
import com.agsl.elesora.binding.BlockProperties;
import com.agsl.elesora.binding.ClassSpec;
import com.agsl.elesora.binding.FieldSpec;
import com.agsl.elesora.binding.MotifSpec;
import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.binding.PotionContentRules;
import com.agsl.elesora.binding.PotionSpec;
import com.agsl.elesora.binding.PrimitiveSpec;
import com.agsl.elesora.binding.ReactionSpec;
import com.agsl.elesora.binding.RecipeJsonHolder;
import com.agsl.elesora.binding.StructureSpec;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.domain.DomainSpec;
import com.agsl.elesora.binding.firework.FireworkRules;
import com.agsl.elesora.binding.isotope.IsotopeRules;
import com.agsl.elesora.binding.medium.MediumSpec;
import com.agsl.elesora.binding.medium.RoleSpec;
import com.agsl.elesora.binding.source.SourceSpec;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerViewSpec;
import com.agsl.elesora.materialize.form.FormCapabilitiesRules;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormKineticsRules;
import com.agsl.elesora.materialize.form.FormPropertiesRules;
import com.agsl.elesora.materialize.gas.engine.GasRules;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.DebugSceneRules;
import com.agsl.elesora.materialize.liquid.ExtractionRules;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.ReservoirRules;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 
 * ViewSpecs
 * 
 * 所有的数据包项目
 */
record ViewSpecs(
        Map<ResourceLocation, BlockProperties> blockProperties,
        List<ReactionSpec> reactions,
        List<RoleSpec> roles,
        List<MediumSpec> media,
        List<ConversionSpec> conversions,
        List<DomainSpec> domains,
        List<TraitRuleSpec> traitRules,
        Map<String, String> palette,
        Map<String, String> assets,
        List<ContainerViewSpec> containerViews,
        List<ContainerContentSpec> containerContents,
        List<PrimitiveSpec> primitiveSpecs,
        List<FieldSpec> fieldSpecs,
        List<StructureSpec> structureSpecs,
        List<ClassSpec> classSpecs,
        List<AbsorbentSpec> absorbents,
        List<MotifSpec> motifs,
        List<SourceSpec> sources,
        List<AtmosphereSpec> atmospheres,
        Set<ResourceLocation> recipeOutputs,
        Set<ResourceLocation> recipeInputs,
        List<RecipeJsonHolder.JsonRecipe> jsonRecipes,
        IsotopeRules isotopes,
        PotionContentRules potionContents,
        List<PotionSpec> potions,
        List<String> solverStages,
        GasRules gas,
        FluidRules fluid,
        ExtractionRules extraction,
        HeatRules heat,
        PorosityRules porosity,
        ReservoirRules reservoir,
        DebugSceneRules debugScene,
        FormPropertiesRules formProperties,
        FormKineticsRules formKinetics,
        FormConversionRules formConversions,
        FormCapabilitiesRules formCapabilities,
        FireworkRules fireworkRules,
        long contentHash) {
}
