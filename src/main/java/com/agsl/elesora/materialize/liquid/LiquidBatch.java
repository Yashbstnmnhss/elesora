package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

final class LiquidBatch {
    static final double SHARE = 0.4;
    record Request(BlockPos from, BlockPos to, double volume, double capacity, List<Double> contact,
                   double equalizingVolume) {
        Request(BlockPos from, BlockPos to, double volume, double capacity) {
            this(from, to, volume, capacity, List.of(), Double.NaN);
        }

        Request(BlockPos from, BlockPos to, double volume, double capacity, List<Double> contact) {
            this(from, to, volume, capacity, contact, Double.NaN);
        }

        Request {
            contact = List.copyOf(contact);
        }
    }
    private record Delivery(BlockPos from, BlockPos to, ContentCell portion, double capacity) {}

    private LiquidBatch() {}

    static boolean requestHorizontal(ServerLevel level, ContentField field, BlockPos pos,
                                     BlockPos next, WettedFaces faces,
                                     Direction direction, List<Request> requests) {
        if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next)) {
            return false;
        }
        BlockState target = level.getBlockState(next);
        ContentCell targetCell = field.cell(next);
        if (targetCell.empty() && LiquidFieldManager.waterlogged(target)
                || targetCell.volume() >= LiquidVolume.FULL) {
            return false;
        }
        double capacity = ContentCapacity.of(target, level, next);
        if (capacity - targetCell.volume() <= 1.0e-9
                || targetCell.empty() && Reservoir.entryAt(level, next) != null) {
            return false;
        }
        var shape = ContentCapacity.free(target) ? List.<AABB>of() : target.getShape(level, next).toAabbs();
        return requestHorizontal(pos, next, faces, direction, targetCell, shape, capacity, requests);
    }

    static boolean requestHorizontal(BlockPos pos, BlockPos next, WettedFaces faces, Direction direction,
                                     ContentCell targetCell, List<AABB> shape, double capacity,
                                     List<Request> requests) {
        double[] areas = new double[faces.layerCount()];
        faces.add(areas, direction, 1.0, shape);
        double area = 0.0;
        for (double value : areas) {
            area += value;
        }
        if (!(area > 0.0)) {
            return false;
        }
        var targetFaces = new WettedFaces(LiquidLayers.of(ElementTableHolder.get(), targetCell), shape);
        double limit = Math.max(0.0, faces.surface() - targetFaces.surface()) * SHARE;
        double moved = Math.min(capacity - targetCell.volume(), limit * Math.min(1.0, area));
        if (!(moved > 1.0e-9)) {
            return false;
        }
        var contact = new ArrayList<Double>(areas.length);
        for (double value : areas) {
            contact.add(value);
        }
        double balance = faces.equalizingVolume(targetFaces);
        if (!(balance > 1.0e-9)) {
            return false;
        }
        requests.add(new Request(pos, next, moved, capacity, contact, balance));
        return true;
    }

    static CompositionData placedComposition(ElementTable table, ContentCell portion) {
        if (portion.moles().size() == 1) {
            return portion.moles().keySet().iterator().next();
        }
        List<ElementCount> counts = portion.mixture();
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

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
            int degree = outgoing.get(edge.from()) + incoming.get(edge.to());
            double balance = Double.isFinite(edge.equalizingVolume()) ? edge.equalizingVolume()
                    : (initial.getOrDefault(edge.from(), ContentCell.EMPTY).volume()
                    - initial.getOrDefault(edge.to(), ContentCell.EMPTY).volume()) * 0.5;
            bounded.add(new Request(edge.from(), edge.to(), Math.min(edge.volume(), balance * 2.0 / degree),
                    edge.capacity(), edge.contact(), edge.equalizingVolume()));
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
            component.sort(Comparator.comparingInt(r -> r.from().getY()));
            updates.putAll(settle(table, initial, component));
        }
        return updates;
    }

    private static Map<BlockPos, ContentCell> settle(ElementTable table, Map<BlockPos, ContentCell> initial,
                                                      List<Request> ordered) {
        Map<BlockPos, Double> supply = new TreeMap<>();
        Map<BlockPos, Double> falling = new TreeMap<>();
        Map<BlockPos, Double> lateral = new TreeMap<>();
        Map<BlockPos, Double> limits = new TreeMap<>();
        Map<BlockPos, Integer> exits = new TreeMap<>();
        for (var r : ordered) {
            exits.merge(r.from(), 1, Integer::sum);
            supply.merge(r.from(), r.volume(), Double::sum);
            var demand = r.from().getY() > r.to().getY() ? falling : lateral;
            demand.merge(r.to(), r.volume(), Double::sum);
            limits.merge(r.to(), Math.min(1.0, r.capacity()), Math::min);
        }
        var deliveries = new ArrayList<Delivery>();
        Map<BlockPos, Map<CompositionData, Double>> used = new TreeMap<>();
        Map<BlockPos, Double> outgoingVolume = new TreeMap<>();
        Map<BlockPos, Double> released = new TreeMap<>();
        for (var r : ordered) {
            ContentCell original = initial.getOrDefault(r.from(), ContentCell.EMPTY);
            double capacity = limits.get(r.to());
            double free = capacity - initial.getOrDefault(r.to(), ContentCell.EMPTY).volume();
            boolean down = r.from().getY() > r.to().getY();
            double reserved = falling.getOrDefault(r.to(), 0.0);
            double available = down ? free + released.getOrDefault(r.to(), 0.0)
                    : Math.max(0.0, free - reserved);
            double demand = down ? reserved : lateral.get(r.to());
            double ratio = Math.min(1.0, Math.min(original.volume() / supply.get(r.from()),
                    available / demand));
            if (!(ratio > 0)) {
                continue;
            }
            var plan = r.to().getY() < r.from().getY()
                    ? LiquidTransfer.planDownward(table, original, r.volume() * ratio)
                    : !r.contact().isEmpty()
                    ? LiquidTransfer.planContact(table, original, r.volume() * ratio, r.contact())
                    : LiquidTransfer.plan(table, original, ContentCell.EMPTY, r.volume() * ratio, LiquidVolume.FULL);
            if (plan != null) {
                ContentCell portion = plan.target();
                if (down && exits.get(r.from()) == 1) {
                    released.put(r.from(), portion.volume());
                }
                deliveries.add(new Delivery(r.from(), r.to(), portion, capacity));
                outgoingVolume.merge(r.from(), portion.volume(), Double::sum);
                var amounts = used.computeIfAbsent(r.from(), ignored -> new LinkedHashMap<>());
                portion.moles().forEach((species, amount) -> amounts.merge(species, amount, Double::sum));
            }
        }
        Map<BlockPos, Double> scales = new TreeMap<>();
        for (var entry : used.entrySet()) {
            ContentCell source = initial.getOrDefault(entry.getKey(), ContentCell.EMPTY);
            double scale = Math.min(1.0, source.volume() / outgoingVolume.get(entry.getKey()));
            for (var part : entry.getValue().entrySet()) {
                scale = Math.min(scale, source.moles().getOrDefault(part.getKey(), 0.0) / part.getValue());
            }
            scales.put(entry.getKey(), scale);
        }
        Map<BlockPos, ContentCell> next = new TreeMap<>();
        for (var entry : used.entrySet()) {
            ContentCell source = initial.getOrDefault(entry.getKey(), ContentCell.EMPTY);
            double scale = scales.get(entry.getKey());
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            entry.getValue().forEach((species, amount) -> amounts.put(species, amount * scale));
            double volume = outgoingVolume.get(entry.getKey()) * scale;
            ContentCell rest = source.removeFraction(amounts, volume);
            if (!(scale > 0.0) || !LiquidPhaseChange.debited(source, rest, amounts)) {
                return Map.of();
            }
            next.put(entry.getKey(), rest);
        }
        for (var delivery : deliveries) {
            ContentCell target = next.getOrDefault(delivery.to(), initial.getOrDefault(delivery.to(), ContentCell.EMPTY));
            double scale = scales.get(delivery.from());
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            delivery.portion().moles().forEach((species, amount) -> amounts.put(species, amount * scale));
            double volume = delivery.portion().volume() * scale;
            if (volume + target.volume() > delivery.capacity() + 8 * Math.ulp(delivery.capacity())) {
                return Map.of();
            }
            ContentCell moved = new ContentCell(volume, amounts, delivery.portion().temperature());
            ContentCell merged = LiquidTransfer.credit(table, target, moved);
            if (merged == null) {
                return Map.of();
            }
            next.put(delivery.to(), merged);
        }
        return next;
    }
}
