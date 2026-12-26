package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.PropertyPredicate;
import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbFormCodecTest {
    private static final Path FORMS = Path.of("src/main/resources/data/elesora/rules/forms.json");
    private static final Path RECIPE = Path.of("src/main/resources/data/elesora/recipe/form_conversion.json");
    private static final Path CONVERSIONS = Path.of("src/main/resources/data/elesora/rules/form_conversions.json");

    @Test
    void actualFormsCodecIsValidAndDoesNotOwnMassOrVolume() throws Exception {
        JsonElement json = read(FORMS);
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertEquals(List.of(), warnings, "actual forms.json should decode without warnings");
        assertEquals(22, rules.size());
        Set<String> allowedKeys = Set.of("id", "placement", "when", "requires", "calibration_anchor");
        int itemForms = 0;
        int blockForms = 0;
        for (JsonElement entry : json.getAsJsonObject().getAsJsonArray("forms")) {
            JsonObject object = entry.getAsJsonObject();
            Set<String> keys = object.keySet();
            assertTrue(allowedKeys.containsAll(keys), () -> "unexpected form field: " + keys);
            assertFalse(object.has("volume"), "forms.json must not own volume");
            assertFalse(object.has("mass"), "forms.json must not own mass");
            FormRules.Placement placement = FormRules.Placement.valueOf(
                    object.get("placement").getAsString().toUpperCase(java.util.Locale.ROOT));
            if (placement == FormRules.Placement.ITEM) {
                itemForms++;
            } else {
                blockForms++;
            }
        }
        assertEquals(9, itemForms);
        assertEquals(13, blockForms);
        List<String> fields = Arrays.stream(FormRules.Rule.class.getRecordComponents())
                .map(component -> component.getName())
                .toList();
        assertEquals(List.of("id", "placement", "when", "requires", "calibrationAnchor"), fields);
        assertEquals(Set.of("elesora:nugget", "elesora:dust", "elesora:raw", "elesora:gem", "elesora:ingot"),
                rules.rules().stream().filter(FormRules.Rule::calibrationAnchor)
                        .map(rule -> rule.id().toString()).collect(Collectors.toSet()));
        System.out.println("[H1-WB-G14] valid-data forms=22 item=9 block=13 fields=" + fields);
    }

    @Test
    void validFormEntryDecodesAndRequiresMaterialProperty() throws Exception {
        JsonElement json = JsonParser.parseString("""
                {
                  "forms": [
                    {
                      "id": "elesora:test_ingot",
                      "placement": "item",
                      "requires": {
                        "condition": "elesora:material_property",
                        "property": "cohesion",
                        "min": 0.5
                      },
                      "when": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" }
                    }
                  ]
                }
                """);
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertEquals(List.of(), warnings);
        assertEquals(1, rules.size());
        FormRules.Rule rule = rules.byId(ResourceLocation.parse("elesora:test_ingot"));
        assertNotNull(rule);
        assertEquals(FormRules.Placement.ITEM, rule.placement());
        assertNotNull(rule.when());
        assertNotNull(rule.requires());
        assertFalse(PropertyPredicate.test(rule.requires(), Map.of("cohesion", 0.49)));
        assertTrue(PropertyPredicate.test(rule.requires(), Map.of("cohesion", 0.5)));
        assertFalse(rule.requires().getAsJsonObject().has("volume"));
        assertFalse(rule.requires().getAsJsonObject().has("mass"));
        System.out.println("[H1-WB-G14] valid-entry id=" + rule.id() + " placement=" + rule.placement()
                + " requiresCohesionMin=0.5 materialGate=0.49:false,0.5:true");
    }

    @Test
    void invalidRequiresPredicateWarnsAndIsSkipped() throws Exception {
        JsonElement json = JsonParser.parseString("""
                {
                  "forms": [
                    {
                      "id": "elesora:bad_requires",
                      "placement": "item",
                      "requires": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" },
                      "when": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" }
                    }
                  ]
                }
                """);
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertEquals(0, rules.size());
        assertEquals(1, warnings.size(), () -> "warnings: " + warnings);
        assertTrue(warnings.getFirst().contains("requires predicate condition is not material-derived"),
                () -> "warnings: " + warnings);
        System.out.println("[H1-WB-G14] invalid-requires accepted=0 warnings=" + warnings);
    }

    @Test
    void legacyMissingRequiresIsAcceptedAndMissingPlacementIsRejected() throws Exception {
        JsonElement json = JsonParser.parseString("""
                {
                  "forms": [
                    {
                      "id": "elesora:legacy_ingot",
                      "placement": "item",
                      "when": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" }
                    },
                    {
                      "id": "elesora:missing_placement",
                      "when": { "condition": "elesora:item_id", "id": "minecraft:gold_ingot" }
                    }
                  ]
                }
                """);
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertEquals(1, rules.size());
        FormRules.Rule legacy = rules.byId(ResourceLocation.parse("elesora:legacy_ingot"));
        assertNotNull(legacy);
        assertNull(legacy.requires());
        assertNull(rules.byId(ResourceLocation.parse("elesora:missing_placement")));
        assertEquals(1, warnings.size(), () -> "warnings: " + warnings);
        assertTrue(warnings.getFirst().contains("missing_placement"), () -> "warnings: " + warnings);
        System.out.println("[H1-WB-G14] legacy-missing-requires accepted=1 requires=null warnings=" + warnings);
    }

    @Test
    void actualFormConversionRecipeConsumesProducesAndLeavesNoRemainder() throws Exception {
        JsonObject recipeJson = read(RECIPE).getAsJsonObject();
        assertEquals(Set.of("type", "category"), recipeJson.keySet());
        assertEquals("elesora:form_conversion", recipeJson.get("type").getAsString());
        assertEquals("misc", recipeJson.get("category").getAsString());

        FormConversionRules actualRules = FormConversionRules.CODEC
                .parse(JsonOps.INSTANCE, read(CONVERSIONS)).getOrThrow();
        FormConversionRules.Rule rule = actualRules.conversions().stream()
                .filter(candidate -> candidate.id().equals(ResourceLocation.parse("elesora:block_to_ingot")))
                .findFirst().orElse(null);
        assertNotNull(rule);
        assertEquals(form("block"), rule.input());
        assertEquals(form("ingot"), rule.output());
        assertEquals("crafting", rule.station());

        FormConversionRules previous = FormConversionRules.Holder.get();
        FormConversionRules.Holder.set(actualRules);
        try {
            assertEquals(rule, FormConversion.findRule(form("block"), form("ingot"), "crafting"));
            CompositionData material = new CompositionData("A2", List.of(new ElementCount(0, 2)));
            int blockUnits = FormConversion.units(form("block"));
            int ingotUnits = FormConversion.units(form("ingot"));
            assertEquals(2073600, blockUnits);
            assertEquals(230400, ingotUnits);
            FormConversion.Plan plan = FormConversion.plan(form("block"), material, blockUnits,
                    form("ingot"), "crafting").orElseThrow();
            assertEquals(form("ingot"), plan.form());
            assertEquals(material, plan.material());
            assertEquals(9, plan.count());
            int consumedUnits = blockUnits;
            int productUnits = ingotUnits * plan.count();
            int remainderUnits = consumedUnits - productUnits;
            assertEquals(0, remainderUnits);
            assertEquals(Set.of("form", "material", "count"), Arrays.stream(FormConversion.Plan.class.getRecordComponents())
                    .map(component -> component.getName()).collect(Collectors.toSet()));

            FormConversion.Plan doubled = FormConversion.plan(form("block"), material, blockUnits * 2,
                    form("ingot"), "crafting").orElseThrow();
            assertEquals(18, doubled.count());
            assertEquals(blockUnits * 2, ingotUnits * doubled.count());

            assertTrue(FormConversion.plan(form("ingot"), material, ingotUnits,
                            form("block"), "crafting").isEmpty(),
                    "insufficient ingot units must be rejected without partial product");
            System.out.println("[H1-WB-G14] conversion rule=" + rule.id()
                    + " consumedUnits=" + consumedUnits + " productUnits=" + productUnits
                    + " count=" + plan.count() + " remainderUnits=" + remainderUnits
                    + " doubledCount=" + doubled.count() + " insufficientRejected=true");
        } finally {
            FormConversionRules.Holder.set(previous);
        }
    }

    private static JsonElement read(Path path) throws Exception {
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }
}
