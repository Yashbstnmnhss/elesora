package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlloyBundleTest {
    private static final String SCRAP = "minecraft:netherite_scrap";
    private static final String GOLD = "minecraft:gold_ingot";

    private static AlloySpec netherite() throws IOException {
        return AlloySpec.decode(EquipmentData.json("binding/alloy/netherite.json")).getOrThrow();
    }

    @Test
    void alloyIsABundleWithRetainedComponentIdentities() throws IOException {
        AlloySpec alloy = netherite();
        assertEquals(ResourceLocation.parse("minecraft:netherite_ingot"), alloy.id());
        assertEquals(8, alloy.totalCount());

        Map<String, Integer> parts = alloy.parts();
        assertEquals(4, parts.get(SCRAP));
        assertEquals(4, parts.get(GOLD));

        Bundle bundle = alloy.bundle();
        assertEquals(2, bundle.fractions().size());
        assertEquals(0.5, bundle.fractionOf(SCRAP), 1e-9);
        assertEquals(0.5, bundle.fractionOf(GOLD), 1e-9);
        assertTrue(bundle.fractions().keySet().containsAll(parts.keySet()));
    }

    @Test
    void alloyDoesNotIntroduceAnAlloyPrimitive() {
        assertTrue(Arrays.stream(Primitive.Kind.values())
                .noneMatch(kind -> kind.name().equals("ALLOY")));
    }

    @Test
    void trimScalingKeepsComponentSupport() throws IOException {
        AlloySpec alloy = netherite();
        EquipmentSpec armor = EquipmentSpec.decode(
                EquipmentData.json("binding/equipment/netherite_armor.json")).getOrThrow();
        EquipmentRules rules = EquipmentRules.CODEC.parse(
                com.mojang.serialization.JsonOps.INSTANCE,
                EquipmentData.json("rules/equipment.json")).getOrThrow();

        Bundle composed = EquipmentDerivation.compositionBundle(armor, alloy.bundle(), rules);
        assertTrue(composed.fractionOf(GOLD) > 0.0);
        assertTrue(composed.fractionOf(SCRAP) > 0.0);
        assertTrue(composed.fractions().keySet().containsAll(alloy.parts().keySet()));
        assertFalse(composed.fractions().containsKey("enchantment"));
        assertEquals(1.0, composed.fractions().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test
    void alloyMassIsWeightedByComponentCounts() throws IOException {
        AlloySpec alloy = netherite();
        double mass = alloy.mass(id -> SCRAP.equals(id.toString()) ? 18.0 : 19.3);
        assertEquals(4 * 18.0 + 4 * 19.3, mass, 1e-9);
    }

    @Test
    void decodeRejectsSingleComponentAndNonPositiveCounts() {
        assertTrue(AlloySpec.decode(JsonParser.parseString("""
                {"id":"x:y","components":[{"item":"a:b","count":1}]}
                """)).error().isPresent());
        assertTrue(AlloySpec.decode(JsonParser.parseString("""
                {"id":"x:y","components":[{"item":"a:b","count":0},{"item":"c:d","count":1}]}
                """)).error().isPresent());
    }
}
