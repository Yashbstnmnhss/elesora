package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormConversionTest {
    private FormRules previousFormRules;
    private ElementTable previousTable;
    private FormPropertiesRules previousProperties;

    @BeforeEach
    void loadRules() throws Exception {
        previousFormRules = FormRulesHolder.get();
        previousTable = ElementTableHolder.get();
        previousProperties = FormPropertiesRules.Holder.get();
        List<String> warnings = new ArrayList<>();
        JsonElement formsJson = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/forms.json"), StandardCharsets.UTF_8));
        FormRulesHolder.set(FormRules.load(formsJson, warnings::add));
        ElementTableHolder.set(new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 2, 7, 6.0, 6, 5.0, List.of(), false))));
        ThermoHolder.set(RuleDefaults.load("data/elesora/rules/thermodynamics.json", ThermoRules.CODEC));
        FormPropertiesRules.Holder.set(FormPropertiesRules.DEFAULT);
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
    }

    @AfterEach
    void restoreRules() {
        FormRulesHolder.set(previousFormRules);
        ElementTableHolder.set(previousTable);
        FormPropertiesRules.Holder.set(previousProperties);
        FormConversionRules.Holder.set(FormConversionRules.DEFAULT);
        ThermoHolder.set(null);
    }

    @Test
    void conversionRulesCoverVocabularyAndConserveUnits() throws Exception {
        FormConversionRules rules = FormConversionRules.DEFAULT;
        JsonElement formsJson = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/forms.json"), StandardCharsets.UTF_8));
        for (JsonElement entry : formsJson.getAsJsonObject().getAsJsonArray("forms")) {
            ResourceLocation id = ResourceLocation.parse(entry.getAsJsonObject().get("id").getAsString());
            assertTrue(rules.units().containsKey(id), "missing form units: " + id);
            assertTrue(rules.units().get(id) > 0, "non-positive form units: " + id);
        }
        for (FormConversionRules.Rule rule : rules.conversions()) {
            assertTrue(rules.units().containsKey(rule.input()), "unknown conversion input: " + rule.id());
            assertTrue(rules.units().containsKey(rule.output()), "unknown conversion output: " + rule.id());
            assertNotNull(FormConversion.findRule(rule.input(), rule.output(), rule.station()));
        }
        assertEquals(9, rules.units().get(form("block")) / rules.units().get(form("ingot")));
        assertEquals(3, rules.units().get(form("ingot")) / rules.units().get(form("plate")));
    }

    @Test
    void conversionPlanRespectsUnitsAndConservation() {
        CompositionData material = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        FormConversion.Plan block = FormConversion.plan(form("block"), material,
                FormConversion.units(form("block")), form("ingot"), "crafting").orElseThrow();
        assertEquals(9, block.count());
        assertEquals(FormConversion.units(form("block")),
                FormConversion.units(form("ingot")) * block.count());
        FormConversion.Plan plates = FormConversion.plan(form("ingot"), material,
                FormConversion.units(form("ingot")), form("plate"), "crafting").orElseThrow();
        assertEquals(3, plates.count());
        assertTrue(FormConversion.plan(form("ingot"), material, FormConversion.units(form("ingot")),
                form("block"), "crafting").isEmpty());
        FormConversion.Plan reversed = FormConversion.plan(form("ingot"), material,
                FormConversion.units(form("ingot")) * 9, form("block"), "crafting").orElseThrow();
        assertEquals(1, reversed.count());
        assertTrue(FormConversion.plan(form("nugget"), material, 0, form("ingot"), "crafting").isEmpty());
    }

    @Test
    void stationFiltersConversionRules() {
        CompositionData material = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        int ingot = FormConversion.units(form("ingot"));
        assertTrue(FormConversion.plan(form("ingot"), material, ingot, form("dust"), "grinding").isPresent());
        assertTrue(FormConversion.plan(form("ingot"), material, ingot, form("dust"), "crafting").isEmpty());
        assertTrue(FormConversion.plan(form("nugget"), material,
                FormConversion.units(form("nugget")), form("dust"), "grinding").isEmpty());
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }
}
