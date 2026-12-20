package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.PlayerFluidExchange;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
        return use(level, pos, player, hand, null);
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player,
                                        InteractionHand hand, Direction face) {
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
            if (held.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
                return InteractionResult.FAIL;
            }
            ContentCell stored = held.get(ElesoraComponents.CONTENT_CELL.get());
            if (stored != null && !stored.empty() && !LiquidFieldManager.canHold(server, pos)) {
                if (face == null || !LiquidFieldManager.canHold(server, pos.relative(face))) {
                    return InteractionResult.CONSUME;
                }
                pos = pos.relative(face);
            }
            var target = pos;
            if (held.getCount() != 1 || !server.hasChunkAt(target)) {
                return InteractionResult.FAIL;
            }
            return PlayerFluidExchange.execute(server, player, hand,
                    () -> pour(server, target, player, hand, heldId, content));
        }
        if (!ContainerView.itemsForShell(heldId, "fluid").isEmpty()) {
            if (held.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
                return InteractionResult.FAIL;
            }
            var target = pos;
            if (!server.hasChunkAt(target)) {
                return InteractionResult.FAIL;
            }
            return PlayerFluidExchange.execute(server, player, hand,
                    () -> fill(server, target, player, hand, heldId));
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
        ContentCell stored = held.get(ElesoraComponents.CONTENT_CELL.get());
        if (stored == null || stored.empty()) {
            List<ElementCount> counts = CompositionStore.get(heldId);
            if (counts.isEmpty()) {
                return InteractionResult.PASS;
            }
            double temperature = LiquidFieldManager.ambient(level, pos);
            CompositionData species = new CompositionData(content.content(), counts);
            for (ReservoirRules.Entry entry : ReservoirRules.Holder.get().reservoirs()) {
                if (heldId.equals(entry.composition())) {
                    temperature = entry.temperature();
                    species = ReservoirHeat.compositionOf(entry);
                    break;
                }
            }
            stored = ContentCell.fromVolume(ElementTableHolder.get(), species, LiquidVolume.FULL,
                    temperature);
            if (stored.empty()) {
                return InteractionResult.PASS;
            }
        }
        ContentCell left = Reservoir.inject(level, pos, stored)
                ? ContentCell.EMPTY : LiquidFieldManager.insert(level, pos, stored);
        if (left.empty()) {
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(shell)));
        } else {
            held.set(ElesoraComponents.CONTENT_CELL.get(), left);
            if (left.volume() >= stored.volume()) {
                return InteractionResult.CONSUME;
            }
        }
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
            var plan = Reservoir.preview(level, pos, LiquidVolume.FULL, ReservoirHeat.Selector.DOMINANT,
                    ReservoirHeat.PhaseFilter.ANY);
            if (plan == null) {
                return InteractionResult.PASS;
            }
            var extraction = plan.result();
            ResourceLocation filledId = matchingItem(candidates,
                    extraction.sample().composition().counts());
            Item filled = filledId == null ? null
                    : BuiltInRegistries.ITEM.getOptional(filledId).orElse(null);
            if (filled == null || !plan.commit(level, pos)) {
                return InteractionResult.PASS;
            }
            record(level, pos, hand, player, filled, extraction.cell());
            return InteractionResult.CONSUME;
        }
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            ResourceLocation filledId = matchingItem(candidates, entry.getKey().counts());
            Item filled = filledId == null ? null
                    : BuiltInRegistries.ITEM.getOptional(filledId).orElse(null);
            if (filled == null) {
                continue;
            }
            ContentCell removed = LiquidFieldManager.takeSpecies(level, pos, entry.getKey(),
                    LiquidVolume.FULL);
            if (removed.empty()) {
                continue;
            }
            record(level, pos, hand, player, filled, removed);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private static void record(ServerLevel level, BlockPos pos, InteractionHand hand,
                               Player player, Item filled, ContentCell content) {
        ItemStack result = new ItemStack(filled);
        result.set(ElesoraComponents.CONTENT_CELL.get(), content);
        var held = player.getItemInHand(hand);
        if (!player.hasInfiniteMaterials() && held.getCount() > 1) {
            int destination = player.getInventory().getFreeSlot();
            player.getInventory().setItem(destination, result);
            held.shrink(1);
        } else {
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, result));
        }
        playSound(level, pos, "bucket_fill");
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
