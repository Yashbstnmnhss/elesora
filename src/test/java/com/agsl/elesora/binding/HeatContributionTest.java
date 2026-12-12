package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.BindingSolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.container.HeatSpec;

class HeatContributionTest {
    private static JsonElement num(double value) {
        return new JsonPrimitive(value);
    }

    private static ContributionSpec heat(String id, String block, String mode, boolean alwaysActive,
                                         Map<String, String> state, double power, double falloff) {
        return new ContributionSpec(id, "elesora:heat", "", List.of(block), state, mode, alwaysActive,
                Map.of("power", num(power), "falloff", num(falloff)));
    }

    private static HeatSpec resolve(List<ContributionSpec> contributions, String blockId,
                                    Map<String, String> state) {
        return BindingSolver.heatFrom(contributions, blockId, tag -> false, state::get);
    }

    @Test
    void reservoirAlwaysHeats() {
        HeatSpec spec = resolve(List.of(heat("a", "minecraft:lava", "reservoir", false, Map.of(), 200, 6)),
                "minecraft:lava", Map.of());
        assertNotNull(spec);
        assertEquals(200.0, spec.power(), 0.001);
        assertEquals(6.0, spec.falloff(), 0.001);
    }

    @Test
    void processNeedsActiveState() {
        List<ContributionSpec> contributions = List.of(
                heat("burner", "elesora:test_burner", "process", false, Map.of("lit", "true"), 40, 1.8));
        assertNotNull(resolve(contributions, "elesora:test_burner", Map.of("lit", "true")),
                "active burner must heat");
        assertNull(resolve(contributions, "elesora:test_burner", Map.of("lit", "false")),
                "idle burner must not heat");
        assertNull(resolve(contributions, "elesora:test_burner", Map.of()),
                "missing state must not heat");
    }

    @Test
    void atLeastOneFireTorchIsAlwaysActive() {
        ContributionSpec fire = heat("fire", "minecraft:fire", "process", true, Map.of(), 90, 2.5);
        assertNotNull(resolve(List.of(fire), "minecraft:fire", Map.of()),
                "a burning block heats even without a state property");
    }

    @Test
    void multipleMatchesTakeStrongest() {
        List<ContributionSpec> contributions = List.of(
                heat("weak", "elesora:test_burner", "process", false, Map.of("lit", "true"), 40, 1.8),
                heat("strong", "elesora:test_burner", "process", false, Map.of("lit", "true"), 55, 2.0));
        HeatSpec spec = resolve(contributions, "elesora:test_burner", Map.of("lit", "true"));
        assertNotNull(spec);
        assertEquals(55.0, spec.power(), 0.001);
        assertEquals(2.0, spec.falloff(), 0.001);
    }

    @Test
    void outputsSupportNumberProviders() {
        ResourceLocation lava = ResourceLocation.parse("minecraft:lava");
        ContributionSpec spec = new ContributionSpec("p", "elesora:heat", "", List.of("minecraft:lava"),
                Map.of(), "reservoir", false, Map.of(
                        "power", JsonParser.parseString(
                                "{ \"type\": \"uniform\", \"min\": 10, \"max\": 20, \"salt\": \"heat\" }"),
                        "falloff", num(2.0)));
        double first = spec.output("power", lava);
        double second = spec.output("power", lava);
        assertEquals(first, second);
        assertTrue(first >= 10.0 && first <= 20.0);
        assertEquals(2.0, spec.output("falloff", lava), 1.0e-9);
    }

    @Test
    void unknownBlockHasNoHeat() {
        List<ContributionSpec> contributions = List.of(
                heat("a", "minecraft:lava", "reservoir", false, Map.of(), 200, 6));
        assertNull(resolve(contributions, "minecraft:stone", Map.of()));
    }

    @Test
    void nonHeatContributionsAreIgnored() {
        ContributionSpec light = new ContributionSpec("l", "elesora:light", "",
                List.of("minecraft:torch"), Map.of(), "process", true, Map.of("power", num(14.0)));
        assertNull(resolve(List.of(light), "minecraft:torch", Map.of()));
    }
}
