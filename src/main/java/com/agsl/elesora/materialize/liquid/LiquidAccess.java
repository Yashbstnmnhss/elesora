package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.substance.element.ElementTable;
import java.util.List;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;

public final class LiquidAccess {
    private LiquidAccess() {
    }

    public static double ambient(ServerLevel level, BlockPos pos) {
        double temperature = FieldManager.temperatureAt(level, pos);
        return temperature > 0.0 ? temperature : FluidRules.get().temperature();
    }

    public static ContentCell cell(ServerLevel level, BlockPos pos) {
        if (FluidServerRuntime.active(level)) {
            ElementTable table = ElementTableHolder.get();
            return toCell(table, FluidServerRuntime.cell(level, pos));
        }
        return LiquidFieldManager.cell(level, pos);
    }

    public static double capacity(ServerLevel level, BlockPos pos) {
        if (FluidServerRuntime.active(level)) {
            return LiquidGeometry.capacity(level, pos);
        }
        return LiquidFieldManager.capacity(level, pos);
    }

    public static boolean canHold(ServerLevel level, BlockPos pos) {
        if (FluidServerRuntime.active(level)) {
            return LiquidGeometry.capacity(level, pos) > 0.0;
        }
        return LiquidFieldManager.canHold(level, pos);
    }

    public static Map<BlockPos, ContentCell> snapshot(ServerLevel level) {
        if (!FluidServerRuntime.active(level)) {
            return ContentField.get(level).snapshot();
        }
        ElementTable table = ElementTableHolder.get();
        Map<BlockPos, ContentCell> result = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            ContentCell cell = toCell(table, entry.getValue());
            if (!cell.empty()) {
                result.put(entry.getKey(), cell);
            }
        }
        return result;
    }

    public static void put(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (FluidServerRuntime.active(level)) {
            FluidContent content = cell == null || cell.empty() ? FluidContent.EMPTY
                    : new FluidContent(cell.moles(), cell.temperature());
            FluidServerRuntime.commit(level, Map.of(pos, content));
            return;
        }
        ContentField.get(level).put(pos, cell == null ? ContentCell.EMPTY : cell);
        LiquidFieldManager.sync(level, pos);
    }

    public static double add(ServerLevel level, BlockPos pos, CompositionData species,
                             double moles, double volume, double temperature) {
        if (!FluidServerRuntime.active(level)) {
            return LiquidFieldManager.add(level, pos, species, moles, volume, temperature);
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || species == null || species.empty() || !(moles > 0.0)
                || !(volume > 0.0) || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
            return volume;
        }
        ContentCell current = cell(level, pos);
        double capacity = capacity(level, pos);
        ContentCell.Transfer transfer = current.addAtTemperature(table, species, moles, volume,
                capacity, temperature);
        if (transfer.cell() != current) {
            put(level, pos, transfer.cell());
        }
        if (transfer.rejectedVolume() > 0.0) {
            double rejectedMoles = transfer.rejectedMoles().getOrDefault(species, 0.0);
            ContentLedger.addEnvironment(level, species, rejectedMoles, transfer.rejectedVolume());
        }
        return transfer.rejectedVolume();
    }

    public static boolean dissolve(ServerLevel level, BlockPos pos, CompositionData species,
                                   double moles, double temperature) {
        if (!FluidServerRuntime.active(level)) {
            return LiquidFieldManager.dissolve(level, pos, species, moles, temperature);
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || species == null || species.empty() || !(moles > 0.0)) {
            return false;
        }
        double concentration = ContentCell.molesPerVolume(table, species);
        if (!(concentration > 0.0)) {
            return false;
        }
        double volume = moles / concentration;
        ContentCell current = cell(level, pos);
        if (current.empty()) {
            return false;
        }
        ContentCell.Transfer transfer = current.addAtTemperature(table, species, moles, volume,
                capacity(level, pos), temperature);
        if (transfer.rejectedVolume() > 0.0 || transfer.cell() == current) {
            return false;
        }
        ContentCell mixed = transfer.cell();
        for (PhaseDistribution.Phase phase : PhaseDistribution.of(table, mixed).phases()) {
            if (phase.amounts().containsKey(species)
                    && !Solubility.accepts(table, phase.amounts(), species, mixed.temperature())) {
                return false;
            }
        }
        put(level, pos, mixed);
        return true;
    }

    public static boolean insertExact(ServerLevel level, BlockPos pos, ContentCell cell,
                                      BooleanSupplier consume) {
        if (!FluidServerRuntime.active(level)) {
            return LiquidFieldManager.insertExact(level, pos, cell, consume);
        }
        if (level == null || pos == null || cell == null || cell.empty() || consume == null
                || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return false;
        }
        ContentCell before = cell(level, pos);
        double capacity = capacity(level, pos);
        if (cell.volume() > capacity - before.volume() + 1.0e-9) {
            return false;
        }
        ContentCell after = LiquidTransfer.credit(table, before, cell);
        if (after == null || !consume.getAsBoolean()) {
            return false;
        }
        put(level, pos, after);
        return true;
    }

    public static ContentCell insert(ServerLevel level, BlockPos pos, ContentCell cell) {
        if (!FluidServerRuntime.active(level)) {
            return LiquidFieldManager.insert(level, pos, cell);
        }
        if (cell == null || cell.empty()) {
            return ContentCell.EMPTY;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return cell;
        }
        ContentCell before = cell(level, pos);
        double capacity = capacity(level, pos);
        if (!(capacity > 0.0)) {
            return cell;
        }
        LiquidTransfer plan = LiquidTransfer.plan(table, cell, before, cell.volume(), capacity);
        if (plan == null) {
            return cell;
        }
        put(level, pos, plan.target());
        return plan.source();
    }

    public static ContentCell takeLayer(ServerLevel level, BlockPos pos, double localY,
                                        double volume, boolean allowNextLayer) {
        if (!FluidServerRuntime.active(level)) {
            return LiquidFieldManager.takeLayer(level, pos, localY, volume, allowNextLayer);
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return ContentCell.EMPTY;
        }
        ContentCell cell = cell(level, pos);
        if (cell.empty() || !(volume > 0.0)) {
            return ContentCell.EMPTY;
        }
        if (allowNextLayer && volume >= cell.volume() && cell.volume() <= LiquidVolume.FULL) {
            put(level, pos, ContentCell.EMPTY);
            return cell;
        }
        List<PhaseDistribution.Phase> phases = PhaseDistribution.of(table, cell).phases();
        if (phases.size() <= 1) {
            double taken = Math.min(volume, cell.volume());
            if (!(taken > 0.0)) {
                return ContentCell.EMPTY;
            }
            double ratio = taken / cell.volume();
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                amounts.put(entry.getKey(), entry.getValue() * ratio);
            }
            ContentCell remaining = cell.remove(taken);
            put(level, pos, remaining);
            return new ContentCell(taken, amounts, cell.temperature());
        }
        List<LiquidFieldManager.LayerAccess> plan = LiquidFieldManager.planLayerAccess(
                phases, localY, volume, allowNextLayer);
        if (plan.isEmpty()) {
            return ContentCell.EMPTY;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        double takenVolume = 0.0;
        for (LiquidFieldManager.LayerAccess access : plan) {
            takenVolume += access.volume();
            access.amounts().forEach((species, amount) -> amounts.merge(species, amount, Double::sum));
        }
        ContentCell remaining = cell.removeFraction(amounts, takenVolume);
        put(level, pos, remaining);
        return new ContentCell(takenVolume, amounts, cell.temperature());
    }

    private static ContentCell toCell(ElementTable table, FluidContent content) {
        if (table == null || content == null || content.empty()) {
            return ContentCell.EMPTY;
        }
        double volume = Math.max(0.0, Math.min(LiquidVolume.FULL, VolumeModel.volume(table, content)));
        if (!(volume > 0.0)) {
            return ContentCell.EMPTY;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            if (entry.getValue() > 0.0) {
                amounts.put(entry.getKey(), entry.getValue());
            }
        }
        if (amounts.isEmpty()) {
            return ContentCell.EMPTY;
        }
        return new ContentCell(volume, amounts, content.temperature());
    }
}
