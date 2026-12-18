package com.agsl.elesora.binding;

import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbAlloyBundleTest {
    private static final double EPS = 1.0e-9;
    private static final String SCRAP = "minecraft:netherite_scrap";
    private static final String GOLD = "minecraft:gold_ingot";
    private static final String SCRAP_ENTRY = "{\"item\":\"minecraft:netherite_scrap\",\"count\":";
    private static final String GOLD_ENTRY = "{\"item\":\"minecraft:gold_ingot\",\"count\":";

    @AfterEach
    void reset() {
        ColorRules.set(Map.of());
        CompositionStore.clear();
    }

    private static AlloySpec decode(String id, String... components) {
        String joined = String.join(",", components);
        return AlloySpec.decode(JsonParser.parseString(
                "{\"id\":\"" + id + "\",\"components\":[" + joined + "]}")).getOrThrow();
    }

    private static String scrap(int count) {
        return SCRAP_ENTRY + count + "}";
    }

    private static String gold(int count) {
        return GOLD_ENTRY + count + "}";
    }

    @Test
    void mixedRatioNormalizesAndConservesCounts() {
        AlloySpec alloy = decode("elesora:test_alloy", scrap(3), gold(1));
        Bundle bundle = alloy.bundle();
        Map<String, Integer> parts = alloy.parts();

        assertEquals(2, bundle.fractions().size());
        assertEquals(0.75, bundle.fractionOf(SCRAP), EPS);
        assertEquals(0.25, bundle.fractionOf(GOLD), EPS);
        assertEquals(1.0, bundle.fractions().values().stream()
                .mapToDouble(Double::doubleValue).sum(), EPS);
        assertEquals(4, alloy.totalCount());
        assertEquals(Map.of(SCRAP, 3, GOLD, 1), parts);
        assertEquals(parts.keySet(), bundle.fractions().keySet());

        for (Map.Entry<String, Integer> entry : parts.entrySet()) {
            assertEquals(entry.getValue().doubleValue(),
                    bundle.fractionOf(entry.getKey()) * alloy.totalCount(), EPS);
        }

        AlloySpec scaled = decode("elesora:test_alloy", scrap(6), gold(2));
        assertEquals(bundle, scaled.bundle());
        assertEquals(8, scaled.totalCount());
        assertEquals(Map.of(SCRAP, 6, GOLD, 2), scaled.parts());

        double expectedMass = 3 * 18.0 + 1 * 19.3;
        assertEquals(expectedMass, alloy.mass(id -> SCRAP.equals(id.toString()) ? 18.0 : 19.3), EPS);
        assertEquals(expectedMass * 2.0,
                scaled.mass(id -> SCRAP.equals(id.toString()) ? 18.0 : 19.3), EPS);
    }

    @Test
    void alloyStaysABundleWithoutFixedAlloyPrimitive() {
        AlloySpec alloy = decode("elesora:test_alloy", scrap(3), gold(1));
        Bundle bundle = alloy.bundle();

        assertFalse(bundle.single());
        assertTrue(bundle.fractions().containsKey(SCRAP));
        assertTrue(bundle.fractions().containsKey(GOLD));
        assertFalse(bundle.fractions().containsKey("elesora:test_alloy"));
        assertTrue(Arrays.stream(Primitive.Kind.values())
                .noneMatch(kind -> kind.name().equals("ALLOY")));
    }

    @Test
    void repeatedAndPermutedInputsKeepBundleIdentityAndOrder() {
        AlloySpec baseline = decode("elesora:test_alloy", scrap(3), gold(1));
        AlloySpec repeated = decode("elesora:test_alloy", scrap(3), gold(1));
        AlloySpec permuted = decode("elesora:test_alloy", gold(1), scrap(3));
        AlloySpec split = decode("elesora:test_alloy", scrap(1), gold(1), scrap(2));

        assertEquals(baseline, repeated);
        List<Map.Entry<String, Double>> expectedOrder = new ArrayList<>(baseline.bundle().fractions().entrySet());
        for (AlloySpec candidate : List.of(permuted, split)) {
            assertEquals(baseline.id(), candidate.id());
            assertEquals(baseline.role(), candidate.role());
            assertEquals(baseline.totalCount(), candidate.totalCount());
            assertEquals(baseline.parts(), candidate.parts());
            assertEquals(baseline.bundle(), candidate.bundle());
            assertEquals(baseline.bundle().hashCode(), candidate.bundle().hashCode());
            assertEquals(expectedOrder, new ArrayList<>(candidate.bundle().fractions().entrySet()));
            assertEquals(baseline.mass(id -> SCRAP.equals(id.toString()) ? 18.0 : 19.3),
                    candidate.mass(id -> SCRAP.equals(id.toString()) ? 18.0 : 19.3), EPS);
        }

        List<AlloySpec> previous = AlloyHolder.all();
        try {
            AlloyHolder.set(List.of(baseline));
            Bundle first = AlloyHolder.bundleOf(baseline.id());
            AlloyHolder.set(List.of(permuted));
            Bundle second = AlloyHolder.bundleOf(permuted.id());
            assertEquals(first, second);
            assertEquals(baseline.bundle(), second);
        } finally {
            AlloyHolder.set(previous);
        }
    }

    @Test
    void displayColorDoesNotBecomeAlloyIdentity() {
        ResourceLocation scrapId = ResourceLocation.parse(SCRAP);
        ResourceLocation goldId = ResourceLocation.parse(GOLD);
        AlloySpec mixed = decode("elesora:test_alloy", scrap(3), gold(1));
        AlloySpec inverse = decode("elesora:test_alloy_alt", scrap(1), gold(3));
        Bundle baseline = mixed.bundle();

        ColorRules.set(Map.of("gold", "#336699", "netherite", "#336699"));
        assertEquals(0x336699, ColorRules.colorOf(goldId));
        assertEquals(ColorRules.colorOf(goldId), ColorRules.colorOf(scrapId));
        assertEquals(baseline, mixed.bundle());
        assertNotEquals(mixed.bundle(), inverse.bundle());

        ColorRules.set(Map.of("gold", "#112233", "netherite", "#AABBCC"));
        assertNotEquals(ColorRules.colorOf(goldId), ColorRules.colorOf(scrapId));
        assertEquals(baseline, mixed.bundle());
        assertEquals(Map.of(SCRAP, 3, GOLD, 1), mixed.parts());

        ResourceLocation mixedId = ResourceLocation.parse("elesora:test_alloy");
        ResourceLocation inverseId = ResourceLocation.parse("elesora:test_alloy_alt");
        CompositionStore.put(mixedId, List.of(new ElementCount(0, 3), new ElementCount(1, 1)));
        CompositionStore.put(inverseId, List.of(new ElementCount(0, 1), new ElementCount(1, 3)));
        ColorRules.set(Map.of("test", "#336699"));
        assertEquals(ColorRules.colorOf(mixedId), ColorRules.colorOf(inverseId));
        String identity = MaterialIdentity.of(mixedId);
        assertNotEquals(identity, MaterialIdentity.of(inverseId));
        ColorRules.set(Map.of("test", "#FF0000"));
        assertEquals(identity, MaterialIdentity.of(mixedId));
    }
}
