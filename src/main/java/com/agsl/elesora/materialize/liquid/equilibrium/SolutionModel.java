package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.ThermalModel;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SolutionModel {
    private SolutionModel() {
    }

    public record DissolutionPlan(FluidContent liquid, FluidContent solidRemaining,
                                  FluidContent transferred) {
        public DissolutionPlan {
            liquid = liquid == null ? FluidContent.EMPTY : liquid;
            solidRemaining = solidRemaining == null ? FluidContent.EMPTY : solidRemaining;
            transferred = transferred == null ? FluidContent.EMPTY : transferred;
        }
    }

    public static double saturationMoleFraction(ElementTable table, CompositionData solvent,
                                                 CompositionData solute, double temperature,
                                                 FluidRules.Interaction interaction) {
        if (table == null || solvent == null || solute == null) {
            return 0.0;
        }
        if (solvent.equals(solute)) {
            return 1.0;
        }
        double chi = InteractionModel.chi(table, solvent, solute, temperature, interaction);
        if (!Double.isFinite(chi)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, Math.exp(-Math.max(0.0, chi))));
    }

    public static DissolutionPlan dissolve(ElementTable table, FluidContent liquid,
                                           FluidContent solid, double capacity,
                                           FluidRules.Interaction interaction) {
        FluidContent currentLiquid = liquid == null ? FluidContent.EMPTY : liquid;
        FluidContent currentSolid = solid == null ? FluidContent.EMPTY : solid;
        if (table == null || currentSolid.empty() || currentLiquid.empty()
                || !Double.isFinite(capacity) || capacity <= 0.0) {
            return new DissolutionPlan(currentLiquid, currentSolid, FluidContent.EMPTY);
        }
        CompositionData solvent = dominantSpecies(currentLiquid);
        if (solvent == null) {
            return new DissolutionPlan(currentLiquid, currentSolid, FluidContent.EMPTY);
        }
        Map<CompositionData, Double> nextLiquid = new LinkedHashMap<>(currentLiquid.amounts());
        Map<CompositionData, Double> nextSolid = new LinkedHashMap<>(currentSolid.amounts());
        Map<CompositionData, Double> dissolved = new LinkedHashMap<>();
        double freeVolume = Math.max(0.0, capacity - VolumeModel.volume(table, currentLiquid));
        for (Map.Entry<CompositionData, Double> entry : currentSolid.amounts().entrySet()) {
            CompositionData solute = entry.getKey();
            if (solute.equals(solvent) || freeVolume <= 1.0e-12) {
                continue;
            }
            double solventMoles = nextLiquid.getOrDefault(solvent, 0.0);
            double fraction = saturationMoleFraction(table, solvent, solute,
                    currentLiquid.temperature(), interaction);
            double maxSolute = fraction >= 1.0
                    ? Double.POSITIVE_INFINITY
                    : fraction / Math.max(1.0e-12, 1.0 - fraction) * solventMoles;
            double existing = nextLiquid.getOrDefault(solute, 0.0);
            double headroom = Math.max(0.0, maxSolute - existing);
            double molarVolume = VolumeModel.molarVolume(table, solute);
            double byVolume = molarVolume > 0.0 ? freeVolume / molarVolume : 0.0;
            double accepted = Math.min(entry.getValue(), Math.min(headroom, byVolume));
            if (!(accepted > 1.0e-12)) {
                continue;
            }
            nextLiquid.merge(solute, accepted, Double::sum);
            double left = entry.getValue() - accepted;
            if (left <= 1.0e-12) {
                nextSolid.remove(solute);
            } else {
                nextSolid.put(solute, left);
            }
            dissolved.merge(solute, accepted, Double::sum);
            double movedVolume = accepted * molarVolume;
            freeVolume = Math.max(0.0, freeVolume - movedVolume);
        }
        FluidContent resultLiquid = new FluidContent(nextLiquid, currentLiquid.temperature());
        FluidContent resultSolid = new FluidContent(nextSolid, currentSolid.temperature());
        return new DissolutionPlan(resultLiquid, resultSolid,
                new FluidContent(dissolved, currentLiquid.temperature()));
    }

    public static DissolutionPlan precipitate(ElementTable table, FluidContent liquid,
                                              CompositionData solvent,
                                              FluidRules.Interaction interaction) {
        FluidContent current = liquid == null ? FluidContent.EMPTY : liquid;
        if (table == null || current.empty() || solvent == null) {
            return new DissolutionPlan(current, FluidContent.EMPTY, FluidContent.EMPTY);
        }
        double solventMoles = current.amounts().getOrDefault(solvent, 0.0);
        if (solventMoles <= 0.0) {
            return new DissolutionPlan(current, FluidContent.EMPTY, FluidContent.EMPTY);
        }
        Map<CompositionData, Double> nextLiquid = new LinkedHashMap<>(current.amounts());
        Map<CompositionData, Double> solid = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : current.amounts().entrySet()) {
            CompositionData solute = entry.getKey();
            if (solute.equals(solvent)) {
                continue;
            }
            double fraction = saturationMoleFraction(table, solvent, solute,
                    current.temperature(), interaction);
            double maxSolute = fraction >= 1.0
                    ? entry.getValue()
                    : fraction / Math.max(1.0e-12, 1.0 - fraction) * solventMoles;
            double excess = entry.getValue() - maxSolute;
            if (excess > 1.0e-12) {
                double left = maxSolute;
                if (left <= 1.0e-12) {
                    nextLiquid.remove(solute);
                } else {
                    nextLiquid.put(solute, left);
                }
                solid.put(solute, excess);
            }
        }
        FluidContent resultLiquid = new FluidContent(nextLiquid, current.temperature());
        FluidContent resultSolid = new FluidContent(solid, current.temperature());
        return new DissolutionPlan(resultLiquid, resultSolid,
                new FluidContent(solid, current.temperature()));
    }

    private static CompositionData dominantSpecies(FluidContent content) {
        CompositionData best = null;
        double bestAmount = -1.0;
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            if (entry.getValue() > bestAmount
                    || entry.getValue() == bestAmount && (best == null
                    || entry.getKey().displayOrderKey().compareTo(best.displayOrderKey()) < 0)) {
                best = entry.getKey();
                bestAmount = entry.getValue();
            }
        }
        return best;
    }
}
