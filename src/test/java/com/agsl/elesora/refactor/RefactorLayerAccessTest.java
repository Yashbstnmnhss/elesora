package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager.LayerAccess;
import com.agsl.elesora.materialize.liquid.PhaseDistribution;
import com.agsl.elesora.materialize.liquid.PhaseDistribution.Phase;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorLayerAccessTest {
    private static final double TOL = 1.0e-9;

    @Test
    void upperLayerExhaustedContinuesOnlyWithPermission() {
        ElementTable table = table();
        List<Phase> phases = PhaseDistribution.of(table, layered(table)).phases();
        assertEquals(2, phases.size());
        int surface = phases.size() - 1;

        List<LayerAccess> single = LiquidFieldManager.planLayerAccess(phases, 0.0, 1.0, false);
        assertEquals(1, single.size(), "default take must stay on one layer");
        assertEquals(surface, single.get(0).index(), "surface layer must mask the buried layer");
        assertEquals(phases.get(surface).volume(), single.get(0).volume(), TOL);
        assertEquals(phases.get(surface).amounts().keySet(), single.get(0).amounts().keySet());

        List<LayerAccess> continued = LiquidFieldManager.planLayerAccess(phases, 0.0, 1.0, true);
        assertEquals(2, continued.size(), "permission allows exactly one deeper step here");
        assertEquals(surface, continued.get(0).index());
        assertEquals(0, continued.get(1).index());
        assertEquals(phases.get(surface).volume(), continued.get(0).volume(), TOL,
                "deeper layer is reachable only after the upper layer is fully taken");
        assertEquals(phases.get(0).volume(), continued.get(1).volume(), TOL);
        assertEquals(totalVolume(phases), accessVolume(continued), TOL);
        System.out.println("exhaust: surfaceIndex=" + surface
                + " surfaceVolume=" + phases.get(surface).volume()
                + " buriedVolume=" + phases.get(0).volume()
                + " singleSize=" + single.size() + " continuedSize=" + continued.size());
    }

    @Test
    void densityOrderFollowsTheLayeringResult() {
        CompositionData lowPolar = species(0, 2);
        CompositionData highPolar = mixed(0, 2);

        ElementTable heavyFirst = tableWithCohesion(2.0, 8.0);
        List<Phase> first = PhaseDistribution.of(heavyFirst, layered(heavyFirst)).phases();
        ElementTable heavySecond = tableWithCohesion(8.0, 2.0);
        List<Phase> second = PhaseDistribution.of(heavySecond, layered(heavySecond)).phases();
        assertEquals(2, first.size());
        assertEquals(2, second.size());

        String surfaceFirst = surfaceSpecies(first, lowPolar, highPolar);
        String surfaceSecond = surfaceSpecies(second, lowPolar, highPolar);
        System.out.println("density: firstSurface=" + surfaceFirst
                + " secondSurface=" + surfaceSecond
                + " firstDensities=" + densities(first)
                + " secondDensities=" + densities(second));

        assertFalse(surfaceFirst.equals(surfaceSecond),
                "swapping the density order must swap which species sits on the surface");
        assertTrue(surfaceFirst.equals(lowPolar.canonicalKey())
                || surfaceFirst.equals(highPolar.canonicalKey()));
        assertTrue(surfaceSecond.equals(lowPolar.canonicalKey())
                || surfaceSecond.equals(highPolar.canonicalKey()));
    }

    @Test
    void emptyLayerIsSkipped() {
        CompositionData topSpecies = species(0, 2);
        CompositionData bottomSpecies = species(1, 2);
        Phase top = new Phase(0.0, Map.of(topSpecies, 1.0), 1.0, 0.3, 1.0);
        Phase empty = new Phase(0.5, Map.of(), 0.0, 0.0, 0.0);
        Phase bottom = new Phase(0.8, Map.of(bottomSpecies, 1.0), 1.0, 0.7, 2.0);
        List<Phase> phases = List.of(bottom, empty, top);

        List<LayerAccess> plan = LiquidFieldManager.planLayerAccess(phases, 0.0, 1.0, true);
        assertEquals(2, plan.size());
        assertEquals(2, plan.get(0).index());
        assertEquals(0, plan.get(1).index());
        assertFalse(plan.stream().anyMatch(access -> access.index() == 1),
                "a zero-volume layer must never produce an access");
        assertEquals(0.3, plan.get(0).volume(), TOL);
        assertEquals(0.7, plan.get(1).volume(), TOL);
        assertEquals(1.0, accessVolume(plan), TOL);
        System.out.println("empty: phases=" + phases.size() + " planIndices="
                + plan.stream().map(LayerAccess::index).toList());
    }

    @Test
    void insufficientCapacityClampsWithoutOverTake() {
        CompositionData topSpecies = species(0, 2);
        CompositionData bottomSpecies = species(1, 2);
        Phase top = new Phase(0.0, Map.of(topSpecies, 2.0), 2.0, 0.35, 1.0);
        Phase bottom = new Phase(0.8, Map.of(bottomSpecies, 2.0), 2.0, 0.25, 2.0);
        List<Phase> phases = List.of(bottom, top);

        List<LayerAccess> single = LiquidFieldManager.planLayerAccess(phases, 0.0, 2.0, false);
        assertEquals(1, single.size());
        assertEquals(0.35, single.get(0).volume(), TOL,
                "without permission a full-bottle request stops at the surface layer");

        List<LayerAccess> plan = LiquidFieldManager.planLayerAccess(phases, 0.0, 2.0, true);
        assertEquals(2, plan.size());
        assertEquals(0.6, accessVolume(plan), TOL, "take cannot exceed available volume");
        for (LayerAccess access : plan) {
            Phase phase = phases.get(access.index());
            assertTrue(access.volume() <= phase.volume() + TOL);
            for (Map.Entry<CompositionData, Double> entry : access.amounts().entrySet()) {
                assertTrue(entry.getValue() <= phase.amounts().getOrDefault(entry.getKey(), 0.0) + TOL);
            }
        }
        assertEquals(4.0, plan.stream().mapToDouble(access -> access.amounts().values().stream()
                .mapToDouble(Double::doubleValue).sum()).sum(), TOL);
        System.out.println("capacity: requested=2.0 available=" + totalVolume(phases)
                + " taken=" + accessVolume(plan));
    }

    private static ContentCell layered(ElementTable table) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(species(0, 2), 1.0);
        moles.put(mixed(0, 2), 1.0);
        return new ContentCell(1.0, moles, 300.0);
    }

    private static String surfaceSpecies(List<Phase> phases, CompositionData first,
                                         CompositionData second) {
        List<LayerAccess> plan = LiquidFieldManager.planLayerAccess(phases, 0.0, 1.0, false);
        assertEquals(1, plan.size());
        Phase surface = phases.get(plan.get(0).index());
        assertEquals(minDensity(phases), surface.density(), TOL,
                "reachable layer must be the least dense phase of the given stack");
        return surface.signature();
    }

    private static double minDensity(List<Phase> phases) {
        return phases.stream().mapToDouble(Phase::density).min().orElseThrow();
    }

    private static List<Double> densities(List<Phase> phases) {
        return phases.stream().map(Phase::density).toList();
    }

    private static double totalVolume(List<Phase> phases) {
        return phases.stream().mapToDouble(Phase::volume).sum();
    }

    private static double accessVolume(List<LayerAccess> accesses) {
        return accesses.stream().mapToDouble(LayerAccess::volume).sum();
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 2.0, 4, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, atanh(0.4), 2.0, 6, 3.0, List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, atanh(0.8), 8.0, 8, 3.0, List.of(), false)));
    }

    private static ElementTable tableWithCohesion(double first, double second) {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, first, 4, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, atanh(0.4), 2.0, 6, 3.0, List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, atanh(0.8), second, 8, 3.0, List.of(), false)));
    }

    private static CompositionData mixed(int first, int second) {
        return new CompositionData("XY", List.of(new ElementCount(first, 1),
                new ElementCount(second, 1)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    private static double atanh(double value) {
        return 0.5 * Math.log((1.0 + value) / (1.0 - value));
    }
}
