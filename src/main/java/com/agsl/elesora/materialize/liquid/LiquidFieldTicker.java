package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LiquidFieldTicker {
    private static final double SHARE = 0.4;

    private LiquidFieldTicker() {
    }

    public static void tick(ServerLevel level) {
        if (level.getGameTime() % 200L == 0L) {
            LiquidCellArchive.reconcile(level);
        }
        conduct(level);
        relax(level);
        ReservoirHeat.tick(level);
        ContentField field = ContentField.get(level);
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            spread(level, field, entry.getKey(), entry.getValue());
        }
    }

    public static void relax(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        ContentField field = ContentField.get(level);
        double exchanged = 0.0;
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            ContentCell cell = entry.getValue();
            if (cell.empty()) {
                continue;
            }
            double ambient = LiquidFieldManager.ambient(level, entry.getKey());
            ContentCell relaxed = cell.relaxTo(ambient,
                    HeatRules.Holder.get().ambientRelax());
            if (Math.abs(relaxed.temperature() - cell.temperature()) <= 1.0e-9) {
                continue;
            }
            if (table != null) {
                exchanged += HeatCapacity.of(table, relaxed) * relaxed.temperature()
                        - HeatCapacity.of(table, cell) * cell.temperature();
            }
            field.put(entry.getKey(), relaxed);
        }
        if (table != null) {
            HeatLedger.addEnvironment(level, -exchanged);
        }
    }

    public static void conduct(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        ContentField field = ContentField.get(level);
        Map<BlockPos, ContentCell> current = new HashMap<>(field.snapshot());
        double rate = HeatRules.Holder.get().conduction();
        boolean changed = false;
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            BlockPos pos = entry.getKey();
            for (Direction direction : Direction.values()) {
                BlockPos other = pos.relative(direction);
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
                        changed = true;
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
                changed = true;
            }
        }
        if (changed) {
            field.putAll(current);
        }
    }

    private static void spread(ServerLevel level, ContentField field, BlockPos pos,
                               ContentCell cell) {
        if (cell.volume() <= 0.125 || cell.moles().isEmpty()) {
            return;
        }
        if (!ContentCapacity.free(level, pos)) {
            return;
        }
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!LiquidFieldManager.canHold(level, next)) {
                continue;
            }
            ContentCell target = field.cell(next);
            double free = LiquidFieldManager.capacity(level, next) - target.volume();
            if (free <= 0.0) {
                continue;
            }
            double moved = Math.min(free, cell.volume() * SHARE);
            if (moved <= 1.0e-6) {
                continue;
            }
            if (level.getBlockState(next).isAir()) {
                ContentCell portion = LiquidFieldManager.remove(level, pos, moved);
                if (portion.empty()) {
                    continue;
                }
                ElementTable table = ElementTableHolder.get();
                List<ElementCount> counts = portion.mixture();
                if (table == null || counts.isEmpty()) {
                    LiquidFieldManager.restore(level, pos, portion);
                    continue;
                }
                BlockState fluid = ModFluids.SUBSTANCE.get()
                        .defaultFluidState().createLegacyBlock()
                        .setValue(LiquidBlock.LEVEL, LiquidVolume.toLevel(portion.volume()));
                level.setBlock(next, fluid, 11);
                if (level.getBlockEntity(next)
                        instanceof SubstanceLiquidBlockEntity holder) {
                    holder.setCell(portion);
                } else {
                    level.setBlock(next, Blocks.AIR.defaultBlockState(), 3);
                    LiquidFieldManager.restore(level, pos, portion);
                }
                cell = field.cell(pos);
                if (cell.empty()) {
                    return;
                }
                continue;
            }
            double ratio = Math.min(1.0, moved / cell.volume());
            double total = Math.max(1.0e-9, cell.totalMoles());
            double accepted = 0.0;
            for (Map.Entry<CompositionData, Double> species : cell.moles().entrySet()) {
                double share = species.getValue() / total;
                double speciesVolume = moved * share;
                double rejected = LiquidFieldManager.add(level, next, species.getKey(),
                        species.getValue() * ratio, speciesVolume, cell.temperature());
                accepted += Math.max(0.0, speciesVolume - rejected);
            }
            if (accepted <= 1.0e-6) {
                continue;
            }
            LiquidFieldManager.remove(level, pos, accepted);
            cell = field.cell(pos);
            if (cell.empty()) {
                return;
            }
        }
    }

    static CompositionData placedComposition(ElementTable table, ContentCell portion) {
        List<ElementCount> counts = portion.mixture();
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }
}
