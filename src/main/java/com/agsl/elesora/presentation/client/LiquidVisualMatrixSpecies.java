package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.Solubility;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class LiquidVisualMatrixSpecies {
    private LiquidVisualMatrixSpecies() {
    }

    record Selection(CompositionData immiscibleA, CompositionData immiscibleB,
                     CompositionData chainA, CompositionData chainB, CompositionData chainC,
                     CompositionData miscibleA, CompositionData miscibleB,
                     CompositionData outsider, boolean fallback, int poolSize) {
        boolean supports(LiquidVisualMatrixPlan.Sample sample) {
            return switch (sample) {
                case A_IMMISCIBLE, C_LOW_VOLUME, D_STAIRS ->
                        immiscibleA != null && immiscibleB != null;
                case B_CHAIN -> chainA != null && chainB != null && chainC != null;
                case E_MIXED -> miscibleA != null && miscibleB != null && outsider != null;
                case STAIRS, SLAB, FENCE, WALL, PANE, TRAPDOOR_CLOSED, TRAPDOOR_OPEN,
                     DOOR_OPEN, CARPET, AIR, SOLID -> immiscibleA != null;
            };
        }

        boolean complete() {
            for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.Sample.values()) {
                if (!supports(sample)) {
                    return false;
                }
            }
            return true;
        }

        String describe() {
            return "immiscible=(" + formula(immiscibleA) + "," + formula(immiscibleB)
                    + ") chain=(" + formula(chainA) + "," + formula(chainB) + ","
                    + formula(chainC) + ") miscible=(" + formula(miscibleA) + ","
                    + formula(miscibleB) + ") outsider=" + formula(outsider);
        }

        private static String formula(CompositionData species) {
            return species == null ? "none" : species.formula();
        }
    }

    private record Pool(Map<CompositionData, Double> polarity,
                        List<CompositionData> ordered) {
    }

    static Selection choose(ElementTable table) {
        double limit = FluidRules.get().mixing().polarityGap();
        Pool primary = pool(table, false);
        Selection selection = select(primary, limit, false);
        if (selection.complete()) {
            return selection;
        }
        Pool fallback = pool(table, true);
        return select(fallback, limit, true);
    }

    private static Pool pool(ElementTable table, boolean includeSingles) {
        List<Element> elements = new ArrayList<>(table.elements());
        elements.sort(Comparator.comparingInt(Element::index));
        Map<CompositionData, Double> polarity = new LinkedHashMap<>();
        for (int first = 0; first < elements.size(); first++) {
            for (int second = first + 1; second < elements.size(); second++) {
                int left = elements.get(first).index();
                int right = elements.get(second).index();
                add(table, polarity, new ElementCount(left, 2), new ElementCount(right, 1));
                add(table, polarity, new ElementCount(left, 1), new ElementCount(right, 2));
                add(table, polarity, new ElementCount(left, 2), new ElementCount(right, 2));
            }
        }
        List<Element> byAffinity = new ArrayList<>(elements);
        byAffinity.sort(Comparator.comparingDouble(Element::affinity)
                .thenComparingInt(Element::index));
        for (int index = 0; index + 2 < byAffinity.size(); index++) {
            add(table, polarity,
                    new ElementCount(byAffinity.get(index).index(), 1),
                    new ElementCount(byAffinity.get(index + 1).index(), 1),
                    new ElementCount(byAffinity.get(index + 2).index(), 1));
        }
        if (includeSingles) {
            for (Element element : elements) {
                add(table, polarity, new ElementCount(element.index(), 2));
            }
        }
        List<CompositionData> ordered = new ArrayList<>(polarity.keySet());
        ordered.sort(Comparator.comparing(CompositionData::canonicalKey));
        return new Pool(Map.copyOf(polarity), List.copyOf(ordered));
    }

    private static void add(ElementTable table, Map<CompositionData, Double> polarity,
                            ElementCount... counts) {
        CompositionData species = species(table, List.of(counts));
        if (polarity.containsKey(species)) {
            return;
        }
        polarity.put(species, Solubility.polarityOf(table, species));
    }

    private static CompositionData species(ElementTable table, List<ElementCount> counts) {
        List<ElementCount> canonical = GasSubstance.canonical(counts);
        return new CompositionData(GasSubstance.of(table, canonical).formula(), canonical);
    }

    private static Selection select(Pool pool, double limit, boolean fallback) {
        List<CompositionData> ordered = new ArrayList<>(pool.ordered());
        ordered.sort(Comparator
                .comparingDouble((CompositionData species) -> pool.polarity().get(species))
                .thenComparing(CompositionData::canonicalKey));
        CompositionData immiscibleA = null;
        CompositionData immiscibleB = null;
        if (ordered.size() >= 2) {
            CompositionData low = ordered.getFirst();
            CompositionData high = ordered.getLast();
            if (gap(pool, low, high) > limit) {
                immiscibleA = low;
                immiscibleB = high;
            }
        }
        CompositionData chainA = null;
        CompositionData chainB = null;
        CompositionData chainC = null;
        for (int middle = 0; middle < ordered.size(); middle++) {
            double center = pool.polarity().get(ordered.get(middle));
            int low = lowerBound(ordered, pool, center - limit);
            int high = upperBound(ordered, pool, center + limit) - 1;
            if (low < middle && high > middle
                    && pool.polarity().get(ordered.get(high))
                    - pool.polarity().get(ordered.get(low)) > limit) {
                chainA = ordered.get(low);
                chainB = ordered.get(middle);
                chainC = ordered.get(high);
                break;
            }
        }
        CompositionData miscibleA = null;
        CompositionData miscibleB = null;
        CompositionData outsider = null;
        for (int index = 0; index + 1 < ordered.size(); index++) {
            CompositionData first = ordered.get(index);
            CompositionData second = ordered.get(index + 1);
            if (gap(pool, first, second) > limit) {
                continue;
            }
            CompositionData candidate = null;
            if (pool.polarity().get(ordered.getLast()) - pool.polarity().get(second) > limit) {
                candidate = ordered.getLast();
            } else if (pool.polarity().get(first)
                    - pool.polarity().get(ordered.getFirst()) > limit) {
                candidate = ordered.getFirst();
            }
            if (candidate != null) {
                miscibleA = first;
                miscibleB = second;
                outsider = candidate;
                break;
            }
        }
        return new Selection(immiscibleA, immiscibleB, chainA, chainB, chainC,
                miscibleA, miscibleB, outsider, fallback, ordered.size());
    }

    private static int lowerBound(List<CompositionData> ordered, Pool pool, double value) {
        int low = 0;
        int high = ordered.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (pool.polarity().get(ordered.get(middle)) < value) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private static int upperBound(List<CompositionData> ordered, Pool pool, double value) {
        int low = 0;
        int high = ordered.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (pool.polarity().get(ordered.get(middle)) <= value) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private static double gap(Pool pool, CompositionData first, CompositionData second) {
        return Math.abs(pool.polarity().get(first) - pool.polarity().get(second));
    }
}
