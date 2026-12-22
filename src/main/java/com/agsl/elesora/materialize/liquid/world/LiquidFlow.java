package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.ThermalModel;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidFlow {
    private LiquidFlow() {
    }

    public record Edge(BlockPos from, BlockPos to, double requestedVolume, boolean downward) {
        public Edge {
            if (from == null || to == null || from.equals(to)) {
                throw new IllegalArgumentException("Flow edge requires two distinct positions");
            }
        }
    }

    public static Map<BlockPos, FluidContent> settle(ElementTable table,
                                                     Map<BlockPos, FluidContent> initial,
                                                     Map<BlockPos, Double> capacities,
                                                     List<Edge> edges) {
        if (table == null || initial == null || initial.isEmpty() || edges == null || edges.isEmpty()) {
            return initial == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(initial));
        }
        TreeMap<BlockPos, FluidContent> base = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : initial.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().empty()) {
                base.put(entry.getKey(), entry.getValue());
            }
        }
        List<Edge> ordered = new ArrayList<>(edges);
        ordered.sort(Comparator.comparing((Edge edge) -> !edge.downward())
                .thenComparing(Edge::from)
                .thenComparing(Edge::to)
                .thenComparingDouble(Edge::requestedVolume));
        int count = ordered.size();
        double[] request = new double[count];
        double[] allocated = new double[count];
        Map<BlockPos, Double> remainingOut = new TreeMap<>();
        Map<BlockPos, Double> remainingCapacity = new TreeMap<>();
        for (int index = 0; index < count; index++) {
            Edge edge = ordered.get(index);
            request[index] = Double.isFinite(edge.requestedVolume()) ? Math.max(0.0, edge.requestedVolume()) : 0.0;
            remainingOut.computeIfAbsent(edge.from(), key -> VolumeModel.volume(table, base.getOrDefault(key, FluidContent.EMPTY)));
            remainingCapacity.computeIfAbsent(edge.to(), key ->
                    Math.max(0.0, capacities.getOrDefault(key, 0.0) - VolumeModel.volume(table, base.getOrDefault(key, FluidContent.EMPTY))));
        }
        for (boolean downward : List.of(true, false)) {
            for (int iteration = 0; iteration < 64; iteration++) {
                Map<BlockPos, Double> sumOut = new TreeMap<>();
                Map<BlockPos, Double> sumIn = new TreeMap<>();
                double[] want = new double[count];
                int active = 0;
                for (int index = 0; index < count; index++) {
                    Edge edge = ordered.get(index);
                    if (edge.downward() != downward || request[index] <= 1.0e-12) {
                        continue;
                    }
                    double out = remainingOut.getOrDefault(edge.from(), 0.0);
                    double room = remainingCapacity.getOrDefault(edge.to(), 0.0);
                    double wanted = Math.min(request[index], Math.min(out, room));
                    if (wanted <= 1.0e-12) {
                        continue;
                    }
                    want[index] = wanted;
                    sumOut.merge(edge.from(), wanted, Double::sum);
                    sumIn.merge(edge.to(), wanted, Double::sum);
                    active++;
                }
                if (active == 0) {
                    break;
                }
                double moved = 0.0;
                for (int index = 0; index < count; index++) {
                    if (want[index] <= 0.0) {
                        continue;
                    }
                    Edge edge = ordered.get(index);
                    double sourceScale = Math.min(1.0,
                            remainingOut.getOrDefault(edge.from(), 0.0) / sumOut.getOrDefault(edge.from(), 1.0));
                    double targetScale = Math.min(1.0,
                            remainingCapacity.getOrDefault(edge.to(), 0.0) / sumIn.getOrDefault(edge.to(), 1.0));
                    double actual = want[index] * Math.min(sourceScale, targetScale);
                    if (actual <= 1.0e-12) {
                        continue;
                    }
                    actual = Math.min(actual, Math.min(remainingOut.getOrDefault(edge.from(), 0.0),
                            remainingCapacity.getOrDefault(edge.to(), 0.0)));
                    if (actual <= 1.0e-12) {
                        continue;
                    }
                    allocated[index] += actual;
                    request[index] = Math.max(0.0, request[index] - actual);
                    remainingOut.put(edge.from(), Math.max(0.0, remainingOut.getOrDefault(edge.from(), 0.0) - actual));
                    remainingCapacity.put(edge.to(), Math.max(0.0, remainingCapacity.getOrDefault(edge.to(), 0.0) - actual));
                    moved += actual;
                }
                if (moved <= 1.0e-12) {
                    break;
                }
            }
        }
        Map<BlockPos, FluidContent> outRemaining = new TreeMap<>();
        Map<BlockPos, List<FluidContent>> incoming = new TreeMap<>();
        Map<BlockPos, FluidContent> current = new TreeMap<>(base);
        for (int index = 0; index < count; index++) {
            if (allocated[index] <= 1.0e-12) {
                continue;
            }
            Edge edge = ordered.get(index);
            FluidContent source = current.getOrDefault(edge.from(), FluidContent.EMPTY);
            LiquidTransfer.Split split = LiquidTransfer.split(table, source, allocated[index]);
            if (split.portion().empty()) {
                continue;
            }
            current.put(edge.from(), split.remaining());
            outRemaining.put(edge.from(), split.remaining());
            incoming.computeIfAbsent(edge.to(), ignored -> new ArrayList<>()).add(split.portion());
        }
        TreeMap<BlockPos, FluidContent> result = new TreeMap<>(base);
        for (Map.Entry<BlockPos, List<FluidContent>> entry : incoming.entrySet()) {
            BlockPos pos = entry.getKey();
            FluidContent finalContent = outRemaining.getOrDefault(pos, base.getOrDefault(pos, FluidContent.EMPTY));
            for (FluidContent part : entry.getValue()) {
                finalContent = ThermalModel.mix(table, finalContent, part);
            }
            if (VolumeModel.volume(table, finalContent)
                    > capacities.getOrDefault(pos, 0.0) + 1.0e-8) {
                return Collections.unmodifiableMap(new TreeMap<>(base));
            }
            if (finalContent.empty()) {
                result.remove(pos);
            } else {
                result.put(pos, finalContent);
            }
        }
        for (Map.Entry<BlockPos, FluidContent> entry : outRemaining.entrySet()) {
            if (!incoming.containsKey(entry.getKey())) {
                if (entry.getValue().empty()) {
                    result.remove(entry.getKey());
                } else {
                    result.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }
}
