package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SpongeContent {
    private SpongeContent() {
    }

    public static void absorb(ServerLevel level, BlockPos pos, AbsorbentSpec spec) {
        ContentField field = ContentField.get(level);
        ContentCell sponge = field.cell(pos);
        double capacity = Math.min(LiquidVolume.FULL, spec.capacity());
        if (sponge.volume() >= capacity - 1.0e-9) {
            setBlock(level, pos, spec.wet());
            return;
        }
        boolean absorbed = false;
        int radius = Math.max(1, spec.radius());
        for (BlockPos source : LiquidFieldManager.reachable(level, pos, radius)) {
            SubstanceLiquidBlockEntity holder = level.getBlockEntity(source)
                    instanceof SubstanceLiquidBlockEntity liquid ? liquid : null;
            ContentCell cell = holder == null ? field.cell(source) : holder.cell();
            if (source.equals(pos) || cell.empty()) {
                continue;
            }
            double free = capacity - sponge.volume();
            if (free <= 1.0e-9) {
                break;
            }
            double volume = Math.min(free, cell.volume());
            if (volume <= 1.0e-9) {
                continue;
            }
            ContentCell taken = holder == null ? LiquidFieldManager.remove(level, source, volume)
                    : holder.drain(volume);
            if (taken.empty()) {
                continue;
            }
            double rejectedVolume = 0.0;
            Map<CompositionData, Double> rejected = new LinkedHashMap<>();
            for (Map.Entry<CompositionData, Double> species
                    : LiquidLayers.volumeShares(ElementTableHolder.get(), taken).entrySet()) {
                double moles = taken.moles().getOrDefault(species.getKey(), 0.0);
                ContentCell.Transfer transfer = sponge.addAtTemperature(ElementTableHolder.get(),
                        species.getKey(), moles, taken.volume() * species.getValue(), capacity, taken.temperature());
                sponge = transfer.cell();
                rejectedVolume += transfer.rejectedVolume();
                for (Map.Entry<CompositionData, Double> left : transfer.rejectedMoles().entrySet()) {
                    rejected.merge(left.getKey(), left.getValue(), Double::sum);
                }
            }
            if (rejectedVolume > 1.0e-9) {
                LiquidFieldManager.restore(level, source,
                        new ContentCell(rejectedVolume, rejected, taken.temperature()));
            }
            absorbed = true;
        }
        if (absorbed) {
            field.put(pos, sponge);
            setBlock(level, pos, spec.wet());
            LiquidFieldManager.sync(level, pos);
            level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS,
                    1.0F, 1.0F);
        }
    }

    public static InteractionResult squeeze(ServerLevel level, BlockPos pos, Player player,
                                            InteractionHand hand, AbsorbentSpec spec) {
        ContentField field = ContentField.get(level);
        ContentCell cell = field.cell(pos);
        if (cell.empty()) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof ContentCarrier)
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null
                || stack.get(ElesoraComponents.CONTENT_CELL.get()) != null
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return InteractionResult.PASS;
        }
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(cell));
        stack.set(ElesoraComponents.CONTENT_CELL.get(), cell);
        field.put(pos, ContentCell.EMPTY);
        LiquidFieldManager.sync(level, pos);
        setBlock(level, pos, spec.dry());
        level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS,
                1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private static void setBlock(ServerLevel level, BlockPos pos,
                                 ResourceLocation id) {
        if (id == null) {
            return;
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block != null && block != Blocks.AIR) {
            level.setBlock(pos, block.defaultBlockState(), 3);
        }
    }
}
