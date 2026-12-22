package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import net.minecraft.core.registries.BuiltInRegistries;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Reservoir {
    public record Sample(CompositionData composition, double temperature, double capacity) {
    }

    public static boolean inject(ServerLevel level, BlockPos pos, ContentCell cell) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || cell.empty()) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        ReservoirHeat.State before = ReservoirHeat.state(level, entry, pos);
        if (table == null || before == null) {
            return false;
        }
        ReservoirHeat.State result = planInjection(table, cell, before);
        if (result == null || ReservoirHeat.state(level, entry, pos) != before) {
            return false;
        }
        ReservoirHeat.set(level, entry, pos, result);
        return true;
    }

    static ReservoirHeat.State planInjection(ElementTable table, ContentCell cell, ReservoirHeat.State before) {
        if (table == null || cell == null || cell.empty() || before == null) {
            return null;
        }
        ReservoirHeat.State next = before;
        double inputVolume = 0.0;
        for (var species : cell.moles().entrySet()) {
            double concentration = ContentCell.molesPerVolume(table, species.getKey());
            if (!(concentration > 0.0) || !Double.isFinite(concentration)) {
                return null;
            }
            double volume = species.getValue() / concentration;
            if (!(volume > 0.0) || !Double.isFinite(volume)) {
                return null;
            }
            inputVolume += volume;
            next = next.inject(species.getKey(), volume, cell.temperature());
        }
        if (Math.abs(inputVolume - cell.volume()) > cell.volume() * 1.0e-9
                || Math.abs(next.volume() - before.volume() - inputVolume) > inputVolume * 1.0e-9) {
            return null;
        }
        double heat = before.heat() + HeatCapacity.of(table, cell) * cell.temperature();
        if (!Double.isFinite(heat)) {
            return null;
        }
        return new ReservoirHeat.State(heat, next.volume(), next.baseVolume(), next.baseTemperature(),
                next.heatCapacity(), next.recharge(), next.species());
    }

    record Exchange(ContentCell field, ReservoirHeat.State reservoir) {}

    private record Contact(List<Double> layers, double area) {}

    private static Contact contact(ElementTable table, ContentCell source, List<AABB> shape,
                                   Direction face, List<AABB> otherShape) {
        var layers = LiquidLayers.of(table, source);
        var areas = new double[layers.size()];
        new WettedFaces(layers, shape).add(areas, face, 1.0, otherShape);
        var result = new ArrayList<Double>(areas.length);
        double total = 0.0;
        for (double area : areas) {
            total += area;
            result.add(area);
        }
        return new Contact(result, Math.min(1.0, total));
    }

    static boolean exchangeBlock(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity holder) {
        ElementTable table = ElementTableHolder.get();
        ContentCell cell = holder.cell();
        if (table == null || holder.recovering() || cell.empty()) {
            return false;
        }
        for (Direction face : List.of(Direction.DOWN, Direction.UP, Direction.NORTH,
                Direction.SOUTH, Direction.WEST, Direction.EAST)) {
            BlockPos other = pos.relative(face);
            if (!level.hasChunkAt(other) || level.isOutsideBuildHeight(other)) {
                continue;
            }
            ReservoirRules.Entry entry = entryAt(level, other);
            if (entry == null || !ReservoirHeat.hasStoredAt(level, entry, other)) {
                continue;
            }
            ReservoirHeat.State before = ReservoirHeat.state(level, entry, other);
            if (before == null || before.species().isEmpty() || !(before.volume() > 0.0)) {
                continue;
            }
            var legacyState = level.getBlockState(other);
            var legacyShape = LiquidFieldManager.waterlogged(legacyState)
                    ? legacyState.getShape(level, other).toAabbs() : List.<AABB>of();
            double capacity = LiquidFieldManager.waterlogged(legacyState)
                    ? ContentCapacity.of(legacyState, level, other) : LiquidVolume.FULL;
            ContentCell sample = surface(table, before, Math.min(capacity, before.volume()));
            if (sample.empty()) {
                continue;
            }
            var legacyFaces = new WettedFaces(LiquidLayers.of(table, sample), legacyShape);
            var blockFaces = new WettedFaces(LiquidLayers.of(table, cell), List.of());
            double legacyHeight = legacyFaces.surface();
            double difference = cell.volume() - legacyHeight;
            boolean intoReservoir = face == Direction.DOWN
                    || face.getAxis().isHorizontal() && difference > 0.0;
            boolean fromReservoir = face == Direction.UP
                    || face.getAxis().isHorizontal() && difference < 0.0;
            Exchange plan = null;
            if (intoReservoir) {
                Contact opening = contact(table, cell, List.of(), face, legacyShape);
                double limit = face == Direction.DOWN ? cell.volume() : difference * LiquidFieldTicker.SHARE;
                double wanted = limit * opening.area();
                var moving = face == Direction.DOWN
                        ? LiquidTransfer.planDownward(table, cell, wanted)
                        : LiquidTransfer.planContact(table, cell,
                        Math.min(wanted, blockFaces.equalizingVolume(legacyFaces)), opening.layers());
                var updated = moving == null ? null : planInjection(table, moving.target(), before);
                if (updated != null) {
                    plan = new Exchange(moving.source(), updated);
                }
            } else if (fromReservoir && cell.volume() < LiquidVolume.FULL) {
                Contact opening = contact(table, sample, legacyShape, face.getOpposite(), List.of());
                double limit = face == Direction.UP ? LiquidVolume.FULL - cell.volume()
                        : -difference * LiquidFieldTicker.SHARE;
                double wanted = Math.min(LiquidVolume.FULL - cell.volume(), limit * opening.area());
                var moving = face == Direction.UP
                        ? LiquidTransfer.planDownward(table, sample, wanted)
                        : LiquidTransfer.planContact(table, sample,
                        Math.min(wanted, legacyFaces.equalizingVolume(blockFaces)), opening.layers());
                if (moving != null) {
                    plan = planWithdrawal(table, cell, before, moving.target());
                }
            }
            if (plan == null || holder.cell() != cell || level.getBlockEntity(pos) != holder
                    || ReservoirHeat.state(level, entry, other) != before) {
                continue;
            }
            ReservoirHeat.set(level, entry, other, plan.reservoir());
            holder.markTransport(level);
            if (fromReservoir) {
                holder.receiveCell(plan.field());
            } else {
                holder.setCell(plan.field());
            }
            if (holder.cell().empty()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            } else {
                var fluid = level.getFluidState(pos).getType();
                level.scheduleTick(pos, fluid, Math.max(1, fluid.getTickDelay(level)));
            }
            var fluid = level.getFluidState(other).getType();
            level.scheduleTick(other, fluid, Math.max(1, fluid.getTickDelay(level)));
            return true;
        }
        return false;
    }

    static Exchange planGravity(ElementTable table, ContentCell cell, ReservoirHeat.State state, boolean intoReservoir) {
        return planGravity(table, cell, state, intoReservoir, Double.POSITIVE_INFINITY);
    }

    private static Exchange planGravity(ElementTable table, ContentCell cell, ReservoirHeat.State state,
                                        boolean intoReservoir, double limit) {
        if (intoReservoir) {
            ReservoirHeat.State result = planInjection(table, cell, state);
            return result == null ? null : new Exchange(ContentCell.EMPTY, result);
        }
        if (table == null || cell == null || state == null || state.species().isEmpty()
                || !(state.volume() > 0.0) || !(state.baseVolume() > 0.0)) {
            return null;
        }
        double requested = Math.min(limit, Math.min(state.volume(), LiquidVolume.FULL - cell.volume()));
        if (!(requested > 0.0) || !Double.isFinite(requested)) {
            return null;
        }
        ContentCell surface = surface(table, state, Math.min(LiquidVolume.FULL, state.volume()));
        LiquidTransfer selected = LiquidTransfer.planDownward(table, surface, requested);
        return selected == null ? null : planWithdrawal(table, cell, state, selected.target());
    }

    static ContentCell surface(ElementTable table, ReservoirHeat.State state, double volume) {
        if (table == null || state == null || !(volume > 0.0) || !Double.isFinite(volume)) {
            return ContentCell.EMPTY;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        for (var part : state.species().entrySet()) {
            double amount = ContentCell.molesPerVolume(table, part.getKey()) * part.getValue() * volume;
            if (!(amount > 0.0) || !Double.isFinite(amount)) {
                return ContentCell.EMPTY;
            }
            amounts.put(part.getKey(), amount);
        }
        return new ContentCell(volume, amounts, state.temperature());
    }

    private static Exchange planWithdrawal(ElementTable table, ContentCell cell, ReservoirHeat.State state,
                                           ContentCell moving) {
        double movedVolume = moving.volume();
        double volume = state.volume() - movedVolume;
        if (!(movedVolume > 0.0) || !(volume >= 0.0)
                || Math.abs((state.volume() - volume) - movedVolume) > movedVolume * 1.0e-9) {
            return null;
        }
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        double sumMoved = 0.0;
        for (var part : state.species().entrySet()) {
            double concentration = ContentCell.molesPerVolume(table, part.getKey());
            if (!(concentration > 0.0) || !Double.isFinite(concentration)) {
                return null;
            }
            double removed = moving.moles().getOrDefault(part.getKey(), 0.0) / concentration;
            double original = part.getValue() * state.volume();
            double left = original - removed;
            if (!Double.isFinite(removed) || removed < 0.0 || left < 0.0
                    || Math.abs((original - left) - removed) > Math.max(8 * Math.ulp(original), removed * 1.0e-9)) {
                return null;
            }
            if (left > 0.0) {
                remaining.put(part.getKey(), left);
            }
            sumMoved += removed;
        }
        if (moving.empty() || !state.species().keySet().containsAll(moving.moles().keySet())
                || Math.abs(sumMoved - movedVolume) > movedVolume * 1.0e-9) {
            return null;
        }
        double capacity = state.heatCapacity() * volume / state.baseVolume()
                + HeatCapacity.of(table, moving);
        double temperature = state.heat() / capacity;
        if (!Double.isFinite(temperature) || HeatRules.Holder.get().clamp(temperature) != temperature) {
            return null;
        }
        ContentCell next = LiquidTransfer.credit(table, cell, moving.withTemperature(temperature));
        if (next == null) {
            return null;
        }
        double heat = HeatCapacity.of(table, cell) * cell.temperature()
                - HeatCapacity.of(table, next) * next.temperature();
        var updated = new ReservoirHeat.State(state.heat() + heat, volume, state.baseVolume(),
                state.baseTemperature(), state.heatCapacity(), state.recharge(), remaining);
        for (var part : remaining.entrySet()) {
            double represented = updated.species().getOrDefault(part.getKey(), 0.0) * volume;
            if (Math.abs(represented - part.getValue())
                    > Math.max(8 * Math.ulp(part.getValue()), part.getValue() * 1.0e-9)) {
                return null;
            }
        }
        if (!Double.isFinite(updated.temperature()) || HeatRules.Holder.get().clamp(updated.temperature()) != updated.temperature()
                || Math.abs((updated.heat() - state.heat()) - heat) > Math.abs(heat) * 1.0e-9) {
            return null;
        }
        return new Exchange(next, updated);
    }

    static boolean gravity(ServerLevel level, ContentField field, BlockPos pos, ContentCell cell,
                           boolean intoReservoir) {
        BlockPos other = intoReservoir ? pos.below() : pos.above();
        if (!level.hasChunkAt(other) || level.getFluidState(other).isEmpty()
                || !level.getBlockState(other).getCollisionShape(level, other).isEmpty()) {
            return false;
        }
        var rule = entryAt(level, other);
        if (rule == null) {
            return false;
        }
        var current = ReservoirHeat.state(level, rule, other);
        var plan = planGravity(ElementTableHolder.get(), cell, current, intoReservoir);
        if (plan == null || field.cell(pos) != cell || ReservoirHeat.state(level, rule, other) != current) {
            return false;
        }
        ReservoirHeat.set(level, rule, other, plan.reservoir());
        field.markTransport(level, pos);
        field.put(pos, plan.field());
        LiquidFieldManager.clearWaterlogged(level, pos);
        return true;
    }

    static boolean releaseDown(ServerLevel level, BlockPos source) {
        if (!level.hasChunkAt(source) || level.isOutsideBuildHeight(source)) {
            return false;
        }
        ReservoirRules.Entry entry = entryAt(level, source);
        if (entry == null || !ReservoirHeat.hasStoredAt(level, entry, source)) {
            return false;
        }
        BlockPos target = source.below();
        if (!emptyOutlet(level, target)) {
            return false;
        }
        ContentField field = ContentField.get(level);
        ElementTable table = ElementTableHolder.get();
        ReservoirHeat.State before = ReservoirHeat.state(level, entry, source);
        if (table == null || before == null || before.volume() <= 0.0) {
            return false;
        }
        var sourceState = level.getBlockState(source);
        var sourceShape = LiquidFieldManager.waterlogged(sourceState)
                ? sourceState.getShape(level, source).toAabbs() : List.<AABB>of();
        double sourceCapacity = LiquidFieldManager.waterlogged(sourceState)
                ? ContentCapacity.of(sourceState, level, source) : LiquidVolume.FULL;
        ContentCell surface = surface(table, before, Math.min(sourceCapacity, before.volume()));
        var layers = LiquidLayers.of(table, surface);
        var areas = new double[layers.size()];
        var targetState = level.getBlockState(target);
        var targetShape = ContentCapacity.free(targetState) ? List.<AABB>of()
                : targetState.getShape(level, target).toAabbs();
        new WettedFaces(layers, sourceShape).add(areas, Direction.DOWN, 1.0, targetShape);
        double area = areas.length == 0 ? 0.0 : areas[0];
        double capacity = ContentCapacity.of(targetState, level, target);
        LiquidTransfer transfer = LiquidTransfer.planDownward(table, surface,
                Math.min(capacity, surface.volume()) * area);
        Exchange plan = transfer == null ? null : planWithdrawal(table, ContentCell.EMPTY, before, transfer.target());
        if (plan == null || ReservoirHeat.state(level, entry, source) != before || !emptyOutlet(level, target)) {
            return false;
        }
        ReservoirHeat.set(level, entry, source, plan.reservoir());
        field.markTransport(level, target);
        field.put(target, plan.field());
        LiquidFieldManager.sync(level, target);
        return true;
    }

    static boolean emptyOutlet(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)
                || !ContentField.get(level).cell(pos).empty()) {
            return false;
        }
        var state = level.getBlockState(pos);
        return (state.isAir() || state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !state.getValue(BlockStateProperties.WATERLOGGED))
                && ContentCapacity.of(state, level, pos) > 0.0;
    }

    static boolean sideOutlet(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) {
            return false;
        }
        var state = level.getBlockState(pos);
        ContentCell cell = ContentField.get(level).cell(pos);
        return (state.isAir() || state.hasProperty(BlockStateProperties.WATERLOGGED)
                && (!state.getValue(BlockStateProperties.WATERLOGGED) || !cell.empty()))
                && ContentCapacity.of(state, level, pos) > cell.volume();
    }

    public static boolean tickLegacy(ServerLevel level, BlockPos source, FluidState fluid) {
        ReservoirRules.Entry entry = entryAt(level, source);
        if (entry == null || !ReservoirHeat.hasStoredAt(level, entry, source)) {
            return false;
        }
        ReservoirHeat.State stored = ReservoirHeat.state(level, entry, source);
        if (stored != null && stored.volume() <= 0.0) {
            ReservoirHeat.moveRepresentative(level, entry, source);
            if (LiquidFieldManager.waterlogged(level.getBlockState(source))) {
                LiquidFieldManager.clearWaterlogged(level, source);
            } else {
                level.setBlock(source, Blocks.AIR.defaultBlockState(), 3);
            }
            ReservoirBody.invalidate(level, source);
            return true;
        }
        if (!fluid.isSource() && InfiniteWaterSupply.promoteLegacy(level, source)) {
            return true;
        }
        boolean created = InfiniteWaterSupply.createAdjacent(level, source);
        boolean moved = releaseDown(level, source);
        if (!moved) {
            moved = releaseSides(level, source, entry, fluid);
        }
        if (moved || created) {
            level.scheduleTick(source, fluid.getType(), Math.max(1, fluid.getType().getTickDelay(level)));
        }
        return true;
    }

    private static boolean releaseSides(ServerLevel level, BlockPos source, ReservoirRules.Entry entry,
                                        FluidState fluid) {
        ElementTable table = ElementTableHolder.get();
        ReservoirHeat.State before = ReservoirHeat.state(level, entry, source);
        if (table == null || before == null || before.volume() <= 0.0) {
            return false;
        }
        var sourceState = level.getBlockState(source);
        var shape = LiquidFieldManager.waterlogged(sourceState)
                ? sourceState.getShape(level, source).toAabbs() : List.<AABB>of();
        double capacity = LiquidFieldManager.waterlogged(sourceState)
                ? ContentCapacity.of(sourceState, level, source) : LiquidVolume.FULL;
        ContentCell surface = surface(table, before, Math.min(capacity, before.volume()));
        var layers = LiquidLayers.of(table, surface);
        if (layers.isEmpty()) {
            return false;
        }
        var faces = new WettedFaces(layers, shape);
        var field = ContentField.get(level);
        var requests = new ArrayList<LiquidBatch.Request>();
        var initial = new TreeMap<BlockPos, ContentCell>();
        initial.put(source, surface);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos target = source.relative(direction);
            if (!sideOutlet(level, target)) {
                continue;
            }
            var targetState = level.getBlockState(target);
            var targetShape = ContentCapacity.free(targetState) ? List.<AABB>of()
                    : targetState.getShape(level, target).toAabbs();
            double targetCapacity = ContentCapacity.of(targetState, level, target);
            ContentCell targetCell = field.cell(target);
            var targetFaces = new WettedFaces(LiquidLayers.of(table, targetCell), targetShape);
            var areas = new double[layers.size()];
            faces.add(areas, direction, 1.0, targetShape);
            double area = 0.0;
            var contacts = new ArrayList<Double>(areas.length);
            for (double part : areas) {
                area += part;
                contacts.add(part);
            }
            double requested = Math.max(0.0, faces.surface() - targetFaces.surface())
                    * LiquidFieldTicker.SHARE * Math.min(1.0, area);
            double balance = faces.equalizingVolume(targetFaces);
            if (requested > 0.0 && balance > 0.0) {
                requests.add(new LiquidBatch.Request(source, target, requested, targetCapacity, contacts, balance));
                initial.put(target, targetCell);
            }
        }
        if (requests.isEmpty()) {
            return false;
        }
        var updates = LiquidBatch.spread(table, initial, requests);
        if (updates.remove(source) == null || updates.isEmpty()) {
            return false;
        }
        var amounts = new LinkedHashMap<CompositionData, Double>();
        var portions = new TreeMap<BlockPos, ContentCell>();
        double volume = 0.0;
        for (var update : updates.entrySet()) {
            ContentCell previous = initial.get(update.getKey());
            if (!sideOutlet(level, update.getKey()) || !field.cell(update.getKey()).equals(previous)) {
                return false;
            }
            double added = update.getValue().volume() - previous.volume();
            var components = new LinkedHashMap<CompositionData, Double>();
            for (var part : update.getValue().moles().entrySet()) {
                double difference = part.getValue() - previous.moles().getOrDefault(part.getKey(), 0.0);
                if (difference > 0.0) {
                    components.put(part.getKey(), difference);
                    amounts.merge(part.getKey(), difference, Double::sum);
                }
            }
            if (!(added > 0.0) || components.isEmpty()) {
                return false;
            }
            volume += added;
            portions.put(update.getKey(), new ContentCell(added, components, surface.temperature()));
        }
        var moving = new ContentCell(volume, amounts, surface.temperature());
        Exchange plan = planWithdrawal(table, ContentCell.EMPTY, before, moving);
        if (plan == null || ReservoirHeat.state(level, entry, source) != before) {
            return false;
        }
        var results = new TreeMap<BlockPos, ContentCell>();
        for (var portion : portions.entrySet()) {
            ContentCell merged = LiquidTransfer.credit(table, initial.get(portion.getKey()),
                    portion.getValue().withTemperature(plan.field().temperature()));
            if (merged == null) {
                return false;
            }
            results.put(portion.getKey(), merged);
        }
        ReservoirHeat.set(level, entry, source, plan.reservoir());
        for (BlockPos pos : results.keySet()) {
            field.markTransport(level, pos);
        }
        field.putAll(results);
        for (BlockPos pos : results.keySet()) {
            LiquidFieldManager.clearWaterlogged(level, pos);
        }
        LiquidFieldManager.sync(level, results.keySet());
        return true;
    }

    static boolean exchangeSide(ServerLevel level, ContentField field, BlockPos target, ContentCell cell,
                                double rate) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || cell == null) {
            return false;
        }
        var targetState = level.getBlockState(target);
        var targetShape = ContentCapacity.free(targetState) ? List.<AABB>of()
                : targetState.getShape(level, target).toAabbs();
        var targetLayers = LiquidLayers.of(table, cell);
        var targetFaces = new WettedFaces(targetLayers, targetShape);
        double targetHeight = targetFaces.surface();
        double capacity = LiquidFieldManager.capacity(level, target);
        double free = capacity - cell.volume();
        for (var face : Direction.Plane.HORIZONTAL) {
            BlockPos source = target.relative(face);
            if (!level.hasChunkAt(source)) {
                continue;
            }
            ReservoirRules.Entry entry = entryAt(level, source);
            if (entry == null || !ReservoirHeat.hasStoredAt(level, entry, source)) {
                continue;
            }
            ReservoirHeat.State before = ReservoirHeat.state(level, entry, source);
            if (before == null || before.species().isEmpty()) {
                continue;
            }
            var sourceState = level.getBlockState(source);
            var sourceShape = LiquidFieldManager.waterlogged(sourceState)
                    ? sourceState.getShape(level, source).toAabbs() : List.<AABB>of();
            double sourceCapacity = LiquidFieldManager.waterlogged(sourceState)
                    ? ContentCapacity.of(sourceState, level, source) : LiquidVolume.FULL;
            ContentCell surface = surface(table, before, Math.min(sourceCapacity, before.volume()));
            var layers = LiquidLayers.of(table, surface);
            if (layers.isEmpty()) {
                continue;
            }
            var sourceFaces = new WettedFaces(layers, sourceShape);
            double difference = sourceFaces.surface() - targetHeight;
            if (difference < 0.0 && !cell.empty()) {
                var areas = new double[targetLayers.size()];
                targetFaces.add(areas, face, 1.0, sourceShape);
                double contact = 0.0;
                var contacts = new ArrayList<Double>(areas.length);
                for (double area : areas) {
                    contact += area;
                    contacts.add(area);
                }
                var selected = LiquidTransfer.planContact(table, cell,
                        Math.min(targetFaces.equalizingVolume(sourceFaces), -difference * rate * Math.min(1.0, contact)), contacts);
                var updated = selected == null ? null : planInjection(table, selected.target(), before);
                if (updated != null && field.cell(target) == cell
                        && ReservoirHeat.state(level, entry, source) == before) {
                    ReservoirHeat.set(level, entry, source, updated);
                    field.markTransport(level, target);
                    field.put(target, selected.source());
                    LiquidFieldManager.clearWaterlogged(level, target);
                    var fluid = level.getFluidState(source).getType();
                    level.scheduleTick(source, fluid, Math.max(1, fluid.getTickDelay(level)));
                    return true;
                }
                continue;
            }
            if (!(difference > 0.0) || !(free > 0.0)) {
                continue;
            }
            var areas = new double[layers.size()];
            sourceFaces.add(areas, face.getOpposite(), 1.0, targetShape);
            double contact = 0.0;
            var contacts = new ArrayList<Double>(areas.length);
            for (double area : areas) {
                contact += area;
                contacts.add(area);
            }
            LiquidTransfer selected = LiquidTransfer.planContact(table, surface,
                    Math.min(sourceFaces.equalizingVolume(targetFaces), Math.min(free, difference * rate * Math.min(1.0, contact))), contacts);
            Exchange plan = selected == null ? null : planWithdrawal(table, cell, before, selected.target());
            if (plan == null || field.cell(target) != cell
                    || ReservoirHeat.state(level, entry, source) != before) {
                continue;
            }
            ReservoirHeat.set(level, entry, source, plan.reservoir());
            field.markTransport(level, target);
            field.put(target, plan.field());
            var fluid = level.getFluidState(source).getType();
            level.scheduleTick(source, fluid, Math.max(1, fluid.getTickDelay(level)));
            return true;
        }
        return false;
    }

    public record Extraction(Sample sample, double volume, ContentCell cell) {
        public Extraction(Sample sample, double volume) {
            this(sample, volume, ContentCell.fromVolume(ElementTableHolder.get(), sample.composition(), volume,
                    sample.temperature()));
        }
    }

    private Reservoir() {
    }

    public static ReservoirRules.Entry entryAt(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return null;
        }
        ContentField field = ContentField.get(level);
        if (field.nativeOwned(pos) || !field.cell(pos).empty()) {
            return null;
        }
        FluidState state = level.getFluidState(pos);
        if (state.isEmpty()) {
            return null;
        }
        for (ReservoirRules.Entry entry : ReservoirRules.Holder.get().reservoirs()) {
            if (matches(state, entry.fluid())) {
                return entry;
            }
        }
        return null;
    }

    public static Sample at(ServerLevel level, BlockPos pos) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null) {
            return null;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null || state.volume() <= 1.0e-9) {
            return null;
        }
        return sample(entry, state, state.composition());
    }

    public static boolean inject(ServerLevel level, BlockPos pos, CompositionData composition,
                                 double volume, double temperature) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || composition == null || composition.empty() || volume <= 0.0) {
            return false;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null) {
            return false;
        }
        ReservoirHeat.set(level, entry, pos,
                state.inject(composition, volume, temperature));
        return true;
    }

    public static boolean dissolve(ServerLevel level, BlockPos pos, CompositionData species,
                                   double volume, double temperature) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || volume <= 0.0) {
            return false;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null || state.volume() <= 0.0) {
            return false;
        }
        ReservoirHeat.State next = state.inject(species, volume, temperature);
        ElementTable table = ElementTableHolder.get();
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        next.species().forEach((key, share) -> amounts.put(key,
                ContentCell.molesPerVolume(table, key) * share * next.volume()));
        if (!Solubility.accepts(table, amounts, species, next.temperature())) {
            return false;
        }
        ReservoirHeat.set(level, entry, pos, next);
        return true;
    }

    public static Extraction extract(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT);
    }

    public static Extraction extractMixture(ServerLevel level, BlockPos pos, double volume) {
        var plan = previewMixture(level, pos, volume);
        return plan != null && plan.commit(level, pos) ? plan.result() : null;
    }

    public static Extraction extractLiquid(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT,
                ReservoirHeat.PhaseFilter.LIQUID);
    }

    public static Extraction extractGas(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT,
                ReservoirHeat.PhaseFilter.GAS);
    }

    public static Extraction extractSolid(ServerLevel level, BlockPos pos, double volume) {
        return extract(level, pos, volume, ReservoirHeat.Selector.DOMINANT,
                ReservoirHeat.PhaseFilter.SOLID);
    }

    public static Extraction extract(ServerLevel level, BlockPos pos, double volume,
                                     ReservoirHeat.Selector selector) {
        return extract(level, pos, volume, selector, ReservoirHeat.PhaseFilter.ANY);
    }

    public static Extraction extract(ServerLevel level, BlockPos pos, double volume,
                                     ReservoirHeat.Selector selector,
                                     ReservoirHeat.PhaseFilter phaseFilter) {
        var plan = preview(level, pos, volume, selector, phaseFilter);
        return plan != null && plan.commit(level, pos) ? plan.result() : null;
    }

    record Withdrawal(ReservoirRules.Entry entry, ReservoirHeat.State before,
                      ReservoirHeat.State after, Extraction result) {
        boolean commit(ServerLevel level, BlockPos pos) {
            if (!level.hasChunkAt(pos) || entryAt(level, pos) != entry
                    || ReservoirHeat.state(level, entry, pos) != before) {
                return false;
            }
            ReservoirHeat.set(level, entry, pos, after);
            return true;
        }
    }

    static Withdrawal previewMixture(ServerLevel level, BlockPos pos, double requested) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        ElementTable table = ElementTableHolder.get();
        if (entry == null || table == null || !Double.isFinite(requested) || requested <= 0.0) {
            return null;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null || !(state.volume() > 0.0) || state.species().isEmpty()) {
            return null;
        }
        double taken = Math.min(LiquidVolume.FULL, Math.min(requested, state.volume()));
        double restVolume = state.volume() - taken;
        if (!(taken > 0.0) || Math.abs((state.volume() - restVolume) - taken) > taken * 1.0e-9) {
            return null;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        for (var part : state.species().entrySet()) {
            double amount = ContentCell.molesPerVolume(table, part.getKey()) * part.getValue() * taken;
            if (!(amount > 0.0) || !Double.isFinite(amount)) {
                return null;
            }
            amounts.put(part.getKey(), amount);
        }
        ContentCell provisional = new ContentCell(taken, amounts, state.temperature());
        Sample originalSample = sample(entry, state, state.composition());
        if (provisional.empty() || originalSample == null || !(state.baseVolume() > 0.0)) {
            return null;
        }
        double movedCapacity = HeatCapacity.of(table, provisional);
        double remainingCapacity = state.heatCapacity() * restVolume / state.baseVolume();
        double totalCapacity = movingCapacity(movedCapacity, remainingCapacity);
        if (!(totalCapacity > 0.0)) {
            return null;
        }
        double temperature = state.heat() / totalCapacity;
        if (!Double.isFinite(temperature) || HeatRules.Holder.get().clamp(temperature) != temperature) {
            return null;
        }
        ContentCell cell = provisional.withTemperature(temperature);
        double remainingHeat = state.heat() - movedCapacity * temperature;
        if (!Double.isFinite(remainingHeat) || remainingHeat < 0.0) {
            return null;
        }
        Sample sample = new Sample(originalSample.composition(), temperature, originalSample.capacity());
        var after = new ReservoirHeat.State(remainingHeat, restVolume,
                state.baseVolume(), state.baseTemperature(), state.heatCapacity(), state.recharge(), state.species());
        return new Withdrawal(entry, state, after, new Extraction(sample, taken, cell));
    }

    private static double movingCapacity(double moved, double remaining) {
        return moved > 0.0 && Double.isFinite(moved) && remaining >= 0.0 && Double.isFinite(remaining)
                ? moved + remaining : 0.0;
    }

    static Withdrawal preview(ServerLevel level, BlockPos pos, double volume,
                              ReservoirHeat.Selector selector, ReservoirHeat.PhaseFilter phaseFilter) {
        ReservoirRules.Entry entry = entryAt(level, pos);
        if (entry == null || ElementTableHolder.get() == null) {
            return null;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, entry, pos);
        if (state == null) {
            return null;
        }
        ReservoirBody.Body body = ReservoirBody.body(level, pos, entry);
        double pressure = ReservoirBody.averagePressure(level, entry, body);
        ReservoirHeat.Extraction extraction = state.extract(volume, selector, phaseFilter,
                pressure);
        if (extraction.volume() <= 1.0e-9) {
            return null;
        }
        Sample sample = sample(entry, state, extraction.composition());
        if (sample == null) {
            return null;
        }
        return new Withdrawal(entry, state, extraction.state(), new Extraction(sample, extraction.volume()));
    }

    private static Sample sample(ReservoirRules.Entry entry, ReservoirHeat.State state,
                                 CompositionData requested) {
        ElementTable table = ElementTableHolder.get();
        CompositionData composition = requested;
        if (composition == null || composition.empty()) {
            composition = state.composition();
        }
        if (composition == null || composition.empty()) {
            composition = ReservoirHeat.compositionOf(entry);
        }
        List<ElementCount> counts = composition.counts();
        if (counts.isEmpty()) {
            return null;
        }
        String formula = composition.formula();
        if (table != null && formula.isEmpty()) {
            formula = GasSubstance.of(table, counts).formula();
        }
        return new Sample(new CompositionData(formula, composition.identity()), state.temperature(),
                state.effectiveCapacity());
    }

    static boolean matches(FluidState state, String fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        ResourceLocation id = ResourceLocation.tryParse(
                fluid.startsWith("#") ? fluid.substring(1) : fluid);
        if (id == null) {
            return false;
        }
        if (fluid.startsWith("#")) {
            TagKey<Fluid> tag = TagKey.create(Registries.FLUID, id);
            return state.is(tag);
        }
        return state.getType() == BuiltInRegistries.FLUID.get(id);
    }
}
