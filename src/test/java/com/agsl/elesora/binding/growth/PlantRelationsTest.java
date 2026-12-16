package com.agsl.elesora.binding.growth;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.NumberProvider;
import com.agsl.elesora.binding.NumberProviders;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlantRelationsTest {
    private static final ResourceLocation YIELD = ResourceLocation.parse("elesora:values/growth_yield_wheat");
    private static final double DELTA = 1.0e-9;

    private static final String GROWTH_JSON = """
            {
              "id": "elesora:grow_wheat",
              "from": ["minecraft:wheat_seeds"],
              "to": ["minecraft:wheat"],
              "method": "soil",
              "kind": "growth",
              "growth": {
                "soil": ["minecraft:dirt"],
                "medium": ["elesora:air", "elesora:water", "elesora:nutrient"],
                "byproduct": ["minecraft:wheat_seeds"],
                "yield": "elesora:values/growth_yield_wheat"
              }
            }
            """;

    private static final String CATALYST_JSON = """
            {
              "id": "elesora:grow_tall",
              "from": ["minecraft:short_grass"],
              "to": ["minecraft:tall_grass"],
              "method": "bone_meal",
              "kind": "growth",
              "growth": { "catalyst": true, "consumed": true }
            }
            """;

    private static final String COMPOST_JSON = """
            {
              "id": "elesora:compost_bone_meal",
              "from": ["#elesora:compostable"],
              "to": ["minecraft:bone_meal"],
              "method": "decompose",
              "kind": "decompose",
              "growth": {
                "medium": ["elesora:mineral"],
                "layers": 7,
                "yield": "elesora:values/compost_layer_chance"
              }
            }
            """;

    @AfterEach
    void clear() {
        NumberProviders.clear();
        BiologyRulesHolder.set(BiologyRules.DEFAULT);
    }

    @Test
    void growthMediumIsAnInputSoSupportAndCountsConserve() {
        ResourceLocation seeds = ResourceLocation.parse("minecraft:wheat_seeds");
        ResourceLocation dirt = ResourceLocation.parse("minecraft:dirt");
        ResourceLocation water = ResourceLocation.parse("elesora:water");
        ResourceLocation nutrient = ResourceLocation.parse("elesora:nutrient");
        ResourceLocation air = ResourceLocation.parse("elesora:air");
        ResourceLocation wheat = ResourceLocation.parse("minecraft:wheat");
        NumberProviders.set(Map.of(YIELD, NumberProvider.of(JsonParser.parseString("1.0"))), Map.of());
        PlantRelations.CompositionSource source = source(Map.of(
                seeds, List.of(ElementCount.of(0, 1)),
                dirt, List.of(ElementCount.of(1, 1)),
                air, List.of(),
                water, List.of(ElementCount.of(2, 2)),
                nutrient, List.of(ElementCount.of(3, 2)),
                wheat, List.of(ElementCount.of(0, 1), ElementCount.of(1, 1),
                        ElementCount.of(2, 2), ElementCount.of(3, 2))));

        PlantRelations.GrowthResult result = PlantRelations.evaluateGrowth(decode(GROWTH_JSON), source);

        assertTrue(result.supported());
        assertTrue(result.conserved());
        assertTrue(result.missing().isEmpty());
        assertEquals(2.0, result.available().get(2), DELTA);
        assertEquals(2.0, result.available().get(3), DELTA);
    }

    @Test
    void growthWithoutMediumCannotSourceAtomsOnlyMediumProvides() {
        ResourceLocation seeds = ResourceLocation.parse("minecraft:wheat_seeds");
        ResourceLocation dirt = ResourceLocation.parse("minecraft:dirt");
        ResourceLocation wheat = ResourceLocation.parse("minecraft:wheat");
        NumberProviders.set(Map.of(YIELD, NumberProvider.of(JsonParser.parseString("1.0"))), Map.of());
        PlantRelations.CompositionSource source = source(Map.of(
                seeds, List.of(ElementCount.of(0, 1)),
                dirt, List.of(ElementCount.of(1, 1)),
                wheat, List.of(ElementCount.of(0, 1), ElementCount.of(1, 1),
                        ElementCount.of(2, 2), ElementCount.of(3, 2))));
        ConversionSpec spec = decode("""
                {
                  "id": "elesora:grow_wheat_no_medium",
                  "from": ["minecraft:wheat_seeds"],
                  "to": ["minecraft:wheat"],
                  "method": "soil",
                  "kind": "growth",
                  "growth": { "soil": ["minecraft:dirt"], "yield": "elesora:values/growth_yield_wheat" }
                }
                """);

        PlantRelations.GrowthResult result = PlantRelations.evaluateGrowth(spec, source);

        assertFalse(result.supported());
        assertFalse(result.conserved());
        assertEquals(List.of(2, 3), result.missing());
    }

    @Test
    void growthYieldProviderLimitsMediumSupply() {
        ResourceLocation seeds = ResourceLocation.parse("minecraft:wheat_seeds");
        ResourceLocation dirt = ResourceLocation.parse("minecraft:dirt");
        ResourceLocation water = ResourceLocation.parse("elesora:water");
        ResourceLocation nutrient = ResourceLocation.parse("elesora:nutrient");
        ResourceLocation air = ResourceLocation.parse("elesora:air");
        ResourceLocation wheat = ResourceLocation.parse("minecraft:wheat");
        NumberProviders.set(Map.of(YIELD, NumberProvider.of(JsonParser.parseString("0.5"))), Map.of());
        PlantRelations.CompositionSource source = source(Map.of(
                seeds, List.of(ElementCount.of(0, 1)),
                dirt, List.of(ElementCount.of(1, 1)),
                air, List.of(),
                water, List.of(ElementCount.of(2, 2)),
                nutrient, List.of(ElementCount.of(3, 2)),
                wheat, List.of(ElementCount.of(0, 1), ElementCount.of(1, 1),
                        ElementCount.of(2, 2), ElementCount.of(3, 2))));

        PlantRelations.GrowthResult result = PlantRelations.evaluateGrowth(decode(GROWTH_JSON), source);

        assertTrue(result.supported());
        assertFalse(result.conserved());
        assertEquals(1.0, result.available().get(2), DELTA);
    }

    @Test
    void boneMealIsConsumedCatalystThatLeavesCompositionUnchanged() {
        ResourceLocation shortGrass = ResourceLocation.parse("minecraft:short_grass");
        ResourceLocation tallGrass = ResourceLocation.parse("minecraft:tall_grass");
        PlantRelations.CompositionSource source = source(Map.of(
                shortGrass, List.of(ElementCount.of(6, 2), ElementCount.of(7, 1)),
                tallGrass, List.of(ElementCount.of(6, 2), ElementCount.of(7, 1))));

        PlantRelations.GrowthResult result = PlantRelations.evaluateGrowth(decode(CATALYST_JSON), source);

        assertTrue(result.compositionUnchanged());
        assertTrue(result.catalystConsumed());
        assertTrue(result.supported());
        assertTrue(result.conserved());
    }

    @Test
    void stageIsNotComposition() {
        ResourceLocation stageA = ResourceLocation.parse("elesora:stage_a");
        ResourceLocation stageB = ResourceLocation.parse("elesora:stage_b");
        PlantRelations.CompositionSource same = source(Map.of(
                stageA, List.of(ElementCount.of(8, 3), ElementCount.of(9, 1)),
                stageB, List.of(ElementCount.of(8, 3), ElementCount.of(9, 1))));
        PlantRelations.CompositionSource changed = source(Map.of(
                stageA, List.of(ElementCount.of(8, 3)),
                stageB, List.of(ElementCount.of(8, 3), ElementCount.of(9, 1))));
        ConversionSpec spec = decode("""
                {
                  "id": "elesora:advance_stage",
                  "from": ["elesora:stage_a"],
                  "to": ["elesora:stage_b"],
                  "method": "bone_meal",
                  "kind": "growth",
                  "growth": { "catalyst": true, "consumed": true }
                }
                """);

        assertTrue(PlantRelations.evaluateGrowth(spec, same).compositionUnchanged());
        assertFalse(PlantRelations.evaluateGrowth(spec, changed).compositionUnchanged());
    }

    @Test
    void compostSevenOrganicPlusMineralConservesAndIsSupported() {
        ResourceLocation organic = ResourceLocation.parse("elesora:compostable");
        ResourceLocation mineral = ResourceLocation.parse("elesora:mineral");
        ResourceLocation boneMeal = ResourceLocation.parse("minecraft:bone_meal");
        PlantRelations.CompositionSource source = source(Map.of(
                organic, List.of(ElementCount.of(4, 2)),
                mineral, List.of(ElementCount.of(5, 5)),
                boneMeal, List.of(ElementCount.of(4, 7), ElementCount.of(5, 3))));

        PlantRelations.CompostResult result = PlantRelations.evaluateCompost(decode(COMPOST_JSON), source);

        assertTrue(result.ratioOk());
        assertTrue(result.mineralPresent());
        assertTrue(result.supported());
        assertTrue(result.conserved());
        assertTrue(result.missing().isEmpty());
    }

    @Test
    void compostRequiresMineralMediumAndSevenLayers() {
        ResourceLocation organic = ResourceLocation.parse("elesora:compostable");
        ResourceLocation mineral = ResourceLocation.parse("elesora:mineral");
        ResourceLocation boneMeal = ResourceLocation.parse("minecraft:bone_meal");
        PlantRelations.CompositionSource source = source(Map.of(
                organic, List.of(ElementCount.of(4, 2)),
                mineral, List.of(ElementCount.of(5, 5)),
                boneMeal, List.of(ElementCount.of(4, 7), ElementCount.of(5, 3))));
        ConversionSpec noMineral = decode(COMPOST_JSON.replace(
                "\"medium\": [\"elesora:mineral\"],", ""));
        ConversionSpec sixLayers = decode(COMPOST_JSON.replace("\"layers\": 7", "\"layers\": 6"));

        PlantRelations.CompostResult bare = PlantRelations.evaluateCompost(noMineral, source);
        assertFalse(bare.mineralPresent());
        assertFalse(bare.supported());
        assertEquals(List.of(5), bare.missing());
        assertFalse(PlantRelations.evaluateCompost(sixLayers, source).ratioOk());
    }

    @Test
    void compostMembersPreferGeneratedWithJsonOverridesDeterministically() {
        ResourceLocation a = ResourceLocation.parse("minecraft:a");
        ResourceLocation b = ResourceLocation.parse("minecraft:b");
        ResourceLocation c = ResourceLocation.parse("minecraft:c");
        ResourceLocation d = ResourceLocation.parse("minecraft:d");
        List<ConversionSpec.Selector> overrides = List.of(
                new ConversionSpec.Selector(ResourceLocation.parse("elesora:extra"), true),
                new ConversionSpec.Selector(c, false),
                new ConversionSpec.Selector(b, false));
        Function<ResourceLocation, Collection<ResourceLocation>> tags = id -> Set.of(c, d);

        List<ResourceLocation> first = PlantRelations.compostMembers(List.of(b, a), overrides, tags);
        List<ResourceLocation> second = PlantRelations.compostMembers(List.of(a, b), overrides, tags);

        assertEquals(List.of(a, b, c, d), first);
        assertEquals(first, second);
    }

    @Test
    void sameOrganAndEnvironmentShareFormulaAndSpeciesIsAView() {
        BiologyRulesHolder.set(new BiologyRules(2.0, 6.0, 3.0,
                0.6, 1.2, 1, 2, 3,
                List.of("toxic", "gel", "membrane"), "elesora:backbone", "elesora:trace",
                ResourceLocation.parse("elesora:arid"),
                List.of("root", "stem", "wood", "leaf", "fruit", "seed", "flower"),
                List.of("aquatic", "arid", "cold", "temperate", "nether", "end"),
                List.of("plant", "fungus")));
        PlantForm.Traits wheat = new PlantForm.Traits("leaf", "temperate", "plant", 1);
        PlantForm.Traits another = new PlantForm.Traits("leaf", "temperate", "plant", 1);
        PlantForm.Traits fungus = new PlantForm.Traits("fruit", "nether", "fungus", 2);
        Map<ResourceLocation, PlantForm.Traits> projections = Map.of(
                ResourceLocation.parse("minecraft:oak_leaves"), wheat,
                ResourceLocation.parse("minecraft:kelp"), another);

        assertEquals(7, PlantForm.organAxis().size());
        assertTrue(PlantForm.valid(wheat));
        assertTrue(PlantForm.valid(fungus));
        assertEquals(PlantForm.formulaKey(wheat), PlantForm.formulaKey(another));
        assertEquals(PlantForm.formulaKey(wheat), PlantForm.formulaKeyOf(
                new PlantForm.Species(ResourceLocation.parse("minecraft:oak_leaves"), wheat)));
        assertEquals(PlantForm.formulaKey(wheat), PlantForm.formulaKey(PlantForm.view(
                ResourceLocation.parse("minecraft:kelp"), projections)));
        assertFalse(PlantForm.formulaKey(wheat).equals(PlantForm.formulaKey(fungus)));
    }

    private static ConversionSpec decode(String json) {
        return ConversionSpec.decode(JsonParser.parseString(json)).result().orElseThrow();
    }

    private static PlantRelations.CompositionSource source(Map<ResourceLocation, List<ElementCount>> data) {
        return selector -> data.getOrDefault(selector.location(), List.of());
    }
}
