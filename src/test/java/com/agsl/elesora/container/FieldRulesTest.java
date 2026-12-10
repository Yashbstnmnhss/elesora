package com.agsl.elesora.container;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.util.GsonHelper;

import com.agsl.elesora.binding.ContributionFile;
import com.agsl.elesora.binding.ContributionSpec;

class FieldRulesTest {
    private static ContributionFile shippedHeat() throws Exception {
        try (InputStream stream = FieldRulesTest.class.getResourceAsStream(
                "/data/elesora/binding/contributions/heat.json")) {
            assertNotNull(stream, "heat contributions must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return ContributionFile.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        }
    }

    @Test
    void heatComesFromContributions() throws Exception {
        ContributionFile file = shippedHeat();
        assertTrue(file.contributions().size() >= 4, "expected a usable heat set");
        ContributionSpec lava = file.contributions().stream()
                .filter(c -> c.id().endsWith("heat_lava")).findFirst().orElseThrow();
        assertTrue(lava.output("power") >= 150.0, "lava is the strongest reservoir");
        assertTrue(lava.output("falloff") > 4.0, "lava heat reaches further");
        assertTrue(!lava.process(), "lava is a reservoir, not a process");
    }

    @Test
    void containersAreNotHeatContributions() throws Exception {
        ContributionFile file = shippedHeat();
        boolean containerPresent = file.contributions().stream()
                .anyMatch(c -> c.blocks().stream().anyMatch(b ->
                        b.contains("furnace") || b.contains("campfire")));
        assertTrue(!containerPresent,
                "containers must emit heat from their system state, not from a block table");
    }

    @Test
    void decayIsConfigurable() {
        FlockField slow = new FlockField();
        FlockField fast = new FlockField();
        slow.setDecay(0.01);
        fast.setDecay(0.20);
        slow.inject(0, 0, 0, 1.0, 300.0);
        fast.inject(0, 0, 0, 1.0, 300.0);
        for (int tick = 0; tick < 40; tick++) {
            slow.tick(300.0, 0, 0, 0);
            fast.tick(300.0, 0, 0, 0);
        }
        assertTrue(fast.sampleAmount(0, 0, 0, 1.0) < slow.sampleAmount(0, 0, 0, 1.0),
                "higher configured decay must lose matter faster");
    }

    @Test
    void heatFallsBackToAmbientFarAway() {
        HeatField field = new HeatField();
        field.add(new HeatSource(0, 0, 0, 200.0, 6.0));
        assertTrue(field.temperatureAt(280.0, 1.0, 0.0, 0.0) > 280.0, "near the source it is hotter");
        assertTrue(field.temperatureAt(280.0, 400.0, 0.0, 0.0) < 280.5);
    }

    @Test
    void ambientProfileShipsWithDimensions() throws Exception {
        try (InputStream stream = FieldRulesTest.class.getResourceAsStream("/data/elesora/world/ambient.json")) {
            assertNotNull(stream, "ambient.json must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            AmbientProfile profile = AmbientProfile.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertTrue(profile.of(net.minecraft.resources.ResourceLocation.parse("minecraft:the_nether"))
                    .pressure() > 1.0);
            assertTrue(!profile.of(net.minecraft.resources.ResourceLocation.parse("minecraft:overworld"))
                    .atmosphere().isBlank());
        }
    }
}
