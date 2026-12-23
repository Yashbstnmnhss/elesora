package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.gas.engine.PlasmaEvolution;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.LatentHeat;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class LiquidEvaporation {
    private static final double FRACTION_SCALE = 0.0025;

    private LiquidEvaporation() {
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
        double fraction = Math.min(0.25, FluidRules.get().evaporation().fraction() * FRACTION_SCALE);
        if (!(fraction > 0.0) || !Double.isFinite(fraction)) {
            return changed;
        }
        for (BlockPos pos : snapshot.keySet()) {
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                continue;
            }
            FluidContent content = world.cell(pos);
            if (content.empty() || VolumeModel.volume(table, content) <= 1.0e-3) {
                continue;
            }
            BlockPos vent = LiquidGasAccess.vent(level, pos);
            if (vent == null) {
                continue;
            }
            double temperature = content.temperature();
            double pressure = FieldManager.state(level).gasPressureAt(
                    pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5);
            Map<CompositionData, Double> vapor = new LinkedHashMap<>();
            Map<CompositionData, Double> remainingAmounts = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
                CompositionData species = entry.getKey();
                double amount = entry.getValue();
                Compound compound = CompoundGenerator.create(table, species.counts());
                double rate = 0.0;
                if (compound != null) {
                    Phase phase = PhaseResolver.resolve(compound, temperature, pressure,
                            ThermoHolder.get());
                    rate = phase == Phase.GAS || phase == Phase.PLASMA ? fraction : 0.0;
                }
                if (rate > 0.0) {
                    double vaporized = amount * rate;
                    if (vaporized > 0.0 && Double.isFinite(vaporized)) {
                        vapor.put(species, vaporized);
                    }
                    double left = amount - vaporized;
                    if (left > 0.0) {
                        remainingAmounts.put(species, left);
                    }
                } else {
                    remainingAmounts.put(species, amount);
                }
            }
            if (vapor.isEmpty()) {
                continue;
            }
            double atomMoles = 0.0;
            for (Map.Entry<CompositionData, Double> entry : vapor.entrySet()) {
                int atoms = 0;
                for (ElementCount count : entry.getKey().counts()) {
                    atoms += count.count();
                }
                atomMoles += entry.getValue() * atoms;
            }
            FluidContent remaining = new FluidContent(remainingAmounts, temperature);
            double initialHeat = HeatCapacity.of(table, content) * temperature;
            double liquidCapacity = HeatCapacity.of(table, remaining);
            Map<GasSubstance, GasParcel> parcels = new LinkedHashMap<>();
            Map<GasSubstance, Double> batch = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : vapor.entrySet()) {
                GasSubstance gas = GasSubstance.of(table, entry.getKey().identity());
                parcels.merge(gas, new GasParcel(entry.getValue(), 0.0), GasParcel::merge);
                batch.merge(gas, entry.getValue(), Double::sum);
            }
            double gasCapacity = PlasmaEvolution.capacity(parcels, table);
            double vaporLiquidCapacity = Math.max(0.0,
                    HeatCapacity.of(table, content) - liquidCapacity);
            double sensibleDifference = Math.max(0.0, vaporLiquidCapacity - gasCapacity)
                    * temperature;
            double latent = LatentHeat.energy(atomMoles) + sensibleDifference;
            double capacity = liquidCapacity + gasCapacity;
            double available = initialHeat - latent;
            if (!(capacity > 0.0) || !(gasCapacity > 0.0) || !Double.isFinite(available)) {
                continue;
            }
            double nextTemperature = available / capacity;
            HeatRules rules = HeatRules.Holder.get();
            if (!Double.isFinite(nextTemperature)
                    || nextTemperature < rules.min() || nextTemperature > rules.max()) {
                continue;
            }
            FluidContent cooled = remaining.empty() ? FluidContent.EMPTY
                    : remaining.withTemperature(nextTemperature);
            boolean deposited = FieldManager.state(level).gasGrid().tryDeposit(
                    vent.getX(), vent.getY(), vent.getZ(), batch, nextTemperature, () -> {
                        data.commit(Map.of(pos, cooled));
                        HeatLedger.addLatent(level, latent);
                        return true;
                    });
            if (deposited) {
                changed.add(pos.immutable());
            }
        }
        return changed;
    }
}
