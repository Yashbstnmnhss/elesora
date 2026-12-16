package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class LiquidPhaseChange {
    private LiquidPhaseChange() {
    }

    public static int atoms(List<ElementCount> counts) {
        int total = 0;
        for (ElementCount entry : counts) {
            total += entry.count();
        }
        return total;
    }

    record Transfer(ContentCell remaining, Map<CompositionData, Double> vapor) {
    }

    static Transfer split(ElementTable table, ContentCell cell, ToDoubleFunction<CompositionData> rate) {
        Map<CompositionData, Double> vapor = new LinkedHashMap<>();
        double volume = 0.0;
        var shares = LiquidLayers.volumeShares(table, cell);
        for (var entry : cell.moles().entrySet()) {
            double fraction = Math.min(1.0, rate.applyAsDouble(entry.getKey()));
            if (fraction > 0.0) {
                vapor.put(entry.getKey(), entry.getValue() * fraction);
                volume += shares.get(entry.getKey()) * fraction;
            }
        }
        ContentCell remaining = cell.removeFraction(vapor, cell.volume() * Math.min(1.0, volume));
        return new Transfer(remaining.empty() ? ContentCell.EMPTY : remaining, vapor);
    }

    static ContentCell vaporize(ServerLevel level, BlockPos pos, ElementTable table,
                                Transfer split, double temperature) {
        double atomMoles = 0.0;
        for (var entry : split.vapor().entrySet()) {
            var gas = GasSubstance.of(table, entry.getKey().counts());
            FieldManager.state(level).inject(gas, pos.getX() + 0.5, pos.getY() + 1.0,
                    pos.getZ() + 0.5, entry.getValue(), temperature);
            atomMoles += entry.getValue() * atoms(entry.getKey().counts());
        }
        ContentCell remaining = split.remaining();
        if (remaining.empty()) {
            return ContentCell.EMPTY;
        }
        return remaining.withTemperature(remaining.temperature() - latentDelta(table, remaining, atomMoles));
    }

    static double latentDelta(ElementTable table, ContentCell cell, double atomMoles) {
        double capacity = HeatCapacity.of(table, cell);
        return capacity > 0.0 ? atomMoles * FluidRules.get().phase().latentScale() / capacity : 0.0;
    }
}
