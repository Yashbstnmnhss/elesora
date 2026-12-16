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

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            spread(level, field, entry.getKey(), entry.getValue());
        }
        ElementTable reactionTable = ElementTableHolder.get();
        if (reactionTable != null) {
            TreeSet<BlockPos> changed = new TreeSet<>();
            for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
                ContentCell cell = entry.getValue();
                if (cell.empty()) {
                    continue;
                }
                ContentCell reacted = cell.moles().size() >= 2
                        ? LiquidReaction.react(level, entry.getKey(), cell, reactionTable)
                        : cell;
                if (reacted == cell) {
                    reacted = LiquidReaction.reactWithReservoir(level, entry.getKey(), cell,
                            reactionTable);
                }
                if (reacted != cell) {
                    field.put(entry.getKey(), reacted);
                    changed.add(entry.getKey());
                }
            }
            syncChanged(level, changed);
        }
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
        TreeSet<BlockPos> changed = new TreeSet<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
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
            Compound compound = CompoundGenerator.create(table, cell.mixture());
            if (compound == null) {
                continue;
            }
            double ambient = FieldManager.temperatureAt(level, pos);
            double temperature = Math.max(cell.temperature(), ambient);
            double pressure = FieldManager.state(level).gasPressureAt(pos.getX() + 0.5,
                    pos.getY() + 0.5, pos.getZ() + 0.5);
            Phase phase = PhaseResolver.resolve(compound, temperature, pressure,
                    ThermoHolder.get());
            if (phase != Phase.GAS && phase != Phase.PLASMA) {
                continue;
            }
            double fraction = Math.min(0.25,
                    FluidRules.get().evaporation().fraction() * EVAPORATION_SCALE);
            if (fraction <= 0.0) {
                continue;
            }
            Map<CompositionData, Double> removed = new LinkedHashMap<>();
            double atoms = 0.0;
            for (Map.Entry<CompositionData, Double> species : cell.moles().entrySet()) {
                double amount = species.getValue() * fraction;
                if (amount <= 0.0) {
                    continue;
                }
                removed.put(species.getKey(), amount);
                atoms += amount * LiquidPhaseChange.atoms(species.getKey().counts());
            }
            if (removed.isEmpty()) {
                continue;
            }
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            ContentCell remaining = cell.remove(removed);
            int heatAtoms = Math.max(1, (int) Math.round(atoms));
            double heatDrop = LatentHeat.drop(table, remaining.mixture(), heatAtoms);
            field.put(pos, remaining.withTemperature(HeatRules.Holder.get().clamp(
                    cell.temperature() - heatDrop)));
            changed.add(pos);
            for (Map.Entry<CompositionData, Double> species : removed.entrySet()) {
                String vapor = GasSubstance.of(table, species.getKey().counts()).formula();
                FieldManager.injectGas(level, pos.getX() + 0.5, pos.getY() + 1.0,
                        pos.getZ() + 0.5, vapor, species.getValue(), temperature);
            }
            HeatLedger.balanceSensible(level, ledgerBefore);
        }
        syncChanged(level, changed);
    }

    private static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!level.getBlockState(next).isSolidRender(level, next)) {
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
            if (cell.empty()) {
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

    private static void spread(ServerLevel level, ContentField field, BlockPos pos,
                               ContentCell cell) {
        if (cell.volume() <= 0.125 || cell.moles().isEmpty()) {
            return;
        }
        if (!ContentCapacity.free(level, pos)) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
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
            double accepted = 0.0;
            for (Map.Entry<CompositionData, Double> species : cell.moles().entrySet()) {
                double share = LiquidLayers.volumeShare(table, cell, species.getKey());
                double speciesVolume = moved * share;
                double rejected = LiquidFieldManager.addBatch(level, next, species.getKey(),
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
