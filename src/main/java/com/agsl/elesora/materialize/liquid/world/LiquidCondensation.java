package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.LatentHeat;
import com.agsl.elesora.materialize.liquid.LiquidVapour;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class LiquidCondensation {
    private LiquidCondensation() {
    }

    public static Set<BlockPos> tick(ServerLevel level, ElementTable table, FluidWorldSavedData data) {
        TreeSet<BlockPos> changed = new TreeSet<>();
        if (level == null || table == null || data == null) {
            return changed;
        }
        LiquidWorld world = data.world();
        Map<BlockPos, FluidContent> snapshot = world.snapshot();
        if (snapshot.isEmpty()) {
            return changed;
        }
        FluidRules.Condensation rule = FluidRules.get().condensation();
        double full = LiquidGeometry.fullVolume();
        double radius = rule.radius();
        for (BlockPos pos : snapshot.keySet()) {
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                continue;
            }
            FluidContent cell = world.cell(pos);
            if (cell.empty()) {
                continue;
            }
            double volume = VolumeModel.volume(table, cell);
            if (volume >= full - 1.0e-9) {
                continue;
            }
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.5;
            double z = pos.getZ() + 0.5;
            var grid = FieldManager.state(level).gasGrid();
            Map<GasSubstance, Double> pressures = grid.neutralPressuresBySpecies(x, y, z, radius);
            if (pressures.isEmpty()) {
                continue;
            }
            List<GasSubstance> ordered = new ArrayList<>(pressures.keySet());
            ordered.sort(Comparator.comparing(candidate -> candidate.identity().key()));
            double temperature = FieldManager.temperatureAt(level, pos);
            GasSubstance chosen = null;
            double moles = 0.0;
            for (GasSubstance candidate : ordered) {
                if (candidate.counts().isEmpty()) {
                    continue;
                }
                Compound compound = CompoundGenerator.create(table, candidate.counts());
                if (compound == null) {
                    continue;
                }
                double saturation = LiquidVapour.saturationPressure(compound, temperature);
                double available = LiquidVapour.condensationMoles(pressures.get(candidate),
                        saturation, rule.moles());
                if (available > moles) {
                    chosen = candidate;
                    moles = available;
                }
            }
            if (chosen == null || !(moles > 0.0)) {
                continue;
            }
            CompositionData gasSpecies = new CompositionData(chosen.formula(), chosen.identity());
            double molar = VolumeModel.molarVolume(table, gasSpecies);
            if (!(molar > 0.0) || !Double.isFinite(molar)) {
                continue;
            }
            double requested = Math.min(moles, Math.max(0.0, full - volume) / molar);
            if (!(requested > 0.0) || !Double.isFinite(requested)) {
                continue;
            }
            Map<GasSubstance, Double> collected = new LinkedHashMap<>();
            HeatLedger.Report before = HeatLedger.report(level);
            grid.absorbIdentity(x, y, z, radius, chosen.identity(), requested, collected);
            if (collected.isEmpty()) {
                continue;
            }
            List<Map.Entry<GasSubstance, Double>> collectedOrdered =
                    new ArrayList<>(collected.entrySet());
            collectedOrdered.sort(Comparator.comparing(entry -> entry.getKey().identity().key()));
            double atomMoles = 0.0;
            Map<CompositionData, Double> nextAmounts = new LinkedHashMap<>(cell.amounts());
            for (Map.Entry<GasSubstance, Double> entry : collectedOrdered) {
                GasSubstance gas = entry.getKey();
                CompositionData species = new CompositionData(gas.formula(), gas.identity());
                nextAmounts.merge(species, entry.getValue(), Double::sum);
                int atoms = 0;
                for (ElementCount count : gas.counts()) {
                    atoms += count.count();
                }
                atomMoles += atoms * entry.getValue();
            }
            FluidContent merged = new FluidContent(nextAmounts, cell.temperature());
            FluidContent next = merged.withTemperature(cell.temperature()
                    + LatentHeat.delta(atomMoles, HeatCapacity.of(table, merged)));
            data.commit(Map.of(pos, next));
            HeatLedger.balanceSensible(level, before);
            changed.add(pos.immutable());
        }
        return changed;
    }
}
