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
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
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

    record Transfer(ContentCell source, ContentCell remaining, Map<CompositionData, Double> vapor) {
    }

    static Transfer split(ElementTable table, ContentCell cell, ToDoubleFunction<CompositionData> rate) {
        Map<CompositionData, Double> vapor = new LinkedHashMap<>();
        double volume = 0.0;
        var shares = LiquidLayers.volumeShares(table, cell);
        for (var entry : cell.moles().entrySet()) {
            double requested = rate.applyAsDouble(entry.getKey());
            double fraction = Double.isFinite(requested) ? Math.min(1.0, requested) : 0.0;
            if (fraction > 0.0) {
                vapor.put(entry.getKey(), entry.getValue() * fraction);
                volume += shares.get(entry.getKey()) * fraction;
            }
        }
        ContentCell remaining = cell.removeFraction(vapor, cell.volume() * Math.min(1.0, volume));
        if (!debited(cell, remaining, vapor)) {
            return new Transfer(cell, cell, Map.of());
        }
        return new Transfer(cell, remaining.empty() ? ContentCell.EMPTY : remaining, vapor);
    }

    static boolean debited(ContentCell source, ContentCell remaining, Map<CompositionData, Double> vapor) {
        if (remaining == source || (remaining.empty() && !remaining.moles().isEmpty())) {
            return false;
        }
        for (var entry : vapor.entrySet()) {
            double delta = source.moles().getOrDefault(entry.getKey(), 0.0)
                    - remaining.moles().getOrDefault(entry.getKey(), 0.0);
            double amount = entry.getValue();
            if (!(amount > 0.0) || !Double.isFinite(amount) || !Double.isFinite(delta)
                    || Math.abs(delta - amount) > amount * 1.0e-9) {
                return false;
            }
        }
        return true;
    }

    static boolean deposit(ServerLevel level, BlockPos pos, ElementTable table,
                           Map<CompositionData, Double> vapor, double temperature) {
        return deposit(level, pos, table, vapor, temperature, () -> true);
    }

    private static boolean deposit(ServerLevel level, BlockPos pos, ElementTable table,
                                   Map<CompositionData, Double> vapor, double temperature, BooleanSupplier consume) {
        Map<GasSubstance, Double> batch = new LinkedHashMap<>();
        vapor.forEach((key, n) -> batch.merge(GasSubstance.of(table, key.identity()), n, Double::sum));
        return FieldManager.state(level).gasGrid().tryDeposit(pos.getX(), pos.getY() + 1, pos.getZ(),
                batch, temperature, consume);
    }

    static boolean vaporize(ServerLevel level, BlockPos pos, ElementTable table,
                            Transfer split, double temperature, Predicate<ContentCell> consume) {
        if (split.vapor().isEmpty()) {
            return false;
        }
        double atomMoles = 0.0;
        for (var entry : split.vapor().entrySet()) {
            atomMoles += entry.getValue() * atoms(entry.getKey().counts());
        }
        ContentCell remaining = split.remaining();
        ContentCell cooled = remaining.empty() ? ContentCell.EMPTY
                : remaining.withTemperature(remaining.temperature() - latentDelta(table, remaining, atomMoles));
        return deposit(level, pos, table, split.vapor(), temperature, () -> consume.test(cooled));
    }

    static double latentDelta(ElementTable table, ContentCell cell, double atomMoles) {
        double capacity = HeatCapacity.of(table, cell);
        return LatentHeat.delta(atomMoles, capacity);
    }
}
