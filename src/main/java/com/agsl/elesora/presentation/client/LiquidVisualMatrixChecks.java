package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class LiquidVisualMatrixChecks {
    static final double EPSILON = 1.0e-6;
    private static final double FLOW_BOUND_FACTOR = 2.5;

    private LiquidVisualMatrixChecks() {
    }

    record Snapshot(int tickOffset, ContentCell cell,
                    List<LiquidVisualMatrixPlan.CellView> views) {
    }

    record Result(List<LiquidVisualMatrixPlan.Assertion> assertions,
                  LiquidVisualMatrixPlan.Delta delta, String anomaly,
                  LiquidVisualMatrixPlan.SeriesPoint point) {
    }

    static final class Sequence {
        private final ElementTable table;
        private final LiquidVisualMatrixPlan.Sample sample;
        private final LiquidVisualMatrixPlan.Case caseName;
        private final CompositionData chainA;
        private final CompositionData chainC;
        private Snapshot start;
        private Snapshot previous;
        private Map<String, Double> previousSpecies = Map.of();
        private String reactionProduct;
        private String reactionReactant;
        private double reactionProductMoles;
        private double reactionReactantMoles;
        private boolean reactionActive;
        private boolean reactionFailed;
        private int zeroRun;

        Sequence(ElementTable table, LiquidVisualMatrixPlan.Sample sample,
                 LiquidVisualMatrixPlan.Case caseName, CompositionData chainA,
                 CompositionData chainC) {
            this.table = table;
            this.sample = sample;
            this.caseName = caseName;
            this.chainA = chainA;
            this.chainC = chainC;
        }

        Result next(Snapshot current) {
            List<LiquidVisualMatrixPlan.Assertion> assertions = new ArrayList<>();
            int layers = layers(current.cell());
            double volume = volume(current.views());
            double moles = moles(current.views());
            Map<String, Double> species = speciesMoles(current.cell());
            LiquidVisualMatrixPlan.Delta delta = LiquidVisualMatrixPlan.Delta.ZERO;
            String anomaly = "";
            if (start == null) {
                start = current;
                assertions.add(new LiquidVisualMatrixPlan.Assertion("conservation",
                        "baseline at t0", "volume=" + fmt(volume) + " moles=" + fmt(moles),
                        true, true));
            } else {
                double previousVolume = volume(previous.views());
                double previousMoles = moles(previous.views());
                double deltaVolume = volume - previousVolume;
                double deltaMoles = moles - previousMoles;
                int deltaLayers = layers - layers(previous.cell());
                delta = new LiquidVisualMatrixPlan.Delta(deltaVolume, deltaMoles,
                        deltaLayers);
                boolean conserve = deltaVolume <= EPSILON && deltaMoles <= EPSILON;
                assertions.add(new LiquidVisualMatrixPlan.Assertion("conservation",
                        "no creation: dVolume<=0 and dMoles<=0 (decreases are vent/environment)",
                        "dVolume=" + fmt(deltaVolume) + " dMoles=" + fmt(deltaMoles),
                        conserve, false));
                anomaly = anomaly(deltaVolume, deltaMoles, previousVolume, volume,
                        previousMoles, moles);
                assertions.add(reaction(species));
                if (caseName == LiquidVisualMatrixPlan.Case.BREAK) {
                    double startVolume = volume(start.views());
                    double startMoles = moles(start.views());
                    double breakVolume = volume - startVolume;
                    double breakMoles = moles - startMoles;
                    assertions.add(new LiquidVisualMatrixPlan.Assertion(
                            "artifact_plain_break",
                            "volume/moles must not increase across a plain break",
                            "dVolume=" + fmt(breakVolume) + " dMoles=" + fmt(breakMoles),
                            breakVolume <= EPSILON && breakMoles <= EPSILON, false));
                }
            }
            assertions.add(layerSanity(current));
            assertions.add(chain(current, layers));
            previous = current;
            previousSpecies = species;
            return new Result(List.copyOf(assertions), delta, anomaly,
                    new LiquidVisualMatrixPlan.SeriesPoint(current.tickOffset(), volume,
                            moles, layers));
        }

        private String anomaly(double deltaVolume, double deltaMoles, double previousVolume,
                               double volume, double previousMoles, double moles) {
            boolean zero = Math.abs(deltaVolume) <= EPSILON && Math.abs(deltaMoles) <= EPSILON;
            if (zero) {
                zeroRun++;
                return "";
            }
            StringBuilder anomaly = new StringBuilder();
            if (zeroRun > 2) {
                anomaly.append("jump after ").append(zeroRun).append(" zero ticks");
            }
            double volumeBound = FLOW_BOUND_FACTOR
                    * Math.max(0.25, Math.max(previousVolume, volume));
            if (Math.abs(deltaVolume) > volumeBound) {
                append(anomaly, "volume jump " + fmt(deltaVolume) + " > bound "
                        + fmt(volumeBound));
            }
            double molesBound = FLOW_BOUND_FACTOR
                    * Math.max(0.25, Math.max(previousMoles, moles));
            if (Math.abs(deltaMoles) > molesBound) {
                append(anomaly, "moles jump " + fmt(deltaMoles) + " > bound "
                        + fmt(molesBound));
            }
            zeroRun = 0;
            return anomaly.toString();
        }

        private LiquidVisualMatrixPlan.Assertion layerSanity(Snapshot current) {
            boolean pass = true;
            StringBuilder actual = new StringBuilder();
            for (LiquidVisualMatrixPlan.CellView view : current.views()) {
                double speciesMoles = 0.0;
                for (LiquidVisualMatrixPlan.Species entry : view.species()) {
                    speciesMoles += entry.moles();
                    if (entry.formula().isEmpty()) {
                        pass = false;
                        actual.append(" empty-formula@").append(view.x()).append(',')
                                .append(view.y()).append(',').append(view.z());
                    }
                    if (entry.moles() > 0.0 && view.volume() <= 0.0) {
                        pass = false;
                        actual.append(" moles-without-volume@").append(view.x())
                                .append(',').append(view.y()).append(',')
                                .append(view.z());
                    }
                }
                if (!view.layers().isEmpty()) {
                    double layerMoles = 0.0;
                    for (LiquidVisualMatrixPlan.Layer layer : view.layers()) {
                        layerMoles += layer.moles();
                    }
                    if (view.species().isEmpty()) {
                        pass = false;
                        actual.append(" layers-without-species@").append(view.x())
                                .append(',').append(view.y()).append(',')
                                .append(view.z());
                    }
                    if (Math.abs(layerMoles - speciesMoles) > EPSILON) {
                        pass = false;
                        actual.append(" layer-sum@").append(view.x()).append(',')
                                .append(view.y()).append(',').append(view.z())
                                .append('=').append(fmt(layerMoles)).append('/')
                                .append(fmt(speciesMoles));
                    }
                }
            }
            return new LiquidVisualMatrixPlan.Assertion("layer_sanity",
                    "layers have formulas and their mole sum equals the cell sum",
                    pass ? "ok" : actual.toString().trim(), pass, false);
        }

        private LiquidVisualMatrixPlan.Assertion chain(Snapshot current, int layers) {
            if (sample != LiquidVisualMatrixPlan.Sample.B_CHAIN || chainA == null
                    || chainC == null) {
                return new LiquidVisualMatrixPlan.Assertion("miscibility_chain",
                        "n/a", "not the chain sample", true, true);
            }
            boolean hasA = current.cell().moles().containsKey(chainA);
            boolean hasC = current.cell().moles().containsKey(chainC);
            if (!hasA || !hasC) {
                return new LiquidVisualMatrixPlan.Assertion("miscibility_chain",
                        ">=2 layers and A,C separated", "A=" + hasA + " C=" + hasC,
                        true, true);
            }
            boolean sameLayer = false;
            for (LiquidLayers.Layer layer : LiquidLayers.of(table, current.cell())) {
                if (layer.species().contains(chainA) && layer.species().contains(chainC)) {
                    sameLayer = true;
                }
            }
            return new LiquidVisualMatrixPlan.Assertion("miscibility_chain",
                    ">=2 layers and A,C separated",
                    "layers=" + layers + " sameLayer=" + sameLayer,
                    layers >= 2 && !sameLayer, false);
        }

        private LiquidVisualMatrixPlan.Assertion reaction(Map<String, Double> species) {
            if (!reactionActive) {
                String product = null;
                String reactant = null;
                for (Map.Entry<String, Double> entry : species.entrySet()) {
                    double before = previousSpecies.getOrDefault(entry.getKey(), 0.0);
                    if (entry.getValue() > before + EPSILON) {
                        product = entry.getKey();
                    }
                    if (before > 0.0 && entry.getValue() < before - EPSILON) {
                        reactant = entry.getKey();
                    }
                }
                if (product != null && reactant != null) {
                    reactionActive = true;
                    reactionProduct = product;
                    reactionReactant = reactant;
                    reactionProductMoles = species.get(product);
                    reactionReactantMoles = species.get(reactant);
                }
                return new LiquidVisualMatrixPlan.Assertion("reaction_progress",
                        "product moles increase, reactant moles decrease",
                        reactionActive ? "tracking product=" + reactionProduct + " reactant="
                                + reactionReactant : "no reaction anchor detected",
                        true, !reactionActive);
            }
            double product = species.getOrDefault(reactionProduct, 0.0);
            double reactant = species.getOrDefault(reactionReactant, 0.0);
            boolean pass = product >= reactionProductMoles - EPSILON
                    && reactant <= reactionReactantMoles + EPSILON;
            reactionFailed |= !pass;
            reactionProductMoles = product;
            reactionReactantMoles = reactant;
            return new LiquidVisualMatrixPlan.Assertion("reaction_progress",
                    "product moles increase, reactant moles decrease",
                    "product=" + reactionProduct + ":" + fmt(product) + " reactant="
                            + reactionReactant + ":" + fmt(reactant),
                    !reactionFailed, false);
        }

        private int layers(ContentCell cell) {
            if (cell == null || cell.empty() || table == null) {
                return 0;
            }
            return LiquidLayers.of(table, cell).size();
        }
    }

    static double volume(List<LiquidVisualMatrixPlan.CellView> views) {
        double total = 0.0;
        for (LiquidVisualMatrixPlan.CellView view : views) {
            total += view.volume();
        }
        return total;
    }

    static double moles(List<LiquidVisualMatrixPlan.CellView> views) {
        double total = 0.0;
        for (LiquidVisualMatrixPlan.CellView view : views) {
            for (LiquidVisualMatrixPlan.Species species : view.species()) {
                total += species.moles();
            }
        }
        return total;
    }

    static Map<String, Double> speciesMoles(ContentCell cell) {
        Map<String, Double> species = new TreeMap<>();
        if (cell == null) {
            return species;
        }
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            species.merge(entry.getKey().formula(), entry.getValue(), Double::sum);
        }
        return species;
    }

    static String formula(ContentCell cell) {
        if (cell == null || cell.empty()) {
            return "";
        }
        StringBuilder formula = new StringBuilder();
        for (CompositionData species : cell.moles().keySet()) {
            if (formula.length() > 0) {
                formula.append('+');
            }
            formula.append(species.formula());
        }
        return formula.toString();
    }

    static String fmt(double value) {
        return LiquidVisualMatrixPlan.number(value);
    }

    private static void append(StringBuilder text, String value) {
        if (text.length() > 0) {
            text.append("; ");
        }
        text.append(value);
    }
}
