package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.PlayerFluidExchange;
import com.agsl.elesora.materialize.liquid.compat.FluidBucketCompat;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.content.ElesoraComponents;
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
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

public final class LiquidBucketInteraction {
    private LiquidBucketInteraction() {
    }

    public static void useItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (FluidServerRuntime.deferOldChain(level)) {
            FluidBucketCompat.useItem(event);
            return;
        }
        if (!(event.getItemStack().getItem() instanceof BucketItem bucket)) {
            return;
        }
        Player player = event.getEntity();
        ContentCell actual = event.getItemStack().get(ElesoraComponents.CONTENT_CELL.get());
        boolean empty = bucket.content == Fluids.EMPTY && (actual == null || actual.empty());
        var hit = Item.getPlayerPOVHitResult(level, player,
                empty ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE);
        if (empty) {
            Vec3 start = player.getEyePosition();
            BlockHitResult fieldHit = fieldHit(level, start, hit.getLocation());
            if (fieldHit != null && start.distanceToSqr(fieldHit.getLocation())
                    <= start.distanceToSqr(hit.getLocation()) + 1.0e-9) {
                hit = fieldHit;
            }
        }
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        Direction face = hit.getDirection();
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos.relative(face), face, event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        InteractionResult result = use(level, pos, player, event.getHand(), face);
        if (result != InteractionResult.PASS) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    private static BlockHitResult fieldHit(ServerLevel level, Vec3 start, Vec3 end) {
        return BlockGetter.traverseBlocks(start, end, level, (world, pos) -> {
            if (!world.hasChunkAt(pos) || !world.getBlockState(pos).isAir()) {
                return null;
            }
            ContentCell cell = LiquidAccess.cell(world, pos);
            if (cell.empty()) {
                return null;
            }
            return Shapes.box(0.0, 0.0, 0.0, 1.0, Math.min(1.0, cell.volume()), 1.0)
                    .clip(start, end, pos.immutable());
        }, world -> null);
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player,
                                        InteractionHand hand) {
        return use(level, pos, player, hand, null);
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player,
                                        InteractionHand hand, Direction face) {
        return use(level, pos, player, hand, face, Double.NaN);
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player,
                                        InteractionHand hand, Direction face, double hitY) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (FluidServerRuntime.deferOldChain(server)) {
            return FluidBucketCompat.handles(held)
                    ? FluidBucketCompat.use(server, pos, player, hand, face, hitY)
                    : InteractionResult.PASS;
        }
        ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (heldId == null) {
            return InteractionResult.PASS;
        }
        ContainerView.Content content = ContainerView.of(heldId);
        ContentCell actualContent = held.get(ElesoraComponents.CONTENT_CELL.get());
        ResourceLocation declaredShell = ContainerView.shellOf(heldId);
        boolean filledContainer = actualContent != null && !actualContent.empty() && declaredShell != null;
        boolean filledShell = actualContent != null && !actualContent.empty()
                && !ContainerView.itemsForShell(heldId, "fluid").isEmpty();
        if (content.present() && ContainerView.hasReader(heldId, "fluid") || filledContainer || filledShell) {
            if (filledContainer || filledShell) {
                content = new ContainerView.Content("shell", filledContainer ? declaredShell : heldId, "");
            }
            if (held.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
                return InteractionResult.FAIL;
            }
            boolean contained = server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity
                    || !LiquidAccess.cell(server, pos).empty() || Reservoir.entryAt(server, pos) != null
                    || server.getBlockState(pos).hasProperty(BlockStateProperties.WATERLOGGED);
            if (!contained && face != null && canPour(server, pos.relative(face))) {
                pos = pos.relative(face);
            }
            if (!canPour(server, pos)) {
                if (face == null || !canPour(server, pos.relative(face))) {
                    return InteractionResult.CONSUME;
                }
                pos = pos.relative(face);
            }
            var target = pos;
            var container = content;
            if (held.getCount() != 1 || !server.hasChunkAt(target)) {
                return InteractionResult.FAIL;
            }
            return PlayerFluidExchange.execute(server, player, hand,
                    () -> pour(server, target, player, hand, heldId, container));
        }
        if (!ContainerView.itemsForShell(heldId, "fluid").isEmpty()) {
            if (held.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
                return InteractionResult.FAIL;
            }
            var target = pos;
            if (!server.hasChunkAt(target)) {
                return InteractionResult.FAIL;
            }
            InteractionResult result = PlayerFluidExchange.execute(server, player, hand,
                    () -> fill(server, target, player, hand, heldId));
            if (result == InteractionResult.PASS && (server.getBlockEntity(target) instanceof SubstanceLiquidBlockEntity
                    || !LiquidAccess.cell(server, target).empty() || Reservoir.entryAt(server, target) != null)) {
                return InteractionResult.FAIL;
            }
            return result;
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult pour(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand, ResourceLocation heldId,
                                          ContainerView.Content content) {
        if (!canPour(level, pos)) {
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
            CompositionData species = ReservoirHeat.compositionOf(heldId);
            if (species.empty()) {
                return InteractionResult.PASS;
            }
            double temperature = LiquidAccess.ambient(level, pos);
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
        boolean reservoir = LiquidAccess.cell(level, pos).empty()
                && Reservoir.entryAt(level, pos) != null;
        ContentCell left = reservoir
                ? Reservoir.inject(level, pos, stored) ? ContentCell.EMPTY : stored
                : LiquidAccess.insert(level, pos, stored);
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

    private static boolean canPour(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && (Reservoir.entryAt(level, pos) != null
                || LiquidAccess.canHold(level, pos));
    }

    private static InteractionResult fill(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand, ResourceLocation shellId) {
        List<ResourceLocation> candidates = ContainerView.itemsForShell(shellId, "fluid");
        if (candidates.isEmpty()) {
            return InteractionResult.PASS;
        }
        ContentCell cell = level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                ? holder.cell() : LiquidAccess.cell(level, pos);
        if (cell.empty()) {
            var plan = Reservoir.previewMixture(level, pos, LiquidVolume.FULL);
            if (plan == null) {
                return InteractionResult.PASS;
            }
            var extraction = plan.result();
            ResourceLocation filledId = extraction.cell().moles().size() == 1
                    ? matchingItem(candidates, extraction.cell().moles().keySet().iterator().next()) : null;
            Item filled = BuiltInRegistries.ITEM.getOptional(filledId == null ? shellId : filledId).orElse(null);
            if (filled == null || !plan.commit(level, pos)) {
                return InteractionResult.PASS;
            }
            record(level, pos, hand, player, filled, extraction.cell());
            return InteractionResult.CONSUME;
        }
        ContentCell removed = LiquidAccess.takeLayer(level, pos, 1.0,
                LiquidVolume.FULL, true);
        if (removed.empty()) {
            return InteractionResult.PASS;
        }
        ResourceLocation filledId = removed.moles().size() == 1
                ? matchingItem(candidates, removed.moles().keySet().iterator().next()) : null;
        Item filled = BuiltInRegistries.ITEM.getOptional(filledId == null ? shellId : filledId).orElse(null);
        if (filled == null) {
            return InteractionResult.FAIL;
        }
        record(level, pos, hand, player, filled, removed);
        return InteractionResult.CONSUME;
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
                                                 CompositionData material) {
        ResourceLocation match = null;
        for (ResourceLocation candidate : candidates) {
            if (ReservoirHeat.compositionOf(candidate).equals(material)) {
                if (match != null && !match.equals(candidate)) {
                    return null;
                }
                match = candidate;
            }
        }
        return match;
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
