package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.ReactionDelta;
import com.agsl.elesora.binding.ReactionSpec;
import com.agsl.elesora.binding.medium.MediumHolder;
import com.agsl.elesora.binding.medium.MediumSpec;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1R7ReactionDeltaIdentityTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("h1r7rdelta", path);
    }

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(9182L, List.of(first, second));
    }

    private static ReactionSpec spec(Map<String, Double> add) {
        return new ReactionSpec(id("reaction"), id("base"), id("product"),
                add, null, "reaction");
    }

    @AfterEach
    void clearGlobals() {
        MediumHolder.clear();
        CompositionStore.clear();
    }

    @Test
    void sameElementTwoVariantsMergeTheirCountsAndLoseBothVariantIdentities() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 1),
                new ElementCount(0, 7, 2),
                new ElementCount(1, 0, 2));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 3), new ElementCount(1, 0, 2)), result);
        assertEquals(2, result.size());
        assertEquals(3, result.get(0).count());
        assertEquals(0, result.get(0).variantId());
        assertEquals(2, result.get(1).count());
        assertEquals(0, result.get(1).variantId());
        assertFalse(result.stream().anyMatch(count -> count.variantId() == 7),
                "minimal counterexample: input (0,7,2) loses variant 7, output keeps only main variant");
    }

    @Test
    void sameElementTwoVariantsWithEqualCountsReduceToSingleMainAtom() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 1),
                new ElementCount(0, 7, 1));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 1)), result);
        assertEquals(1, result.size());
        assertEquals(1, result.getFirst().count());
        assertEquals(0, result.getFirst().variantId());
        assertFalse(result.stream().anyMatch(count -> count.variantId() == 7),
                "minimal counterexample: two distinct variant identities collapse to one main-variant atom");
    }

    @Test
    void mediumWithNonPrimaryVariantIsReducedToMainVariants() {
        ResourceLocation mediumItem = id("medium_variant");
        CompositionStore.put(mediumItem,
                List.of(new ElementCount(0, 7, 2), new ElementCount(1, 7, 3)));
        MediumHolder.set(List.of(new MediumSpec("medium", "role", mediumItem.toString())));
        List<ElementCount> result = ReactionDelta.apply(table(), List.of(),
                spec(Map.of("medium", 2.0)));
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(1, 0, 3)), result);
        assertEquals(2, result.size());
        assertEquals(2, result.get(0).count());
        assertEquals(0, result.get(0).variantId());
        assertEquals(3, result.get(1).count());
        assertEquals(0, result.get(1).variantId());
        assertFalse(result.stream().anyMatch(count -> count.variantId() == 7),
                "minimal counterexample: medium composition (0,7,2),(1,7,3) loses both variants");
    }

    @Test
    void mediumVariantAddedToBaseVariantIsCollapsedIntoMainVariant() {
        ResourceLocation mediumItem = id("medium_second");
        CompositionStore.put(mediumItem, List.of(new ElementCount(1, 7, 2)));
        MediumHolder.set(List.of(new MediumSpec("medium", "role", mediumItem.toString())));
        List<ElementCount> base = List.of(new ElementCount(0, 7, 2));
        List<ElementCount> result = ReactionDelta.apply(table(), base,
                spec(Map.of("medium", 1.0)));
        assertEquals(List.of(new ElementCount(0, 0, 1), new ElementCount(1, 0, 1)), result);
        assertEquals(2, result.size());
        assertEquals(0, result.get(0).variantId());
        assertEquals(1, result.get(0).count());
        assertEquals(0, result.get(1).variantId());
        assertEquals(1, result.get(1).count());
        assertTrue(result.stream().allMatch(ElementCount::mainVariant),
                "minimal counterexample: base and medium both carried variant 7, neither survives");
    }

    @Test
    void commonFactorIsDividedAcrossAllCounts() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 4),
                new ElementCount(1, 0, 6));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(1, 0, 3)), result);
        assertEquals(2, result.size());
        assertEquals(2, result.get(0).count());
        assertEquals(3, result.get(1).count());
        assertTrue(result.stream().allMatch(ElementCount::mainVariant));
    }

    @Test
    void coprimeCountsAreNotReduced() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 4),
                new ElementCount(1, 0, 7));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 4), new ElementCount(1, 0, 7)), result);
        assertEquals(4, result.get(0).count());
        assertEquals(7, result.get(1).count());
    }

    @Test
    void commonFactorReductionAlsoDropsVariants() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 7, 4),
                new ElementCount(1, 7, 6));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(1, 0, 3)), result);
        assertEquals(2, result.get(0).count());
        assertEquals(3, result.get(1).count());
        assertFalse(result.stream().anyMatch(count -> count.variantId() == 7),
                "minimal counterexample: reduction divides counts but overwrites variant 7 with main variant");
    }
}
