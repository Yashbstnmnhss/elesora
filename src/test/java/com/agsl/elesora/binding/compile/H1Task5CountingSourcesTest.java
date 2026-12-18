package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.ReactionDelta;
import com.agsl.elesora.binding.ReactionSpec;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1Task5CountingSourcesTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("h1task5", path);
    }

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static ElementTable table() {
        Element element = new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5, List.of("hard"), false);
        return new ElementTable(1234L, List.of(element));
    }

    private static Map<ElementVariantKey, Integer> keys(List<ElementCount> counts) {
        Map<ElementVariantKey, Integer> map = new TreeMap<>();
        for (ElementCount count : counts) {
            map.merge(ElementVariantKey.of(count), count.count(), Integer::sum);
        }
        return map;
    }

    @Test
    void contentCellMixtureIsRoundedEstimateAndAtomMolesIsExactInventory() {
        CompositionData heavy = species("X-1", new ElementCount(0, 1, 2));
        ContentCell trace = ContentCell.of(heavy, 0.001, 0.1);
        assertEquals(0.002, trace.atomMoles().get(new ElementVariantKey(0, 1)), 1.0e-12);
        List<ElementCount> view = trace.mixture();
        assertEquals(1, view.size());
        assertEquals(1, view.getFirst().count());
    }

    @Test
    void candidateCoverageIsVariantBlindEstimate() throws Exception {
        Method method = Conservation.class.getDeclaredMethod("coverage", List.class, Map.class);
        method.setAccessible(true);
        List<ElementCount> base = List.of(new ElementCount(0, 7, 2));
        Map<Integer, Double> mixture = Map.of(0, 1.0);
        double value = (double) method.invoke(null, base, mixture);
        assertEquals(1.0, value, 1.0e-12);
    }

    @Test
    void reactionDeltaPreservesNonPrimaryVariant() {
        List<ElementCount> base = List.of(new ElementCount(0, 7, 2));
        ReactionSpec spec = new ReactionSpec(id("reaction"), id("base"), id("product"),
                Map.of(), null, "reaction");
        List<ElementCount> result = ReactionDelta.apply(table(), base, spec);
        assertEquals(List.of(new ElementCount(0, 7, 1)), result);
    }

    @Test
    void gasFormulaParseAlwaysBuildsMainVariant() {
        ElementTable table = table();
        String formula = GasSubstance.of(table, List.of(new ElementCount(0, 7, 2))).formula();
        assertEquals("X2", formula);
        List<ElementCount> parsed = GasFormula.parse(table, formula);
        assertEquals(List.of(new ElementCount(0, 0, 2)), parsed);
    }

    @Test
    void nonPrimaryVariantAlloyKeepsVariantAcrossRealSolveViews() {
        CompositionData main = species("X", new ElementCount(0, 0, 2));
        CompositionData heavy = species("X-1", new ElementCount(0, 7, 2));
        ContentCell cell = new ContentCell(1.0, Map.of(main, 1.0, heavy, 2.0), 300.0);
        Map<ElementVariantKey, Double> before = cell.atomMoles();
        assertEquals(2.0, before.get(new ElementVariantKey(0, 0)), 1.0e-12);
        assertEquals(4.0, before.get(new ElementVariantKey(0, 7)), 1.0e-12);

        List<ElementCount> view = cell.mixture();
        assertTrue(keys(view).keySet().containsAll(before.keySet()));

        Map<ElementVariantKey, Integer> integerBefore = new TreeMap<>();
        before.forEach((key, value) -> integerBefore.put(key, (int) Math.round(value)));
        List<ElementCount> solved = Conservation.reduceVariants(integerBefore);
        Map<ElementVariantKey, Integer> after = keys(solved);
        assertTrue(after.keySet().containsAll(before.keySet()));
        assertEquals(1, after.get(new ElementVariantKey(0, 0)));
        assertEquals(2, after.get(new ElementVariantKey(0, 7)));
        assertTrue(heavy.identity().structureHash().isEmpty());
    }

    @Test
    void compositePartKeepsNonPrimaryVariantThroughRealSolveFinalization() {
        Map<ElementVariantKey, Integer> parts = new TreeMap<>();
        parts.merge(new ElementVariantKey(0, 0), 2, Integer::sum);
        parts.merge(new ElementVariantKey(1, 7), 4, Integer::sum);
        List<ElementCount> solved = Conservation.reduceVariants(parts);
        Map<ElementVariantKey, Integer> after = keys(solved);
        assertTrue(after.keySet().containsAll(parts.keySet()));
        assertEquals(1, after.get(new ElementVariantKey(0, 0)));
        assertEquals(2, after.get(new ElementVariantKey(1, 7)));
    }
}
