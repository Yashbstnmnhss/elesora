package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.content.ModFluids;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public final class LiquidFieldTicker {
    private static final double SHARE = 0.4;
    private static final double EVAPORATION_SCALE = 0.05;
    private static final long EVAPORATION_INTERVAL = 20L;
    private static final int EVAPORATION_BUDGET = 64;

    private LiquidFieldTicker() {
    }

    public static void tick(ServerLevel level) {
        if (level.getGameTime() % 200L == 0L) {
            LiquidCellArchive.reconcile(level);
        }
        conduct(level);
        relax(level);
        if (level.getGameTime() % EVAPORATION_INTERVAL == 0L) {
            evaporate(level);
        }
        ReservoirHeat.tick(level);
        ContentField field = ContentField.get(level);
        TreeSet<BlockPos> changed = new TreeSet<>();
        LiquidCellIndex.resume(level);
        var initial = field.snapshot();
        List<LiquidBatch.Request> requests = new ArrayList<>();
        for (var entry : initial.entrySet()) {
            if (level.hasChunkAt(entry.getKey()) && field.cell(entry.getKey()).equals(entry.getValue())) {
                collect(level, field, entry.getKey(), entry.getValue(), changed, requests);
            }
        }
        settle(level, field, initial, requests, changed);
        ElementTable reactionTable = ElementTableHolder.get();
        if (reactionTable != null) {
            for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
                ContentCell cell = entry.getValue();
                if (cell.empty() || !level.hasChunkAt(entry.getKey())) {
                    continue;
                }
                ContentCell reacted = LiquidReaction.reactWithReservoir(level, entry.getKey(), cell, reactionTable);
                if (reacted != cell) {
                    field.put(entry.getKey(), reacted);
                    changed.add(entry.getKey());
                }
            }
        }
        field.refreshIrrigation(level);
        syncChanged(level, changed);
    }

    private static void syncChanged(ServerLevel level, Collection<BlockPos> changed) {
        if (!changed.isEmpty()) {
            LiquidFieldManager.sync(level, changed);
        }
    }

    static void evaporate(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        ContentField field = ContentField.get(level);
        int budget = EVAPORATION_BUDGET;
        HeatLedger.Report ledgerBefore = null;
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (!level.hasChunkAt(entry.getKey())) {
                continue;
            }
            if (budget-- <= 0) {
                break;
            }
            BlockPos pos = entry.getKey();
            ContentCell cell = entry.getValue();
            if (cell.empty() || cell.volume() <= 1.0e-3) {
                continue;
            }
            if (!exposed(level, pos)) {
                continue;
            }
            double ambient = FieldManager.temperatureAt(level, pos);
            double temperature = Math.max(cell.temperature(), ambient);
            double pressure = FieldManager.state(level).gasPressureAt(pos.getX() + 0.5,
                    pos.getY() + 0.5, pos.getZ() + 0.5);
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
            if (ledgerBefore == null) {
                ledgerBefore = HeatLedger.report(level);
            }
            if (!LiquidPhaseChange.vaporize(level, pos, table, split, temperature, remaining -> {
                if (field.cell(pos) != split.source()) {
                    return false;
                }
                field.put(pos, remaining);
                return true;
            })) {
                continue;
            }
            changed.add(pos);
        }
        if (!changed.isEmpty()) {
            HeatLedger.balanceSensible(level, ledgerBefore);
        }
        syncChanged(level, changed);
    }

    private static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (level.hasChunkAt(next) && !level.getBlockState(next).isSolidRender(level, next)) {
                return true;
            }
        }
        return false;
    }

    public static void relax(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        ContentField field = ContentField.get(level);
        double exchanged = 0.0;
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            ContentCell cell = entry.getValue();
            if (cell.empty() || !level.hasChunkAt(entry.getKey())) {
                continue;
            }
            double ambient = LiquidFieldManager.ambient(level, entry.getKey());
            ContentCell relaxed = cell.relaxTo(ambient,
                    HeatRules.Holder.get().ambientRelax());
            if (!differs(cell, relaxed)) {
                continue;
            }
            if (table != null) {
                exchanged += HeatCapacity.of(table, relaxed) * relaxed.temperature()
                        - HeatCapacity.of(table, cell) * cell.temperature();
            }
            field.put(entry.getKey(), relaxed);
            changed.add(entry.getKey());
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
        Map<BlockPos, ContentCell> current = new HashMap<>(field.snapshot());
        double rate = HeatRules.Holder.get().conduction();
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            BlockPos pos = entry.getKey();
            for (Direction direction : Direction.values()) {
                BlockPos other = pos.relative(direction);
                if (!level.hasChunkAt(pos) || !level.hasChunkAt(other)) {
                    continue;
                }
                ContentCell first = current.get(pos);
                ContentCell second = current.get(other);
                if (first == null) {
                    continue;
                }
                if (second != null) {
                    if (pos.compareTo(other) >= 0) {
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
        var requests = new ArrayList<LiquidBatch.Request>();
        var initial = field.snapshot();
        collect(level, field, pos, cell, changed, requests);
        settle(level, field, initial, requests, changed);
    }

    private static void settle(ServerLevel level, ContentField field, Map<BlockPos, ContentCell> initial,
                               List<LiquidBatch.Request> requests, Collection<BlockPos> changed) {
        requests.removeIf(r -> !level.hasChunkAt(r.from()) || !level.hasChunkAt(r.to())
                || !field.cell(r.from()).equals(initial.get(r.from()))
                || !field.cell(r.to()).equals(initial.getOrDefault(r.to(), ContentCell.EMPTY)));
        if (requests.isEmpty()) {
            return;
        }
        var updates = LiquidBatch.spread(ElementTableHolder.get(), initial, requests);
        field.putAll(updates);
        for (var pos : updates.keySet()) {
            LiquidFieldManager.clearWaterlogged(level, pos);
            changed.add(pos);
        }
    }

    private static void collect(ServerLevel level, ContentField field, BlockPos pos, ContentCell cell,
                                Collection<BlockPos> changed, List<LiquidBatch.Request> requests) {
        if (cell.empty() || !level.hasChunkAt(pos) || !ContentCapacity.free(level, pos)) {
            return;
        }
        BlockPos below = pos.below();
        if (level.isOutsideBuildHeight(below)) {
            return;
        }
        if (level.getBlockEntity(below) instanceof SubstanceLiquidBlockEntity lower
                && lower.cell().volume() < LiquidVolume.FULL) {
            var plan = LiquidTransfer.plan(ElementTableHolder.get(), cell, lower.cell(), cell.volume(), LiquidVolume.FULL);
            if (plan == null) {
                return;
            }
            field.put(pos, plan.source());
            lower.setCell(plan.target());
            var fluid = level.getFluidState(below).getType();
            level.scheduleTick(below, fluid, fluid.getTickDelay(level));
            changed.add(pos);
            return;
        }
        if (Reservoir.gravity(level, field, pos, cell, true)) {
            changed.add(pos);
            return;
        }
        if (open(level, field, below)) {
            release(level, field, pos, below, cell, changed);
            return;
        }
        if (!level.getBlockState(below).isCollisionShapeFullBlock(level, below)
                && request(level, field, pos, below, cell.volume(), requests)) {
            return;
        }
        if (cell.volume() < LiquidVolume.FULL && Reservoir.gravity(level, field, pos, cell, false)) {
            changed.add(pos);
            return;
        }
        if (cell.volume() <= LiquidVolume.FULL / LiquidVolume.LEVELS) {
            return;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos).isAir() && open(level, field, pos.relative(direction))) {
                if (release(level, field, pos, pos, cell, changed)) {
                    level.getFluidState(pos).tick(level, pos);
                }
                return;
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(direction);
            double difference = cell.volume() - field.cell(next).volume();
            if (difference > 0.0) {
                request(level, field, pos, next, difference * SHARE, requests);
            }
        }
    }

    private static boolean open(ServerLevel level, ContentField field, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).isAir() && field.cell(pos).empty();
    }

    private static boolean request(ServerLevel level, ContentField field, BlockPos pos,
                                   BlockPos next, double limit, List<LiquidBatch.Request> requests) {
        if (!level.hasChunkAt(next)) {
            return false;
        }
        double capacity = LiquidFieldManager.capacity(level, next);
        double moved = Math.min(capacity - field.cell(next).volume(), limit);
        if (moved <= 1.0e-9 || (!LiquidFieldManager.waterlogged(level.getBlockState(next))
                && Reservoir.entryAt(level, next) != null)) {
            return false;
        }
        requests.add(new LiquidBatch.Request(pos, next, moved, capacity));
        return true;
    }

    private static boolean release(ServerLevel level, ContentField field, BlockPos pos,
                                   BlockPos dest, ContentCell cell, Collection<BlockPos> changed) {
        BlockState fluid = ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                .setValue(LiquidBlock.LEVEL, LiquidVolume.toLevel(cell.volume()));
        field.put(pos, ContentCell.EMPTY);
        if (level.setBlock(dest, fluid, 11)) {
            if (level.getBlockEntity(dest) instanceof SubstanceLiquidBlockEntity holder) {
                holder.setCell(cell);
                changed.add(pos);
                return true;
            }
            level.setBlock(dest, Blocks.AIR.defaultBlockState(), 3);
        }
        field.put(pos, cell);
        return false;
    }

    static CompositionData placedComposition(ElementTable table, ContentCell portion) {
        if (portion.moles().size() == 1) {
            return portion.moles().keySet().iterator().next();
        }
        List<ElementCount> counts = portion.mixture();
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }
}
