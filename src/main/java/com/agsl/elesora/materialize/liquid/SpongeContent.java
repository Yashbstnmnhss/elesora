package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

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
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            BlockPos source = entry.getKey();
            if (source.equals(pos) || entry.getValue().empty()) {
                continue;
            }
            if (Math.abs(source.getX() - pos.getX()) > radius
                    || Math.abs(source.getY() - pos.getY()) > radius
                    || Math.abs(source.getZ() - pos.getZ()) > radius) {
                continue;
            }
            double free = capacity - sponge.volume();
            if (free <= 1.0e-9) {
                break;
            }
            double volume = Math.min(free, entry.getValue().volume());
            if (volume <= 1.0e-9) {
                continue;
            }
            ContentCell taken = LiquidFieldManager.remove(level, source, volume);
            if (taken.empty()) {
                continue;
            }
            double total = Math.max(1.0e-9, taken.totalMoles());
            for (Map.Entry<CompositionData, Double> species : taken.moles().entrySet()) {
                double share = species.getValue() / total;
                sponge = sponge.add(species.getKey(), species.getValue(),
                        volume * share, capacity).cell();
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
        if (!(stack.getItem() instanceof CompoundSampleItem)
                || stack.get(ElesoraComponents.COMPOSITION.get()) != null) {
            return InteractionResult.PASS;
        }
        stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(cell));
        field.put(pos, ContentCell.EMPTY);
        LiquidFieldManager.sync(level, pos);
        setBlock(level, pos, spec.dry());
        level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS,
                1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private static void setBlock(ServerLevel level, BlockPos pos,
                                 net.minecraft.resources.ResourceLocation id) {
        if (id == null) {
            return;
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block != null && block != net.minecraft.world.level.block.Blocks.AIR) {
            level.setBlock(pos, block.defaultBlockState(), 3);
        }
    }
}
