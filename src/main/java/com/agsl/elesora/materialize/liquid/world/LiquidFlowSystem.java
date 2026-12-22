package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidFlowSystem {
    private LiquidFlowSystem() {
    }

    public interface Geometry {
        double capacity(BlockPos pos);
    }

    public static Map<BlockPos, FluidContent> step(ElementTable table,
                                                   Map<BlockPos, FluidContent> initial,
                                                   Geometry geometry) {
        if (table == null || initial == null || initial.isEmpty() || geometry == null) {
            return initial == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(initial));
        }
        TreeMap<BlockPos, FluidContent> base = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : initial.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().empty()) {
                base.put(entry.getKey(), entry.getValue());
            }
        }
        Map<BlockPos, Double> capacities = new TreeMap<>();
        List<LiquidFlow.Edge> edges = new ArrayList<>();
        for (Map.Entry<BlockPos, FluidContent> entry : base.entrySet()) {
            BlockPos pos = entry.getKey();
            FluidContent content = entry.getValue();
            double sourceVolume = VolumeModel.volume(table, content);
            double sourceCapacity = geometry.capacity(pos);
            capacities.put(pos, Math.max(sourceVolume, sourceCapacity));
            BlockPos below = pos.below();
            double belowCapacity = geometry.capacity(below);
            if (belowCapacity > 1.0e-9) {
                capacities.put(below, belowCapacity);
                FluidContent belowContent = base.getOrDefault(below, FluidContent.EMPTY);
                if (VolumeModel.volume(table, belowContent) < belowCapacity - 1.0e-9) {
                    edges.add(new LiquidFlow.Edge(pos, below, sourceVolume, true));
                    continue;
                }
            }
            List<BlockPos> sides = new ArrayList<>();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                double nextCapacity = geometry.capacity(next);
                if (nextCapacity <= 1.0e-9) {
                    continue;
                }
                capacities.put(next, nextCapacity);
                FluidContent nextContent = base.getOrDefault(next, FluidContent.EMPTY);
                double nextVolume = VolumeModel.volume(table, nextContent);
                if (sourceVolume > nextVolume + 1.0e-9) {
                    sides.add(next);
                }
            }
            if (sides.isEmpty()) {
                continue;
            }
            double difference = sourceVolume - sides.stream()
                    .mapToDouble(side -> VolumeModel.volume(table, base.getOrDefault(side, FluidContent.EMPTY)))
                    .min().orElse(sourceVolume);
            double request = Math.max(0.0, difference) * 0.5 / sides.size();
            if (request <= 1.0e-12) {
                continue;
            }
            for (BlockPos side : sides) {
                edges.add(new LiquidFlow.Edge(pos, side, request, false));
            }
        }
        if (edges.isEmpty()) {
            return Collections.unmodifiableMap(base);
        }
        return LiquidFlow.settle(table, base, capacities, edges);
    }

    public static Map<BlockPos, FluidContent> changes(Map<BlockPos, FluidContent> before,
                                                      Map<BlockPos, FluidContent> after) {
        TreeMap<BlockPos, FluidContent> result = new TreeMap<>();
        if (before != null) {
            for (Map.Entry<BlockPos, FluidContent> entry : before.entrySet()) {
                FluidContent next = after == null ? FluidContent.EMPTY : after.getOrDefault(entry.getKey(), FluidContent.EMPTY);
                if (!entry.getValue().equals(next)) {
                    result.put(entry.getKey(), next);
                }
            }
        }
        if (after != null) {
            for (Map.Entry<BlockPos, FluidContent> entry : after.entrySet()) {
                if (before == null || !before.containsKey(entry.getKey())) {
                    result.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return result;
    }
}
