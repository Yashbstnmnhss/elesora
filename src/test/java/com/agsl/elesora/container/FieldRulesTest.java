package com.agsl.elesora.container;

import com.agsl.elesora.binding.ContributionSpec;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ThermoRulesExtension.class)
class FieldRulesTest {
    private static List<ContributionSpec> shippedHeat() throws Exception {
        URL url = FieldRulesTest.class.getResource("/data/elesora/binding");
        assertNotNull(url, "binding rules must ship with the mod");
        Path root = Paths.get(url.toURI());
        List<ContributionSpec> contributions = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .filter(path -> path.getParent() != null
                            && "heat".equals(path.getParent().getFileName().toString()))
                    .forEach(path -> {
                        try (InputStream stream = Files.newInputStream(path)) {
                            JsonElement json = JsonParser.parseReader(
                                    new InputStreamReader(stream, StandardCharsets.UTF_8));
                            contributions.add(ContributionSpec.decode(json).result().orElseThrow());
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    });
        }
        return contributions;
    }

    @Test
    void heatComesFromContributions() throws Exception {
        List<ContributionSpec> contributions = shippedHeat();
        assertTrue(contributions.size() >= 4, "expected a usable heat set");
        ResourceLocation lavaId = ResourceLocation.parse("minecraft:lava");
        ContributionSpec lava = contributions.stream()
                .filter(c -> c.id().endsWith("heat_lava")).findFirst().orElseThrow();
        assertTrue(lava.output("power", lavaId) >= 150.0, "lava is the strongest reservoir");
        assertTrue(lava.output("falloff", lavaId) > 4.0, "lava heat reaches further");
        assertFalse(lava.process(), "lava is a reservoir, not a process");
    }

    @Test
    void containersAreNotHeatContributions() throws Exception {
        List<ContributionSpec> contributions = shippedHeat();
        boolean containerPresent = contributions.stream()
                .anyMatch(c -> c.blocks().stream().anyMatch(b ->
                        b.contains("furnace") || b.contains("campfire")));
        assertFalse(containerPresent, "containers must emit heat from their system state, not from a block table");
    }

    @Test
    void decayIsConfigurable() {
        GasGrid slow = new GasGrid();
        GasGrid fast = new GasGrid();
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
        try (InputStream stream = FieldRulesTest.class.getResourceAsStream("/data/elesora/rules/ambient.json")) {
            assertNotNull(stream, "ambient.json must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            AmbientProfile profile = AmbientProfile.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertTrue(profile.of(ResourceLocation.parse("minecraft:the_nether")).pressure() > 1.0);
            assertFalse(profile.of(ResourceLocation.parse("minecraft:overworld")).atmosphere().isBlank());
        }
    }
}
