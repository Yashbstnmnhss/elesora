package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LiquidCarrier {
    private LiquidCarrier() {
    }

    public static InteractionResult fill(ServerLevel level, BlockPos pos, ItemStack stack) {
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        if (cell.empty()) {
            Reservoir.Extraction extraction = Reservoir.extract(level, pos,
                    LiquidVolume.FULL);
            if (extraction == null) {
                return InteractionResult.PASS;
            }
            stack.set(ElesoraComponents.COMPOSITION.get(), extraction.sample().composition());
            stack.set(ElesoraComponents.CONTENT_CELL.get(),
                    ContentCell.of(extraction.sample().composition(), 1.0,
                            extraction.volume(), extraction.sample().temperature()));
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS,
                    1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        ContentCell removed = LiquidFieldManager.remove(level, pos, LiquidVolume.FULL);
        if (removed.empty()) {
            return InteractionResult.PASS;
        }
        stack.set(ElesoraComponents.COMPOSITION.get(), sampleOf(removed));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), removed);
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    public static InteractionResult pour(ServerLevel level, BlockPos pos, ItemStack stack) {
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        CompositionData stored = stack.get(ElesoraComponents.COMPOSITION.get());
        if ((cell == null || cell.empty()) && stored != null && !stored.empty()) {
            double atoms = 0.0;
            for (ElementCount count : stored.counts()) {
                atoms += count.count();
            }
            cell = ContentCell.of(stored, atoms, LiquidVolume.FULL,
                    LiquidFieldManager.ambient(level, pos));
        }
        if (cell == null || cell.empty()) {
            return InteractionResult.PASS;
        }
        if (LiquidFieldManager.canHold(level, pos)) {
            double total = Math.max(1.0e-9, cell.totalMoles());
            double rejectedVolume = 0.0;
            Map<CompositionData, Double> rejected = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                double volume = cell.volume() * entry.getValue() / total;
                double before = LiquidFieldManager.cell(level, pos).volume();
                LiquidFieldManager.add(level, pos, entry.getKey(), entry.getValue(), volume,
                        cell.temperature());
                double accepted = Math.max(0.0,
                        LiquidFieldManager.cell(level, pos).volume() - before);
                double left = Math.max(0.0, volume - accepted);
                if (left > 0.0) {
                    rejectedVolume += left;
                    rejected.merge(entry.getKey(),
                            entry.getValue() * (left / Math.max(1.0e-9, volume)), Double::sum);
                }
            }
            if (rejectedVolume > 0.0) {
                stack.set(ElesoraComponents.CONTENT_CELL.get(),
                        new ContentCell(rejectedVolume, rejected, cell.temperature()));
                stack.set(ElesoraComponents.COMPOSITION.get(),
                        sampleOf(new ContentCell(rejectedVolume, rejected, cell.temperature())));
            } else {
                stack.remove(ElesoraComponents.COMPOSITION.get());
                stack.remove(ElesoraComponents.CONTENT_CELL.get());
            }
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        CompositionData sample = sampleOf(cell);
        if (Reservoir.inject(level, pos, sample, cell.volume(), cell.temperature())) {
            stack.remove(ElesoraComponents.COMPOSITION.get());
            stack.remove(ElesoraComponents.CONTENT_CELL.get());
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    public static CompositionData sampleOf(ContentCell cell) {
        if (cell.moles().size() == 1) {
            return cell.moles().keySet().iterator().next();
        }
        ElementTable table = ElementTableHolder.get();
        List<ElementCount> mixture = cell.mixture();
        if (table == null || mixture.isEmpty()) {
            return cell.moles().keySet().iterator().next();
        }
        return new CompositionData(GasSubstance.of(table, mixture).formula(), mixture);
    }
}
