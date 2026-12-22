package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.FluidCheckpoint;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.WeakHashMap;

public final class LiquidFieldTicker {
    static final double SHARE = 0.4;
    private static final double EVAPORATION_SCALE = 0.05;
    private static final long EVAPORATION_INTERVAL = 20L;
    private static final int EVAPORATION_BUDGET = 64;
    private static final int CONTACT_POSITION_BUDGET = 20;
    private static final Map<ServerLevel, BlockPos> CONTACT_CURSOR = new WeakHashMap<>();
    private static final Map<ServerLevel, BlockPos> EVAPORATION_CURSOR = new WeakHashMap<>();

    private LiquidFieldTicker() {
    }

    public static void tick(ServerLevel level) {
        if (FluidServerRuntime.deferOldChain(level)) {
            return;
        }
        NativeLiquidBridge.scanLoaded(level);
        LiquidFieldManager.retryDisplaced(level);
        if (level.getGameTime() % 200L == 0L) {
            LiquidCellArchive.reconcile(level);
        }
        ContentField field = ContentField.get(level);
        var contacts = field.after(CONTACT_CURSOR.get(level), CONTACT_POSITION_BUDGET);
        for (BlockPos pos : contacts) {
            CONTACT_CURSOR.put(level, pos);
            if (level.hasChunkAt(pos)) {
                InfiniteWaterSupply.tickField(level, pos);
                NativeLiquidBridge.contact(level, pos);
            }
        }
        if (contacts.isEmpty()) {
            CONTACT_CURSOR.remove(level);
        }
        conduct(level);
        relax(level);
        if (level.getGameTime() % EVAPORATION_INTERVAL == 0L) {
            evaporate(level);
        }
        ReservoirHeat.tick(level);
        TreeSet<BlockPos> changed = new TreeSet<>();
        LiquidCellIndex.resume(level);
        LiquidGravity.tick(level, field, changed);
        spreadField(level, field, field.positions(), changed);
        diffuseFields(level, field, changed);
        ElementTable reactionTable = ElementTableHolder.get();
        if (reactionTable != null) {
            for (BlockPos pos : field.positions()) {
                ContentCell cell = field.cell(pos);
                if (cell.empty() || !level.hasChunkAt(pos)) {
                    continue;
                }
                ContentCell reacted = LiquidReaction.reactWithReservoir(level, pos, cell, reactionTable);
                if (reacted != cell) {
                    field.put(pos, reacted);
                    LiquidFieldManager.clearWaterlogged(level, pos);
                    changed.add(pos);
                }
            }
        }
        field.refreshIrrigation(level);
        syncChanged(level, changed);
        LiquidFieldManager.flushSync(level);
    }

    private static void syncChanged(ServerLevel level, Collection<BlockPos> changed) {
        if (!changed.isEmpty()) {
            LiquidFieldManager.sync(level, changed);
        }
    }

    private static void diffuseFields(ServerLevel level, ContentField field, Collection<BlockPos> changed) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        for (BlockPos pos : field.positions()) {
            if (level.getGameTime() % 20L != Math.floorMod(pos.asLong(), 20L) || !level.hasChunkAt(pos)) {
                continue;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos other = pos.relative(direction);
                if (!level.hasChunkAt(other)) {
                    continue;
                }
                ContentCell first = field.cell(pos);
                ContentCell second = field.cell(other);
                SubstanceLiquidBlockEntity holder = null;
                if (second.empty()) {
                    if (!(level.getBlockEntity(other) instanceof SubstanceLiquidBlockEntity entity)
                            || entity.recovering() || entity.cell().empty()) {
                        continue;
                    }
                    holder = entity;
                    second = entity.cell();
                } else if (direction != Direction.EAST && direction != Direction.SOUTH) {
                    continue;
                }
                if (first.empty()) {
                    continue;
                }
                BlockState firstState = level.getBlockState(pos);
                BlockState secondState = level.getBlockState(other);
                var firstShape = ContentCapacity.free(firstState) ? List.<AABB>of()
                        : firstState.getShape(level, pos).toAabbs();
                var secondShape = holder != null || ContentCapacity.free(secondState) ? List.<AABB>of()
                        : secondState.getShape(level, other).toAabbs();
                if (holder != null && Math.abs(new WettedFaces(LiquidLayers.of(table, first), firstShape).surface()
                        - second.volume()) > 1.0e-9) {
                    continue;
                }
                var plan = LiquidDiffusion.plan(table, first, firstShape, second, secondShape, direction);
                if (plan != null) {
                    field.put(pos, plan.first());
                    if (holder == null) {
                        field.put(other, plan.second());
                        LiquidFieldManager.clearWaterlogged(level, other);
                        changed.add(other);
                    } else {
                        holder.receiveCell(plan.second());
                    }
                    LiquidFieldManager.clearWaterlogged(level, pos);
                    changed.add(pos);
                }
            }
        }
    }

    static void evaporate(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        ContentField field = ContentField.get(level);
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (BlockPos pos : field.after(EVAPORATION_CURSOR.get(level), EVAPORATION_BUDGET)) {
            EVAPORATION_CURSOR.put(level, pos);
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            ContentCell cell = field.cell(pos);
            if (cell.empty() || cell.volume() <= 1.0e-3) {
                continue;
            }
            if (!FieldManager.state(level).gasPassage(pos, pos.above())) {
                continue;
            }
            double temperature = cell.temperature();
            double pressure = FieldManager.state(level).gasPressureAt(pos.getX() + 0.5,
                    pos.getY() + 1.5, pos.getZ() + 0.5);
            double fraction = Math.min(0.25,
                    FluidRules.get().evaporation().fraction() * EVAPORATION_SCALE);
            if (fraction <= 0.0) {
                continue;
            }
            var split = LiquidPhaseChange.split(table, cell, species -> {
                Compound compound = CompoundGenerator.create(table, species.counts());
                if (compound == null) {
                    return 0.0;
                }
                Phase phase = PhaseResolver.resolve(compound, temperature, pressure, ThermoHolder.get());
                return phase == Phase.GAS || phase == Phase.PLASMA ? fraction : 0.0;
            });
            if (split.vapor().isEmpty()) {
                continue;
            }
            boolean committed = FluidCheckpoint.get(level).transact(() -> {
                boolean transferred = LiquidPhaseChange.vaporize(level, pos, table, split, remaining -> {
                    if (field.cell(pos) != split.source()) {
                        return false;
                    }
                    field.put(pos, remaining);
                    return true;
                });
                if (transferred) {
                    HeatLedger.addLatent(level, LiquidPhaseChange.latentEnergy(split));
                }
                return transferred;
            });
            if (!committed) {
                continue;
            }
            LiquidFieldManager.clearWaterlogged(level, pos);
            changed.add(pos);
        }
        if (field.size() == 0) {
            EVAPORATION_CURSOR.remove(level);
        }
        syncChanged(level, changed);
    }

    public static void relax(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        ContentField field = ContentField.get(level);
        double exchanged = 0.0;
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (BlockPos pos : field.positions()) {
            ContentCell cell = field.cell(pos);
            if (cell.empty() || !level.hasChunkAt(pos)) {
                continue;
            }
            double ambient = LiquidFieldManager.ambient(level, pos);
            ContentCell relaxed = cell.relaxTo(ambient,
                    HeatRules.Holder.get().ambientRelax());
            if (!differs(cell, relaxed)) {
                continue;
            }
            if (table != null) {
                exchanged += HeatCapacity.of(table, relaxed) * relaxed.temperature()
                        - HeatCapacity.of(table, cell) * cell.temperature();
            }
            field.put(pos, relaxed);
            changed.add(pos);
        }
        if (table != null) {
            HeatLedger.addEnvironment(level, -exchanged);
        }
        syncChanged(level, changed);
    }

    static boolean differs(ContentCell before, ContentCell after) {
        return Math.abs(after.temperature() - before.temperature()) > 1.0e-9
                || Double.compare(after.volume(), before.volume()) != 0
                || !after.moles().equals(before.moles());
    }

    public static void conduct(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        ContentField field = ContentField.get(level);
        Map<BlockPos, ContentCell> current = new HashMap<>();
        double rate = HeatRules.Holder.get().conduction();
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (BlockPos pos : field.positions()) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos other = pos.relative(direction);
                if (!level.hasChunkAt(other)) {
                    continue;
                }
                ContentCell first = current.get(pos);
                if (first == null) {
                    first = field.cell(pos);
                }
                ContentCell second = current.get(other);
                if (second == null) {
                    second = field.cell(other);
                }
                if (!second.empty()) {
                    if (pos.compareTo(other) >= 0 || first.temperature() == second.temperature()) {
                        continue;
                    }
                    HeatConduction.Pair pair = HeatConduction.exchange(table, first, second,
                            rate);
                    if (Math.abs(pair.first().temperature() - first.temperature()) > 1.0e-9) {
                        current.put(pos, pair.first());
                        current.put(other, pair.second());
                        changed.add(pos);
                        changed.add(other);
                    }
                    continue;
                }
                ReservoirRules.Entry reservoir = Reservoir.entryAt(level, other);
                if (reservoir == null) {
                    continue;
                }
                ReservoirHeat.State state = ReservoirHeat.state(level, reservoir, other);
                if (state == null || state.volume() <= 1.0e-9) {
                    continue;
                }
                double cellCapacity = HeatCapacity.of(table, first);
                double reservoirCapacity = state.effectiveCapacity();
                if (cellCapacity <= 1.0e-9 || reservoirCapacity <= 1.0e-9) {
                    continue;
                }
                double delta = state.temperature() - first.temperature();
                double heat = rate * delta
                        * (cellCapacity * reservoirCapacity / (cellCapacity + reservoirCapacity));
                if (Math.abs(heat) <= 1.0e-9) {
                    continue;
                }
                current.put(pos, first.withTemperature(
                        first.temperature() + heat / cellCapacity));
                ReservoirHeat.set(level, reservoir, other, state.exchangeHeat(-heat));
                changed.add(pos);
            }
        }
        if (!changed.isEmpty()) {
            field.putAll(current);
            syncChanged(level, changed);
        }
    }

    static void spread(ServerLevel level, ContentField field, BlockPos pos,
                       ContentCell cell, Collection<BlockPos> changed) {
        if (!field.cell(pos).equals(cell)) {
            return;
        }
        LiquidGravity.settle(level, field, List.of(pos), changed);
        spreadField(level, field, List.of(pos), changed);
    }

    private static void spreadField(ServerLevel level, ContentField field, List<BlockPos> positions,
                                    Collection<BlockPos> changed) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        var requests = new ArrayList<LiquidBatch.Request>();
        var initial = new HashMap<BlockPos, ContentCell>();
        var states = new HashMap<BlockPos, BlockState>();
        var holders = new TreeMap<BlockPos, SubstanceLiquidBlockEntity>();
        for (BlockPos pos : positions) {
            if (!level.hasChunkAt(pos) || field.transported(level, pos)) {
                continue;
            }
            ContentCell cell = field.cell(pos);
            if (cell.empty()) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            boolean free = ContentCapacity.free(state);
            if (!free && !state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                continue;
            }
            if (free && (Reservoir.gravity(level, field, pos, cell, true)
                    || Reservoir.exchangeSide(level, field, pos, cell, SHARE)
                    || cell.volume() < LiquidVolume.FULL && Reservoir.gravity(level, field, pos, cell, false))) {
                changed.add(pos);
                continue;
            }
            var layers = LiquidLayers.of(table, cell);
            if (layers.isEmpty()) {
                continue;
            }
            var shape = free ? List.<AABB>of() : state.getShape(level, pos).toAabbs();
            var faces = new WettedFaces(layers, shape);
            int start = requests.size();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (!level.hasChunkAt(next) || field.transported(level, next)) {
                    continue;
                }
                var adjacent = level.getBlockState(next);
                var target = field.cell(next);
                if (adjacent.getBlock() instanceof SubstanceLiquidBlock) {
                    if (!target.empty() || !(level.getBlockEntity(next) instanceof SubstanceLiquidBlockEntity holder)
                            || holder.recovering() || holder.cell().empty() || holder.settled(level.getGameTime())
                            || field.gravityQueued(next)) {
                        continue;
                    }
                    target = holder.cell();
                    boolean accepted;
                    if (faces.surface() > target.volume()) {
                        accepted = requestHorizontal(pos, next, faces, direction, target, List.of(),
                                LiquidVolume.FULL, requests);
                    } else {
                        var blockFaces = new WettedFaces(LiquidLayers.of(table, target), List.of());
                        accepted = requestHorizontal(next, pos, blockFaces, direction.getOpposite(), cell, shape,
                                ContentCapacity.of(state, level, pos), requests);
                    }
                    if (!accepted) {
                        continue;
                    }
                    holders.put(next, holder);
                } else if (free && cell.volume() <= LiquidVolume.FULL / LiquidVolume.LEVELS && target.empty()
                        || !requestHorizontal(level, field, pos, next, faces, direction, requests)) {
                    continue;
                }
                initial.putIfAbsent(next, target);
                states.putIfAbsent(next, adjacent);
            }
            if (requests.size() != start) {
                initial.putIfAbsent(pos, cell);
                states.putIfAbsent(pos, state);
            } else if (!free && Reservoir.exchangeSide(level, field, pos, cell, SHARE)) {
                changed.add(pos);
            }
        }
        if (requests.isEmpty()) {
            return;
        }
        var stale = new TreeSet<BlockPos>();
        for (var entry : initial.entrySet()) {
            BlockPos pos = entry.getKey();
            var holder = holders.get(pos);
            if (!level.hasChunkAt(pos) || field.transported(level, pos)
                    || level.getBlockState(pos) != states.get(pos)
                    || (holder == null ? field.cell(pos) != entry.getValue()
                    : holder.cell() != entry.getValue() || level.getBlockEntity(pos) != holder
                    || holder.recovering() || holder.settled(level.getGameTime()) || field.gravityQueued(pos))) {
                stale.add(pos);
            }
        }
        if (!stale.isEmpty()) {
            requests.removeIf(r -> stale.contains(r.from()) || stale.contains(r.to()));
        }
        if (!requests.isEmpty()) {
            var updates = LiquidBatch.spread(table, initial, requests);
            LiquidTransportCommit.apply(level, field, initial, states, holders, List.of(), updates, changed, false);
        }
    }

    static boolean requestHorizontal(ServerLevel level, ContentField field, BlockPos pos,
                                     BlockPos next, WettedFaces faces,
                                     Direction direction, List<LiquidBatch.Request> requests) {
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
                                     List<LiquidBatch.Request> requests) {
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
        requests.add(new LiquidBatch.Request(pos, next, moved, capacity, contact, balance));
        return true;
    }

    static CompositionData placedComposition(ElementTable table, ContentCell portion) {
        if (portion.moles().size() == 1) {
            return portion.moles().keySet().iterator().next();
        }
        List<ElementCount> counts = portion.mixture();
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }
}
