package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

final class LiquidDisplacement {
    private static final class Edge {
        private final BlockPos to;
        private double room;
        private Edge reverse;

        private Edge(BlockPos to, double room) {
            this.to = to;
            this.room = room;
        }
    }

    private final Map<BlockPos, Map<BlockPos, Edge>> graph = new HashMap<>();
    private final Map<BlockPos, Double> demand = new TreeMap<>();
    private final Map<BlockPos, Double> available = new HashMap<>();

    void supply(BlockPos source, double volume) {
        demand.merge(source, volume, Double::sum);
    }

    void outlet(BlockPos source, BlockPos target, double room) {
        if (!(room > 0.0) || !demand.containsKey(source) || demand.containsKey(target)) {
            return;
        }
        available.putIfAbsent(target, room);
        var forward = new Edge(target, room);
        var backward = new Edge(source, 0.0);
        forward.reverse = backward;
        backward.reverse = forward;
        graph.computeIfAbsent(source, key -> new LinkedHashMap<>()).put(target, forward);
        graph.computeIfAbsent(target, key -> new TreeMap<>()).put(source, backward);
    }

    Map<BlockPos, Map<BlockPos, Double>> allocate() {
        var result = new TreeMap<BlockPos, Map<BlockPos, Double>>();
        for (var entry : demand.entrySet()) {
            double remaining = entry.getValue();
            while (remaining > 0.0) {
                double moved = augment(entry.getKey(), remaining);
                if (!(moved > 0.0) || remaining - moved == remaining) {
                    break;
                }
                remaining -= moved;
            }
        }
        for (BlockPos source : demand.keySet()) {
            var amounts = new LinkedHashMap<BlockPos, Double>();
            for (Edge edge : graph.getOrDefault(source, Map.of()).values()) {
                if (edge.reverse.room > 0.0) {
                    amounts.put(edge.to, edge.reverse.room);
                }
            }
            result.put(source, amounts);
        }
        return result;
    }

    boolean transfer(ServerLevel level, ContentField field, Map<BlockPos, List<ContentCell>> overflow,
                     Map<BlockPos, ContentCell> updates, Map<BlockPos, List<ContentCell>> pending,
                     boolean allowPending) {
        var table = ElementTableHolder.get();
        for (var allocation : allocate().entrySet()) {
            BlockPos pos = allocation.getKey();
            for (ContentCell part : overflow.get(pos)) {
                for (var edge : allocation.getValue().entrySet()) {
                    if (part.empty() || table == null) {
                        break;
                    }
                    if (!(edge.getValue() > 0.0)) {
                        continue;
                    }
                    BlockPos target = edge.getKey();
                    ContentCell current = updates.getOrDefault(target, field.cell(target));
                    var plan = LiquidTransfer.plan(table, part, current, edge.getValue(), ContentCapacity.of(level, target));
                    if (plan != null) {
                        edge.setValue(edge.getValue() - (part.volume() - plan.source().volume()));
                        updates.put(target, plan.target());
                        part = plan.source();
                    }
                }
                if (!part.empty()) {
                    if (!allowPending) {
                        return false;
                    }
                    pending.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(part);
                }
            }
        }
        return true;
    }

    private double augment(BlockPos source, double limit) {
        var path = new HashMap<BlockPos, Edge>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(source);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            double room = available.getOrDefault(pos, 0.0);
            if (room > 0.0) {
                double moved = Math.min(limit, room);
                for (Edge edge = path.get(pos); edge != null; edge = path.get(edge.reverse.to)) {
                    moved = Math.min(moved, edge.room);
                }
                if (limit - moved == limit) {
                    continue;
                }
                for (Edge edge = path.get(pos); edge != null; edge = path.get(edge.reverse.to)) {
                    edge.room -= moved;
                    edge.reverse.room += moved;
                }
                available.put(pos, room - moved);
                return moved;
            }
            for (Edge edge : graph.getOrDefault(pos, Map.of()).values()) {
                if (edge.room > 0.0 && !edge.to.equals(source) && path.putIfAbsent(edge.to, edge) == null) {
                    queue.addLast(edge.to);
                }
            }
        }
        return 0.0;
    }
}
