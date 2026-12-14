package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Map;

public final class LiquidBucketInteraction {
    private static final ResourceLocation WATER_ID =
            ResourceLocation.parse("minecraft:water_bucket");

    private LiquidBucketInteraction() {
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player,
                                        InteractionHand hand) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.WATER_BUCKET)) {
            return pour(server, pos, player, hand);
        }
        if (held.is(Items.BUCKET)) {
            return fill(server, pos, player, hand);
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult pour(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand) {
        if (!LiquidFieldManager.canHold(level, pos)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        List<ElementCount> water = CompositionStore.get(WATER_ID);
        if (water.isEmpty()) {
            return InteractionResult.PASS;
        }
        double atoms = 0.0;
        for (ElementCount count : water) {
            atoms += count.count();
        }
        LiquidFieldManager.add(level, pos, new CompositionData("water", water), atoms, 1.0);
        player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.BUCKET)));
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult fill(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand) {
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        ItemStack held = player.getItemInHand(hand);
        List<ElementCount> water = CompositionStore.get(WATER_ID);
        if (cell.empty()) {
            Reservoir.Extraction extraction = Reservoir.extract(level, pos,
                    LiquidVolume.FULL);
            if (extraction == null
                    || !extraction.sample().composition().counts().equals(water)) {
                return InteractionResult.PASS;
            }
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player,
                    new ItemStack(Items.WATER_BUCKET)));
            level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS,
                    1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (entry.getKey().counts().equals(water)) {
                LiquidFieldManager.remove(level, pos, LiquidVolume.FULL);
                player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.WATER_BUCKET)));
                level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.PASS;
    }
}
