package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquipmentAuditTest {
    private static EquipmentRules rules() throws IOException {
        return EquipmentRules.CODEC.parse(JsonOps.INSTANCE, EquipmentData.json("rules/equipment.json"))
                .getOrThrow();
    }

    private static EquipmentSpec equipment(String id) throws IOException {
        return EquipmentSpec.decode(EquipmentData.json("binding/equipment/" + id + ".json"))
                .getOrThrow();
    }

    @Test
    void vanillaTierNumbersAreExplainedByComposition() throws IOException {
        EquipmentRules rules = rules();
        Bundle netherite = AlloySpec.decode(EquipmentData.json("binding/alloy/netherite.json"))
                .getOrThrow().bundle();
        Bundle gold = Bundle.of("minecraft:gold_ingot", 1.0);
        Bundle diamond = Bundle.of("minecraft:diamond", 1.0);

        assertTrue(EquipmentDerivation.audit(equipment("gold_tier"), gold, rules).isEmpty());
        assertTrue(EquipmentDerivation.audit(equipment("diamond_tier"), diamond, rules).isEmpty());
        assertTrue(EquipmentDerivation.audit(equipment("netherite_tier"), netherite, rules).isEmpty());

        EquipmentDerivation.Stats derived = EquipmentDerivation.derive(netherite, rules);
        assertEquals(9.0, derived.speed(), 1e-9);
        assertEquals(18.65, EquipmentDerivation.massFactor(netherite, rules), 1e-9);
        assertTrue(derived.durability() > 1500.0);
    }

    @Test
    void vanillaArmorNumbersAreExplainedIncludingTrim() throws IOException {
        EquipmentRules rules = rules();
        EquipmentSpec armor = equipment("netherite_armor");
        AlloySpec alloy = AlloySpec.decode(EquipmentData.json("binding/alloy/netherite.json"))
                .getOrThrow();
        Bundle composition = EquipmentDerivation.compositionBundle(armor, alloy.bundle(), rules);

        assertTrue(EquipmentDerivation.audit(armor, composition, rules).isEmpty());
        assertTrue(composition.fractionOf("minecraft:gold_ingot") > 0.5);
        assertEquals("tint", rules.view("trim_color"));
        assertEquals("defect", rules.view("trim"));
        assertEquals("defect", rules.view("wear"));
        assertEquals("excluded", rules.view("enchantment"));
    }

    @Test
    void hardConstraintsAreAuditedAgainstDerivedNumbers() throws IOException {
        EquipmentRules rules = rules();
        EquipmentRules.Constraint gold = rules.constraint("minecraft:gold");
        assertEquals(100.0, gold.durabilityMax(), 1e-9);
        assertEquals(8.0, gold.speedMin(), 1e-9);
        Bundle goldBundle = Bundle.of("minecraft:gold_ingot", 1.0);
        EquipmentDerivation.Stats derived = EquipmentDerivation.derive(goldBundle, rules);
        assertTrue(gold.max(derived.durability(), gold.durabilityMax()));
        assertTrue(gold.min(derived.speed(), gold.speedMin()));
    }

    @Test
    void deviationsGoToReviewRatherThanReject() throws IOException {
        EquipmentRules rules = rules();
        EquipmentSpec deviating = new EquipmentSpec(ResourceLocation.parse("minecraft:gold"),
                EquipmentSpec.TIER, 32, 1.0, 1.0, 22, Map.of(), 0.0, 0.0, List.of());
        List<String> deviations = EquipmentDerivation.audit(deviating,
                Bundle.of("minecraft:gold_ingot", 1.0), rules);
        assertFalse(deviations.isEmpty());
        assertTrue(deviations.stream().anyMatch(line -> line.startsWith("speed ")));
    }

    @Test
    void repairBonusUsesValueProvider() throws IOException {
        EquipmentRules rules = rules();
        ResourceLocation provider = ResourceLocation.parse(rules.repairBonus());
        NumberProviders.set(Map.of(provider, NumberProvider.of(JsonParser.parseString("1.25"))), Map.of());
        try {
            assertEquals(1.25, EquipmentDerivation.repairBonus(
                    equipment("netherite_tier"), rules), 1e-9);
        } finally {
            NumberProviders.clear();
        }
    }

    @Test
    void stagedVanillaContentIsPreserved() throws IOException {
        var anvil = EquipmentData.json("binding/variant/physical_anvil.json").getAsJsonObject();
        assertEquals("minecraft:anvil", anvil.get("base").getAsString());
        var tag = EquipmentData.json("tags/item/variant/physical/anvil.json").getAsJsonObject();
        assertEquals(2, tag.getAsJsonArray("values").size());
        int anvilStages = 1 + tag.getAsJsonArray("values").size();
        assertEquals(3, anvilStages);

        var exposed = EquipmentData.json("binding/reaction/copper_exposed.json").getAsJsonObject();
        var weathered = EquipmentData.json("binding/reaction/copper_weathered.json").getAsJsonObject();
        var oxidized = EquipmentData.json("binding/reaction/copper_oxidized.json").getAsJsonObject();
        assertEquals("minecraft:copper_block", exposed.get("base").getAsString());
        assertEquals(exposed.get("product").getAsString(), weathered.get("base").getAsString());
        assertEquals(weathered.get("product").getAsString(), oxidized.get("base").getAsString());
        assertEquals("minecraft:oxidized_copper", oxidized.get("product").getAsString());
    }
}
