package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class LiquidWorldTicker {
    private static final double VOLUME_EPSILON = 1.0e-7;

    private LiquidWorldTicker() {
    }

    public record Step(boolean changed, int changedCells, Set<BlockPos> changedPositions,
                       long transactionId, double volumeBefore, double volumeAfter,
                       Map<BlockPos, FluidContent> snapshot) {
        public Step {
            changedPositions = Collections.unmodifiableSet(new TreeSet<>(
                    changedPositions == null ? Set.of() : changedPositions));
            snapshot = Collections.unmodifiableMap(new TreeMap<>(snapshot == null ? Map.of() : snapshot));
        }
    }

    public static Step step(ElementTable table, LiquidWorld world,
                            LiquidFlowSystem.Geometry geometry) {
        if (table == null || world == null || geometry == null) {
            throw new IllegalArgumentException("Ticker requires element table, world and geometry");
        }
        Map<BlockPos, FluidContent> before = world.snapshot();
        double volumeBefore = totalVolume(table, before);
        long previousTransaction = world.lastAppliedTransaction();
        if (before.isEmpty()) {
            return new Step(false, 0, Set.of(), previousTransaction, 0.0, 0.0, before);
        }
        Map<BlockPos, FluidContent> after = LiquidFlowSystem.step(table, before, geometry);
        double volumeAfter = totalVolume(table, after);
        double tolerance = VOLUME_EPSILON * Math.max(1.0, volumeBefore);
        if (Math.abs(volumeBefore - volumeAfter) > tolerance) {
            throw new IllegalStateException("Liquid flow changed total volume from "
                    + volumeBefore + " to " + volumeAfter);
        }
        Map<BlockPos, FluidContent> changes = LiquidFlowSystem.changes(before, after);
        if (changes.isEmpty()) {
            return new Step(false, 0, Set.of(), previousTransaction,
                    volumeBefore, volumeAfter, before);
        }
        world.commitChanges(changes);
        return new Step(true, changes.size(), changes.keySet(), world.lastAppliedTransaction(),
                volumeBefore, volumeAfter, world.snapshot());
    }

    public static double totalVolume(ElementTable table, Map<BlockPos, FluidContent> snapshot) {
        if (table == null || snapshot == null || snapshot.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (FluidContent content : snapshot.values()) {
            total += VolumeModel.volume(table, content);
        }
        return total;
    }
}
