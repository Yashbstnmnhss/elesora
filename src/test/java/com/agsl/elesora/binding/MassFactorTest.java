package com.agsl.elesora.binding;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MassFactorTest {
    private static EquipmentRules rules() throws IOException {
        return EquipmentRules.CODEC.parse(JsonOps.INSTANCE, EquipmentData.json("rules/equipment.json"))
                .getOrThrow();
    }

    @Test
    void massFactorComesFromMaterialDensity() throws IOException {
        EquipmentRules rules = rules();
        Bundle netherite = AlloySpec.decode(EquipmentData.json("binding/alloy/netherite.json"))
                .getOrThrow().bundle();
        Bundle gold = Bundle.of("minecraft:gold_ingot", 1.0);
        Bundle diamond = Bundle.of("minecraft:diamond", 1.0);

        assertEquals(18.65, EquipmentDerivation.massFactor(netherite, rules), 1e-9);
        assertEquals(19.3, EquipmentDerivation.massFactor(gold, rules), 1e-9);
        assertEquals(3.5, EquipmentDerivation.massFactor(diamond, rules), 1e-9);
        assertTrue(EquipmentDerivation.massFactor(gold, rules)
                > EquipmentDerivation.massFactor(diamond, rules));
    }

    @Test
    void blockDensityMatchesNineIngots() throws IOException {
        EquipmentRules rules = rules();
        double ingot = rules.density("minecraft:netherite_ingot");
        double block = rules.density("minecraft:netherite_block");
        assertEquals(9.0 * ingot, block, 1e-9);
    }

    @Test
    void geologicalEnvironmentUsesBiologyRoleCountStructure() throws IOException {
        for (String name : List.of("copper_stone", "netherite_netherrack")) {
            GeoEnvironmentSpec spec = GeoEnvironmentSpec.decode(
                    EquipmentData.json("binding/geo_environment/" + name + ".json")).getOrThrow();
            assertTrue(spec.roles().values().stream().allMatch(count -> count > 0));
            assertFalseBlank(spec.category());
            assertFalseBlank(spec.dimension());
            assertTrue(spec.depth() > 0.0);
        }
        GeoEnvironmentSpec copper = GeoEnvironmentSpec.decode(
                EquipmentData.json("binding/geo_environment/copper_stone.json")).getOrThrow();
        assertEquals(2.0, copper.factor("host"), 1e-9);
        GeoEnvironmentSpec netherite = GeoEnvironmentSpec.decode(
                EquipmentData.json("binding/geo_environment/netherite_netherrack.json")).getOrThrow();
        assertEquals("minecraft:the_nether", netherite.dimension());
        assertEquals(1.0, netherite.factor("thermal"), 1e-9);
    }

    private static void assertFalseBlank(String value) {
        assertTrue(value != null && !value.isBlank());
    }
}
