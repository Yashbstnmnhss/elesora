package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.equilibrium.InteractionModel;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class LiquidDemoSamples {
    private LiquidDemoSamples() {
    }

    public static Optional<List<List<ElementCount>>> immisciblePair(ElementTable table) {
        if (table == null || table.elements().size() < 2) {
            return Optional.empty();
        }
        double gapLimit = FluidRules.get().mixing().polarityGap();
        List<List<ElementCount>> samples = new ArrayList<>();
        for (int left = 0; left < table.elements().size(); left++) {
            for (int right = left + 1; right < table.elements().size(); right++) {
                samples.add(List.of(new ElementCount(left, 1), new ElementCount(right, 1)));
            }
        }
        FluidRules.Interaction interaction = FluidRules.get().v1().interaction();
        double critical = interaction.criticalChi();
        List<ElementCount> bestFirst = null;
        List<ElementCount> bestSecond = null;
        double best = -1.0;
        for (int first = 0; first < samples.size(); first++) {
            CompositionData firstSpecies = composition(table, samples.get(first));
            for (int second = first + 1; second < samples.size(); second++) {
                double gap = Math.abs(polarity(table, samples.get(first))
                        - polarity(table, samples.get(second)));
                if (gap <= gapLimit) {
                    continue;
                }
                CompositionData secondSpecies = composition(table, samples.get(second));
                double chi = InteractionModel.chi(table, firstSpecies, secondSpecies, 300.0,
                        interaction);
                if (!Double.isFinite(chi) || chi <= critical * 1.05) {
                    continue;
                }
                double densityA = LiquidProperties.of(table, firstSpecies.counts()).density();
                double densityB = LiquidProperties.of(table, secondSpecies.counts()).density();
                if (!(densityA > 0.0) || !(densityB > 0.0)
                        || Math.abs(densityA - densityB) < 1.0e-4) {
                    continue;
                }
                double color = colorDistance(tint(table, samples.get(first)),
                        tint(table, samples.get(second)));
                double score = color * 1000.0 + gap + chi * 10.0;
                if (score > best) {
                    best = score;
                    bestFirst = samples.get(first);
                    bestSecond = samples.get(second);
                }
            }
        }
        return bestFirst == null ? Optional.empty() : Optional.of(List.of(bestFirst, bestSecond));
    }

    static double polarity(ElementTable table, List<ElementCount> counts) {
        return Solubility.polarityOf(table, composition(table, counts));
    }

    static int tint(ElementTable table, List<ElementCount> counts) {
        return LiquidProperties.of(table, counts).tint();
    }

    private static CompositionData composition(ElementTable table, List<ElementCount> counts) {
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static double colorDistance(int first, int second) {
        return Math.abs(((first >> 16) & 0xFF) - ((second >> 16) & 0xFF))
                + Math.abs(((first >> 8) & 0xFF) - ((second >> 8) & 0xFF))
                + Math.abs((first & 0xFF) - (second & 0xFF));
    }
}
