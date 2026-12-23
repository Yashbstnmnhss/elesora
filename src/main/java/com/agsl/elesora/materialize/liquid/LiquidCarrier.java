package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public final class LiquidCarrier {
    private LiquidCarrier() {
    }

    public static InteractionResult fill(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return InteractionResult.FAIL;
        }
        if (!FluidServerRuntime.active(level)) {
            NativeLiquidBridge.prepareInteraction(level, pos);
        }
        ContentCell cell = level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                ? holder.cell() : LiquidAccess.cell(level, pos);
        if (cell.empty()) {
            if (FluidServerRuntime.active(level)) {
                return InteractionResult.PASS;
            }
            Reservoir.Extraction extraction = Reservoir.extractMixture(level, pos,
                    LiquidVolume.FULL);
            if (extraction == null) {
                return InteractionResult.PASS;
            }
            stack.set(ElesoraComponents.COMPOSITION.get(), sampleOf(extraction.cell()));
            stack.set(ElesoraComponents.CONTENT_CELL.get(),
                    extraction.cell());
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS,
                    1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        ContentCell removed = LiquidAccess.takeLayer(level, pos, 1.0, LiquidVolume.FULL, true);
        if (removed.empty()) {
            return InteractionResult.PASS;
        }
        stack.set(ElesoraComponents.COMPOSITION.get(), sampleOf(removed));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), removed);
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    public static InteractionResult pour(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return InteractionResult.FAIL;
        }
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        CompositionData stored = stack.get(ElesoraComponents.COMPOSITION.get());
        if ((cell == null || cell.empty()) && stored != null && !stored.empty()) {
            cell = ContentCell.fromVolume(ElementTableHolder.get(), stored, LiquidVolume.FULL,
                    LiquidAccess.ambient(level, pos));
        }
        if (cell == null || cell.empty()) {
            return InteractionResult.PASS;
        }
        ContentCell left;
        if (FluidServerRuntime.active(level)) {
            if (!LiquidAccess.canHold(level, pos)) {
                return InteractionResult.PASS;
            }
            left = LiquidAccess.insert(level, pos, cell);
        } else {
            NativeLiquidBridge.prepareInteraction(level, pos);
            boolean reservoir = Reservoir.entryAt(level, pos) != null;
            boolean injected = reservoir && Reservoir.inject(level, pos, cell);
            if (!injected && (reservoir || !LiquidAccess.canHold(level, pos))) {
                return InteractionResult.PASS;
            }
            left = injected ? ContentCell.EMPTY : LiquidFieldManager.insert(level, pos, cell);
        }
        {
            if (left.empty()) {
                stack.remove(ElesoraComponents.COMPOSITION.get());
                stack.remove(ElesoraComponents.CONTENT_CELL.get());
            } else {
                stack.set(ElesoraComponents.CONTENT_CELL.get(), left);
                stack.set(ElesoraComponents.COMPOSITION.get(), sampleOf(left));
            }
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
    }

    public static CompositionData sampleOf(ContentCell cell) {
        if (cell == null || cell.empty() || cell.moles().isEmpty()) {
            return CompositionData.EMPTY;
        }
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
