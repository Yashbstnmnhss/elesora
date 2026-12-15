package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Map;

public final class LiquidBucketInteraction {
    private LiquidBucketInteraction() {
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player,
                                        InteractionHand hand) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return InteractionResult.PASS;
        }
        ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (heldId == null) {
            return InteractionResult.PASS;
        }
        ContainerView.Content content = ContainerView.of(heldId);
        if (content.present() && ContainerView.hasReader(heldId, "fluid")) {
            return pour(server, pos, player, hand, heldId, content);
        }
        if (!ContainerView.itemsForShell(heldId, "fluid").isEmpty()) {
            return fill(server, pos, player, hand, heldId);
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult pour(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand, ResourceLocation heldId,
                                          ContainerView.Content content) {
        if (!LiquidFieldManager.canHold(level, pos)) {
            return InteractionResult.PASS;
        }
        Item shell = content.shellId() == null ? null
                : BuiltInRegistries.ITEM.getOptional(content.shellId()).orElse(null);
        if (shell == null) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        List<ElementCount> counts = CompositionStore.get(heldId);
        if (counts.isEmpty()) {
            return InteractionResult.PASS;
        }
        double moles = 0.0;
        for (ElementCount count : counts) {
            moles += count.count();
        }
        LiquidFieldManager.add(level, pos, new CompositionData(content.content(), counts),
                moles, 1.0);
        player.setItemInHand(hand, ItemUtils.createFilledResult(held, player,
                new ItemStack(shell)));
        playSound(level, pos, "bucket_empty");
        return InteractionResult.CONSUME;
    }

    private static InteractionResult fill(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand, ResourceLocation shellId) {
        List<ResourceLocation> candidates = ContainerView.itemsForShell(shellId, "fluid");
        if (candidates.isEmpty()) {
            return InteractionResult.PASS;
        }
        ContentCell cell = LiquidFieldManager.cell(level, pos);
        if (cell.empty()) {
            Reservoir.Extraction extraction = Reservoir.extract(level, pos, LiquidVolume.FULL);
            if (extraction == null) {
                return InteractionResult.PASS;
            }
            ResourceLocation filledId = matchingItem(candidates,
                    extraction.sample().composition().counts());
            Item filled = filledId == null ? null
                    : BuiltInRegistries.ITEM.getOptional(filledId).orElse(null);
            if (filled == null) {
                Reservoir.inject(level, pos, extraction.sample().composition(),
                        extraction.volume(), extraction.sample().temperature());
                return InteractionResult.PASS;
            }
            player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand),
                    player, new ItemStack(filled)));
            playSound(level, pos, "bucket_fill");
            return InteractionResult.CONSUME;
        }
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            ResourceLocation filledId = matchingItem(candidates, entry.getKey().counts());
            Item filled = filledId == null ? null
                    : BuiltInRegistries.ITEM.getOptional(filledId).orElse(null);
            if (filled == null) {
                continue;
            }
            LiquidFieldManager.remove(level, pos, LiquidVolume.FULL);
            player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand),
                    player, new ItemStack(filled)));
            playSound(level, pos, "bucket_fill");
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private static ResourceLocation matchingItem(List<ResourceLocation> candidates,
                                                 List<ElementCount> counts) {
        for (ResourceLocation candidate : candidates) {
            if (CompositionStore.get(candidate).equals(counts)) {
                return candidate;
            }
        }
        return null;
    }

    private static void playSound(ServerLevel level, BlockPos pos, String key) {
        ResourceLocation id = ResourceLocation.tryParse(FluidRules.get().sound(key));
        if (id == null) {
            return;
        }
        SoundEvent event = BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(null);
        if (event != null) {
            level.playSound(null, pos, event, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }
}
