package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.EnchantView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnchantProjectionTest {
    private static final Path RULES = Path.of("src/main/resources/data/elesora/rules/enchant.json");
    private static final ResourceLocation TARGET = ResourceLocation.parse("test:sword");

    @AfterEach
    void clearSnapshot() {
        CompositionStore.clear();
    }

    private static EnchantRules rules() throws IOException {
        return EnchantRules.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString(Files.readString(RULES, StandardCharsets.UTF_8)))
                .getOrThrow();
    }

    private static ElementTable table() {
        Element low = new Element(0, 1, 1, "A", "alpha", 1, 0.0, 0.0, 0.0, 0.0, List.of(), false);
        Element high = new Element(1, 1, 2, "B", "beta", 1, 0.0, 0.0, 1.0, 0.0, List.of(), false);
        return new ElementTable(11L, List.of(low, high));
    }

    private static Binding binding() {
        CompositionStore.put(TARGET, List.of(ElementCount.of(0, 1)));
        return Binding.of(TARGET, "test", Bundle.of("test:base", 1.0), "A", 1.0, List.of());
    }

    @Test
    void enchantIsNotACompositionKey() throws IOException {
        EnchantRules rules = rules();
        ElementTable table = table();
        Binding binding = binding();
        Map<ResourceLocation, Integer> plain = Map.of();
        Map<ResourceLocation, Integer> enchanted = Map.of(ResourceLocation.parse("test:edge"), 5);

        EnchantView.Projection before = EnchantView.project(
                table, binding, StructureKind.SINGLE_CRYSTAL, plain, 0, rules);
        EnchantView.Projection after = EnchantView.project(
                table, binding, StructureKind.SINGLE_CRYSTAL, enchanted, 3, rules);

        assertEquals(before.composition(), after.composition());
        assertEquals(binding.composition(), after.composition());
        assertFalse(after.composition().fractions().containsKey("enchantment"));
        assertNotEquals(before.levels(), after.levels());
    }

    @Test
    void vanillaLevelsAndEffectsAreReadOnly() throws IOException {
        EnchantRules rules = rules();
        Map<ResourceLocation, Integer> input = new TreeMap<>();
        input.put(ResourceLocation.parse("minecraft:sharpness"), 3);
        input.put(ResourceLocation.parse("minecraft:unbreaking"), 1);
        Map<ResourceLocation, Integer> snapshot = new TreeMap<>(input);

        EnchantView.Projection projection = EnchantView.project(
                table(), binding(), StructureKind.POLYCRYSTAL, input, 2, rules);

        assertEquals(snapshot, input);
        assertEquals(4, projection.levels());
        assertEquals(2, projection.fatigue());
        assertTrue(projection.attributes().contains("edge"));
        assertTrue(projection.attributes().contains("toughness"));
        assertEquals(rules.unknown(), rules.attribute("test:absent"));
    }

    @Test
    void capacityIsProjectedFromStructureAxes() throws IOException {
        EnchantRules rules = rules();
        EnchantView.Axes axes = EnchantView.axes(
                table(), binding(), StructureKind.SINGLE_CRYSTAL, rules);

        assertEquals(1.0, axes.crystallinity(), 1e-9);
        assertEquals(1.0, axes.purity(), 1e-9);
        assertEquals(1.0, axes.latticeOrder(), 1e-9);
        assertEquals(1.0, EnchantView.capacity(axes, rules), 1e-9);
    }

    @Test
    void vanillaAnchorConflictWarnsWithoutOverwriting() throws IOException {
        EnchantRules rules = rules();
        List<String> warnings = EnchantView.compatibilityWarnings(TARGET, 4, 1.0, rules);

        assertFalse(warnings.isEmpty());
        assertTrue(warnings.get(0).contains("enchantable=4"));
        assertTrue(EnchantView.compatibilityWarnings(TARGET, 20, 1.0, rules).isEmpty());
    }
}
