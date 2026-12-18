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
    void sameElementTwoVariantsKeepTheirVariantIdentities() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 1),
                new ElementCount(0, 7, 2),
                new ElementCount(1, 0, 2));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertTrue(result.contains(new ElementCount(0, 7, 2)),
                "variant 7 must survive the reaction delta apply path");
        assertEquals(3, result.size());
        assertEquals(1, result.stream().filter(count -> count.elementIndex() == 0
                && count.variantId() == 0).findFirst().orElseThrow().count());
        assertEquals(2, result.stream().filter(count -> count.elementIndex() == 1
                && count.variantId() == 0).findFirst().orElseThrow().count());
    }

    @Test
    void sameElementTwoVariantsWithEqualCountsStayDistinct() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 1),
                new ElementCount(0, 7, 1));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(2, result.size());
        assertTrue(result.contains(new ElementCount(0, 0, 1)));
        assertTrue(result.contains(new ElementCount(0, 7, 1)),
                "two distinct variant identities must not collapse into one main-variant atom");
    }

    @Test
    void mediumWithNonPrimaryVariantKeepsItsVariants() {
        ResourceLocation mediumItem = id("medium_variant");
        CompositionStore.put(mediumItem,
                List.of(new ElementCount(0, 7, 2), new ElementCount(1, 7, 3)));
        MediumHolder.set(List.of(new MediumSpec("medium", "role", mediumItem.toString())));
        List<ElementCount> result = ReactionDelta.apply(table(), List.of(),
                spec(Map.of("medium", 2.0)));
        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(count -> count.elementIndex() == 0 && count.count() == 2));
        assertTrue(result.stream().anyMatch(count -> count.elementIndex() == 1 && count.count() == 3));
    }

    @Test
    void mediumVariantAddedToBaseVariantKeepsBoth() {
        ResourceLocation mediumItem = id("medium_second");
        CompositionStore.put(mediumItem, List.of(new ElementCount(1, 7, 2)));
        MediumHolder.set(List.of(new MediumSpec("medium", "role", mediumItem.toString())));
        List<ElementCount> base = List.of(new ElementCount(0, 7, 2));
        List<ElementCount> result = ReactionDelta.apply(table(), base,
                spec(Map.of("medium", 1.0)));
        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(count -> count.elementIndex() == 0 && count.count() == 1));
        assertTrue(result.stream().anyMatch(count -> count.elementIndex() == 1 && count.count() == 1));
    }

    @Test
    void commonFactorIsDividedAcrossAllCounts() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 4),
                new ElementCount(1, 0, 6));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(1, 0, 3)), result);
    }

    @Test
    void coprimeCountsAreNotReduced() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 0, 4),
                new ElementCount(1, 0, 7));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(List.of(new ElementCount(0, 0, 4), new ElementCount(1, 0, 7)), result);
    }

    @Test
    void commonFactorReductionKeepsVariants() {
        List<ElementCount> base = List.of(
                new ElementCount(0, 7, 4),
                new ElementCount(1, 7, 6));
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec(Map.of()));
        assertEquals(2, result.size());
        assertTrue(result.contains(new ElementCount(0, 7, 2)),
                "reduction divides counts but must not overwrite variant 7");
        assertTrue(result.contains(new ElementCount(1, 7, 3)));
    }
}
