package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiquidPropertiesTest {
    private static ElementTable table(double cohesion, double energy) {
        return new ElementTable(1234L, List.of(new Element(0, 1, 1, "X", "x", 2, 5, cohesion,
                4, energy, List.of(), false)));
    }

    @Test
    void cohesionRaisesDensityAndDrag() {
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        LiquidProperties thin = LiquidProperties.of(table(1.0, 4.0), counts);
        LiquidProperties thick = LiquidProperties.of(table(9.0, 4.0), counts);
        assertTrue(thick.density() > thin.density(), thin.density() + " -> " + thick.density());
        assertTrue(thick.viscosity() > thin.viscosity(), thin.viscosity() + " -> " + thick.viscosity());
        assertTrue(thick.motionScale() > thin.motionScale());
        assertTrue(thick.buoyancy() < thin.buoyancy());
    }

    @Test
    void energyRaisesLightWithinVanillaRange() {
        List<ElementCount> counts = List.of(new ElementCount(0, 1));
        LiquidProperties dark = LiquidProperties.of(table(5.0, 0.0), counts);
        LiquidProperties bright = LiquidProperties.of(table(5.0, 40.0), counts);
        assertTrue(bright.light() >= dark.light());
        assertTrue(bright.light() <= 15);
        assertTrue(dark.light() >= 0);
    }

    @Test
    void hotTierFollowsViscosityAndUsesHotAnchor() {
        List<ElementCount> counts = List.of(new ElementCount(0, 1));
        LiquidProperties thin = LiquidProperties.of(table(1.0, 1.0), counts, 300.0);
        LiquidProperties thick = LiquidProperties.of(table(20.0, 40.0), counts, 1300.0);
        assertFalse(thin.hot());
        assertTrue(thick.hot());
        assertTrue(thick.light() >= FluidRules.DEFAULT.anchor("hot").light());
    }

    @Test
    void tintIsDeterministicAndOpaqueReady() {
        List<ElementCount> counts = List.of(new ElementCount(0, 1));
        int tint = LiquidProperties.of(table(5.0, 6.0), counts).tint();
        assertEquals(tint, LiquidProperties.of(table(5.0, 6.0), counts).tint());
        assertEquals(tint & 0xFFFFFF, tint);
    }

    @Test
    void emptyCompositionFallsBackToNeutralAnchor() {
        LiquidProperties empty = LiquidProperties.of(table(5.0, 6.0), List.of());
        FluidRules.Anchor neutral = FluidRules.DEFAULT.anchor("neutral");
        assertEquals(neutral.density(), empty.density());
        assertEquals(neutral.viscosity(), empty.viscosity());
        assertEquals(neutral.tint(), empty.tint());
    }

    @Test
    void codecRoundTripsProperties() {
        LiquidProperties source = new LiquidProperties(1234, 2345, 310, 7, 0.021F, 0.42, true,
                0x336699);
        var json = LiquidProperties.CODEC.encodeStart(JsonOps.INSTANCE, source).result().orElseThrow();
        assertEquals(source, LiquidProperties.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow());
    }

    @Test
    void rulesCodecAcceptsPartialFile() {
        FluidRules defaults = FluidRules.CODEC.parse(JsonOps.INSTANCE, new JsonObject())
                .result().orElseThrow();
        assertEquals(FluidRules.DEFAULT, defaults);
        JsonObject partial = new JsonObject();
        JsonObject axes = new JsonObject();
        axes.addProperty("density_base", 800);
        partial.add("axes", axes);
        JsonObject flow = new JsonObject();
        flow.addProperty("distance", 6);
        partial.add("flow", flow);
        FluidRules parsed = FluidRules.CODEC.parse(JsonOps.INSTANCE, partial).result().orElseThrow();
        assertEquals(800, parsed.densityBase());
        assertEquals(6, parsed.flowDistance());
        assertEquals(FluidRules.DEFAULT.viscosityBase(), parsed.viscosityBase());
        assertEquals(FluidRules.DEFAULT.anchors(), parsed.anchors());
    }

    @Test
    void anchorsAndSoundsAreReadByName() {
        FluidRules rules = FluidRules.DEFAULT;
        assertEquals(0x3F76E4, rules.anchor("neutral").tint());
        assertEquals(0xD45B12, rules.anchor("hot").tint());
        assertEquals("minecraft:item.bucket.fill", rules.sound("bucket_fill"));
        assertEquals("", rules.sound("unknown"));
    }

    @Test
    void effectsFollowViscosityAndLightBands() {
        FluidRules rules = FluidRules.DEFAULT;
        LiquidProperties cool = new LiquidProperties(1000, 900, 300, 0, 0.02F, 0.6, false, 0x3366CC);
        LiquidProperties hot = new LiquidProperties(3000, 5000, 1300, 15, 0.05F, 0.3, true,
                0xFF8000);
        assertEquals("minecraft:bubble", rules.effect(cool).particle());
        assertEquals("minecraft:lava", rules.effect(hot).particle());
        LiquidProperties glowing = new LiquidProperties(1000, 900, 300, 12, 0.02F, 0.6, false,
                0xCCCCCC);
        assertEquals("minecraft:smoke", rules.effect(glowing).particle());
    }

    @Test
    void effectsParseFromPartialFile() {
        JsonObject root = new JsonObject();
        com.google.gson.JsonArray effects = new com.google.gson.JsonArray();
        JsonObject effect = new JsonObject();
        effect.addProperty("particle", "minecraft:spore_blossom_air");
        effect.addProperty("rate", 0.4);
        effects.add(effect);
        root.add("effects", effects);
        FluidRules parsed = FluidRules.CODEC.parse(JsonOps.INSTANCE, root).result().orElseThrow();
        assertEquals(1, parsed.effects().size());
        assertEquals("minecraft:spore_blossom_air", parsed.effects().getFirst().particle());
        assertEquals(0.4, parsed.effects().getFirst().rate(), 1.0e-9);
    }
}
