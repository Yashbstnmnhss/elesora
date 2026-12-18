package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

final class LiquidBatch {
    record Request(BlockPos from, BlockPos to, double volume, double capacity) {}
    private record Delivery(BlockPos to, ContentCell portion, double capacity) {}

    private LiquidBatch() {}

    static Map<BlockPos, ContentCell> spread(ElementTable table, Map<BlockPos, ContentCell> initial,
                                              List<Request> requests) {
        Map<BlockPos, Integer> outgoing = new TreeMap<>();
        Map<BlockPos, Integer> incoming = new TreeMap<>();
        for (var edge : requests) {
            if (edge.from().getY() == edge.to().getY()) {
                outgoing.merge(edge.from(), 1, Integer::sum);
                incoming.merge(edge.to(), 1, Integer::sum);
            }
        }
        List<Request> bounded = new ArrayList<>(requests.size());
        for (var edge : requests) {
            if (edge.from().getY() != edge.to().getY()) {
                bounded.add(edge);
                continue;
            }
            double difference = initial.getOrDefault(edge.from(), ContentCell.EMPTY).volume()
                    - initial.getOrDefault(edge.to(), ContentCell.EMPTY).volume();
            int degree = outgoing.get(edge.from()) + incoming.get(edge.to());
            bounded.add(new Request(edge.from(), edge.to(), Math.min(edge.volume(), difference / degree),
                    edge.capacity()));
        }
        return solve(table, initial, bounded);
    }

    static Map<BlockPos, ContentCell> solve(ElementTable table, Map<BlockPos, ContentCell> initial,
                                             List<Request> requests) {
        var ordered = requests.stream().filter(r -> r.volume() > 0 && Double.isFinite(r.volume())
                        && r.capacity() > 0 && Double.isFinite(r.capacity()) && !r.from().equals(r.to()))
                .sorted(Comparator.comparing(Request::from).thenComparing(Request::to)
                        .thenComparingDouble(Request::volume)).toList();
        Map<BlockPos, List<Request>> incident = new TreeMap<>();
        for (var r : ordered) {
            incident.computeIfAbsent(r.from(), key -> new ArrayList<>()).add(r);
            incident.computeIfAbsent(r.to(), key -> new ArrayList<>()).add(r);
        }
        Map<BlockPos, ContentCell> updates = new TreeMap<>();
        var queue = new ArrayDeque<BlockPos>();
        var remaining = new TreeSet<>(incident.keySet());
        while (!remaining.isEmpty()) {
            queue.add(remaining.pollFirst());
            var component = new ArrayList<Request>();
            while (!queue.isEmpty()) {
                BlockPos pos = queue.removeFirst();
                for (var edge : incident.get(pos)) {
                    boolean outgoing = pos.equals(edge.from());
                    if (outgoing) {
                        component.add(edge);
                    }
                    BlockPos other = outgoing ? edge.to() : edge.from();
                    if (remaining.remove(other)) {
                        queue.add(other);
                    }
                }
            }
            updates.putAll(settle(table, initial, component));
        }
        return updates;
    }

    private static Map<BlockPos, ContentCell> settle(ElementTable table, Map<BlockPos, ContentCell> initial,
                                                      List<Request> ordered) {
        Map<BlockPos, Double> supply = new TreeMap<>();
        Map<BlockPos, Double> demand = new TreeMap<>();
        Map<BlockPos, Double> limits = new TreeMap<>();
        for (var r : ordered) {
            supply.merge(r.from(), r.volume(), Double::sum);
            demand.merge(r.to(), r.volume(), Double::sum);
            limits.merge(r.to(), Math.min(1.0, r.capacity()), Math::min);
        }
        Map<BlockPos, ContentCell> next = new TreeMap<>();
        var deliveries = new ArrayList<Delivery>();
        for (var r : ordered) {
            ContentCell original = initial.getOrDefault(r.from(), ContentCell.EMPTY);
            double capacity = limits.get(r.to());
            double free = capacity - initial.getOrDefault(r.to(), ContentCell.EMPTY).volume();
            double ratio = Math.min(1.0, Math.min(original.volume() / supply.get(r.from()),
                    free / demand.get(r.to())));
            if (!(ratio > 0)) {
                continue;
            }
            ContentCell source = next.getOrDefault(r.from(), original);
            var plan = LiquidTransfer.plan(table, source, ContentCell.EMPTY, r.volume() * ratio, LiquidVolume.FULL);
            if (plan != null) {
                next.put(r.from(), plan.source());
                deliveries.add(new Delivery(r.to(), plan.target(), capacity));
            }
        }
        for (var delivery : deliveries) {
            ContentCell target = next.getOrDefault(delivery.to(), initial.getOrDefault(delivery.to(), ContentCell.EMPTY));
            double volume = delivery.portion().volume();
            if (volume + target.volume() > delivery.capacity() + 8 * Math.ulp(delivery.capacity())) {
                return Map.of();
            }
            ContentCell merged = LiquidTransfer.credit(table, target, delivery.portion());
            if (merged == null) {
                return Map.of();
            }
            next.put(delivery.to(), merged);
        }
        return next;
    }
}
