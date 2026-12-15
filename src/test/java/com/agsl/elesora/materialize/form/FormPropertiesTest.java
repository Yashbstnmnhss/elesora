package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormPropertiesTest {
    private FormRules previousRules;

    @BeforeEach
    void loadThermo() throws Exception {
        previousRules = FormRulesHolder.get();
        ThermoHolder.set(RuleDefaults.load("data/elesora/rules/thermodynamics.json", ThermoRules.CODEC));
        FormRulesHolder.set(FormRules.load(JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/forms.json"), StandardCharsets.UTF_8)),
                ignored -> { }));
    }

    @AfterEach
    void clearThermo() {
        FormRulesHolder.set(previousRules);
        ThermoHolder.set(null);
    }

    @Test
    void defaultRulesCoverEveryForm() throws Exception {
        JsonElement json = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/form_properties.json"), StandardCharsets.UTF_8));
        FormPropertiesRules rules = FormPropertiesRules.CODEC.parse(
                com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
        JsonObject formsJson = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/forms.json"), StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (JsonElement entry : formsJson.getAsJsonArray("forms")) {
            String path = entry.getAsJsonObject().get("id").getAsString().split(":", 2)[1];
            assertTrue(rules.forms().containsKey(path), "missing form property profile: " + path);
        }
        assertTrue(rules.base().get("hardness_scale") > 0.0);
    }

    @Test
    void materialDrivesDerivedProperties() {
        ElementTable table = table();
        CompositionData low = material(0);
        CompositionData high = material(1);
        FormProperties lowBlock = FormProperties.of(form("block"), low, table, FormPropertiesRules.DEFAULT);
        FormProperties highBlock = FormProperties.of(form("block"), high, table, FormPropertiesRules.DEFAULT);
        assertTrue(highBlock.hardness() > lowBlock.hardness());
        assertTrue(highBlock.blastResistance() > lowBlock.blastResistance());
        assertTrue(highBlock.light() > lowBlock.light());
        assertTrue(highBlock.conductivity() > lowBlock.conductivity());
        assertTrue(highBlock.thermalConductivity() > lowBlock.thermalConductivity());
        assertTrue(highBlock.heatCapacity() > 0.0);
        assertEquals(highBlock, FormProperties.of(form("block"), high, table, FormPropertiesRules.DEFAULT));
    }

    @Test
    void formProfileChangesPropertiesWithoutChangingMaterial() {
        ElementTable table = table();
        CompositionData material = material(1);
        FormProperties block = FormProperties.of(form("block"), material, table, FormPropertiesRules.DEFAULT);
        FormProperties carpet = FormProperties.of(form("carpet"), material, table, FormPropertiesRules.DEFAULT);
        FormProperties pane = FormProperties.of(form("pane"), material, table, FormPropertiesRules.DEFAULT);
        assertTrue(block.hardness() > carpet.hardness());
        assertTrue(carpet.friction() > block.friction());
        assertTrue(pane.thermalConductivity() > block.thermalConductivity());
        assertTrue(block.formValid());
    }

    @Test
    void validityComesFromProfileConstraints() {
        ElementTable table = table();
        CompositionData material = material(0);
        FormPropertiesRules.Base base = FormPropertiesRules.DEFAULT.base();
        FormPropertiesRules.Profile blocked = new FormPropertiesRules.Profile(
                1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0,
                99.0, -1.0e9, 1.0, 1.0e9, 1.0e9, 1.0e9);
        FormPropertiesRules rules = new FormPropertiesRules(base, Map.of("ingot", blocked));
        assertFalse(FormProperties.of(form("ingot"), material, table, rules).formValid());
        assertTrue(FormProperties.of(form("block"), material, table, rules).formValid());
    }

    @Test
    void capabilitiesDeriveElectricalAndExplosiveBehavior() {
        ElementTable table = table();
        FormProperties high = FormProperties.of(form("block"), material(1), table, FormPropertiesRules.DEFAULT);
        FormProperties low = FormProperties.of(form("block"), material(0), table, FormPropertiesRules.DEFAULT);
        FormCapabilitiesRules rules = FormCapabilitiesRules.DEFAULT;
        assertTrue(FormCapabilities.of(high, rules).contains(FormCapabilities.CONDUCTIVE));
        assertFalse(FormCapabilities.of(low, rules).contains(FormCapabilities.CONDUCTIVE));
        assertEquals(0, FormElectrical.transmit(low, 15));
        assertTrue(FormElectrical.transmit(high, 15) > 0);
        assertTrue(FormElectrical.transmit(high, 15) < 15);
        assertEquals(0.0, FormExplosive.power(low, rules));
        assertTrue(FormExplosive.power(high, rules) >= 0.0);
        assertTrue(FormExplosive.detonate(null, null) == false);
    }

    @Test
    void formValidityRejectsNonSolidAndUnsuitableGlass() {
        ElementTable table = table();
        CompositionData conductor = material(1);
        FormProperties pane = FormProperties.of(form("pane"), conductor, table, FormPropertiesRules.DEFAULT);
        FormProperties block = FormProperties.of(form("block"), conductor, table, FormPropertiesRules.DEFAULT);
        assertTrue(block.formValid());
        assertFalse(pane.formValid());
        assertTrue(FormProperties.of(form("pane"), material(0), table, FormPropertiesRules.DEFAULT).formValid());
        ElementTable gasTable = new ElementTable(99L, List.of(
                new Element(0, 1, 1, "G", "g", 0, 5.0, 0.2, 6.0, 5.0,
                        List.of(), false)));
        CompositionData gas = new CompositionData("G", List.of(new ElementCount(0, 1)));
        FormProperties gasBlock = FormProperties.of(form("block"), gas, gasTable, FormPropertiesRules.DEFAULT);
        assertFalse(gasBlock.phase() == Phase.SOLID);
        assertFalse(gasBlock.formValid());
    }

    @Test
    void validityUsesWorldTemperatureEnvelope() {
        ElementTable table = new ElementTable(99L, List.of(
                new Element(0, 1, 1, "S", "s", 1, 5.0, 1.8, 4.0, 3.0,
                        List.of(), false)));
        CompositionData material = new CompositionData("S", List.of(new ElementCount(0, 1)));
        FormProperties properties = FormProperties.of(form("block"), material, table,
                FormPropertiesRules.DEFAULT);
        assertEquals(Phase.SOLID, properties.phase());
        assertFalse(properties.envelopeSolid());
        assertFalse(properties.formValid());
    }

    @Test
    void structureChangesPorosityAndEffectiveConductivity() {
        ElementTable table = table();
        CompositionData material = material(1);
        FormProperties amorphous = FormProperties.of(form("block"), material, table,
                FormPropertiesRules.DEFAULT, StructureKind.AMORPHOUS);
        FormProperties crystal = FormProperties.of(form("block"), material, table,
                FormPropertiesRules.DEFAULT, StructureKind.SINGLE_CRYSTAL);
        assertTrue(crystal.porosity() < amorphous.porosity());
        assertEquals(amorphous.solidThermalConductivity(), crystal.solidThermalConductivity(), 1.0e-9);
        assertTrue(crystal.thermalConductivity() > amorphous.thermalConductivity());
        assertTrue(crystal.thermalConductivity() < crystal.solidThermalConductivity());
    }

    @Test
    void emptyMaterialIsNeutral() {
        FormProperties properties = FormProperties.of(form("block"), CompositionData.EMPTY, table(),
                FormPropertiesRules.DEFAULT);
        assertEquals("block", properties.form().getPath());
        assertTrue(properties.formValid());
        assertEquals(0, properties.light());
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    private static CompositionData material(int element) {
        return new CompositionData("M", List.of(new ElementCount(element, 2)));
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 9.0, 6, 7.0,
                        List.of("luminescent", "conductive"), false)));
    }
}
