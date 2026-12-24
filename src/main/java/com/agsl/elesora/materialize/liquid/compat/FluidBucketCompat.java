package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.PlayerFluidExchange;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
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
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class FluidBucketCompat {
    private FluidBucketCompat() {
    }

    private record BucketSpec(ResourceLocation waterBucketId, ResourceLocation emptyBucketId,
                              Item waterBucket, Item emptyBucket, Fluid fluid, double temperature) {
    }

    private static BucketSpec specForAnchor(String role) {
        FluidRules.Anchor anchor = FluidRules.get().anchor(role);
        if (anchor == null) {
            return null;
        }
        ResourceLocation waterId = ResourceLocation.tryParse(anchor.item());
        if (waterId == null) {
            return null;
        }
        ResourceLocation shellId = ContainerView.shellOf(waterId);
        if (shellId == null) {
            return null;
        }
        Item waterItem = BuiltInRegistries.ITEM.getOptional(waterId).orElse(null);
        Item emptyItem = BuiltInRegistries.ITEM.getOptional(shellId).orElse(null);
        if (waterItem == null || emptyItem == null) {
            return null;
        }
        ResourceLocation fluidId = ResourceLocation.tryParse(anchor.fluid());
        Fluid fluid = fluidId == null ? Fluids.EMPTY
                : BuiltInRegistries.FLUID.getOptional(fluidId).orElse(Fluids.EMPTY);
        return new BucketSpec(waterId, shellId, waterItem, emptyItem, fluid, anchor.temperature());
    }

    public static boolean handles(ItemStack stack) {
        return specFor(stack) != null;
    }

    private static List<String> anchorRoles() {
        List<String> roles = new ArrayList<>();
        if (FluidRules.get().anchor("neutral") != null) {
            roles.add("neutral");
        }
        if (FluidRules.get().anchor("hot") != null) {
            roles.add("hot");
        }
        List<String> rest = new ArrayList<>(FluidRules.get().anchors().keySet());
        Collections.sort(rest);
        for (String role : rest) {
            if (!roles.contains(role)) {
                roles.add(role);
            }
        }
        return roles;
    }

    private static BucketSpec specFor(ItemStack held) {
        if (held == null || held.isEmpty()) {
            return null;
        }
        for (String role : anchorRoles()) {
            BucketSpec spec = specForAnchor(role);
            if (spec != null && held.getItem() == spec.waterBucket()) {
                return spec;
            }
        }
        for (String role : anchorRoles()) {
            BucketSpec spec = specForAnchor(role);
            if (spec != null && held.getItem() == spec.emptyBucket()) {
                return spec;
            }
        }
        return null;
    }

    private static BucketSpec selectSpec(Level level, BlockPos pos, ItemStack held) {
        BucketSpec direct = specFor(held);
        if (direct == null) {
            return null;
        }
        if (held.getItem() == direct.emptyBucket() && level instanceof ServerLevel server
                && pos != null) {
            ElementTable table = ElementTableHolder.get();
            FluidContent content = FluidServerRuntime.cell(server, pos);
            if (table != null && !content.empty()) {
                if (FluidProperties.of(table, content).hot()) {
                    BucketSpec hot = specForAnchor("hot");
                    if (hot != null) {
                        return hot;
                    }
                }
                for (String role : anchorRoles()) {
                    if ("hot".equals(role)) {
                        continue;
                    }
                    BucketSpec candidate = specForAnchor(role);
                    if (candidate == null) {
                        continue;
                    }
                    var species = WaterSpecies.fromItem(candidate.waterBucketId(), table);
                    if (!species.empty() && content.amounts().containsKey(species)) {
                        return candidate;
                    }
                }
            }
        }
        return direct;
    }

    private static boolean supported(ItemStack stack, BucketSpec spec) {
        return spec != null && stack != null && !stack.isEmpty()
                && (stack.getItem() == spec.waterBucket() || stack.getItem() == spec.emptyBucket());
    }

    private static boolean matchesFluid(Fluid fluid, Fluid main) {
        if (fluid == main) {
            return true;
        }
        if (main instanceof FlowingFluid flowing) {
            return fluid == flowing.getSource() || fluid == flowing.getFlowing();
        }
        return false;
    }

    public static void useItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BucketSpec spec = specFor(event.getItemStack());
        if (!supported(event.getItemStack(), spec)) {
            return;
        }
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        boolean empty = held.getItem() == spec.emptyBucket();
        BlockHitResult hit = Item.getPlayerPOVHitResult(level, player,
                empty ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        Direction face = hit.getDirection();
        if (!level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos.relative(face), face, held)) {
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

    public static InteractionResult use(ServerLevel level, BlockPos pos, Player player,
                                        InteractionHand hand, Direction face) {
        return use(level, pos, player, hand, face, Double.NaN);
    }

    public static InteractionResult use(ServerLevel level, BlockPos pos, Player player,
                                        InteractionHand hand, Direction face, double hitY) {
        if (level == null || pos == null || player == null || hand == null) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        BucketSpec spec = selectSpec(level, pos, held);
        if (!supported(held, spec)) {
            return InteractionResult.PASS;
        }
        if (held.getItem() == spec.waterBucket()) {
            if (held.getItem() instanceof BucketItem bucket
                    && !matchesFluid(bucket.content, spec.fluid())) {
                return InteractionResult.PASS;
            }
            return PlayerFluidExchange.execute(level, player, hand,
                    () -> pour(level, pos, face, hitY, player, hand, held, spec));
        }
        if (held.getItem() instanceof BucketItem bucket
                && bucket.content != Fluids.EMPTY
                && !matchesFluid(bucket.content, spec.fluid())) {
            return InteractionResult.PASS;
        }
        return PlayerFluidExchange.execute(level, player, hand,
                () -> fill(level, pos, player, hand, held, spec));
    }

    private static InteractionResult pour(ServerLevel level, BlockPos pos, Direction face,
                                          double hitY, Player player, InteractionHand hand,
                                          ItemStack held, BucketSpec spec) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return InteractionResult.PASS;
        }
        FluidContent bucketContent = bucketContent(table, held, spec);
        if (bucketContent.empty()) {
            return InteractionResult.PASS;
        }
        BlockPos target = null;
        BlockState clicked = level.getBlockState(pos);
        boolean stairTop = face == Direction.UP && Double.isFinite(hitY)
                && clicked.getBlock() instanceof StairBlock
                && hitY - pos.getY() >= 0.9
                && canPourInto(level, table, pos.above());
        boolean cauldron = CauldronWater.isWaterCauldron(clicked);
        if (stairTop) {
            target = pos.above();
        } else if (cauldron) {
            if (!canReceive(level, table, pos)) {
                return InteractionResult.CONSUME;
            }
            target = pos;
        } else if (canPourInto(level, table, pos)) {
            target = pos;
        } else if (face != null && canPourInto(level, table, pos.relative(face))) {
            target = pos.relative(face);
        }
        if (target == null) {
            if (face != null && CauldronWater.isWaterCauldron(level.getBlockState(pos.relative(face)))) {
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
        double before = VolumeModel.volume(table, bucketContent);
        FluidContent remaining = FluidServerRuntime.place(level, target, bucketContent);
        double placed = before - VolumeModel.volume(table, remaining);
        if (!(placed > 1.0e-12)) {
            return CauldronWater.isWaterCauldron(level.getBlockState(target))
                    ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        if (!player.hasInfiniteMaterials()) {
            ItemStack result;
            if (remaining.empty()) {
                result = new ItemStack(spec.emptyBucket());
            } else {
                result = new ItemStack(spec.waterBucket());
                result.set(ElesoraComponents.CONTENT_CELL.get(), toCell(table, remaining));
            }
            replaceHeld(player, hand, held, result);
        }
        playSound(level, target, "bucket_empty");
        return InteractionResult.CONSUME;
    }

    private static InteractionResult fill(ServerLevel level, BlockPos pos, Player player,
                                          InteractionHand hand, ItemStack held, BucketSpec spec) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return InteractionResult.PASS;
        }
        if (AbsorbentSpec.Holder.match(level.getBlockState(pos).getBlock()) != null) {
            return InteractionResult.PASS;
        }
        FluidContent content = FluidServerRuntime.cell(level, pos);
        if (content.empty()) {
            return InteractionResult.PASS;
        }
        if (LiquidGeometry.capacity(level.getBlockState(pos), level, pos) <= 0.0) {
            return InteractionResult.PASS;
        }
        double bucketCapacity = LiquidGeometry.fullVolume();
        LiquidTransfer.Split split = LiquidTransfer.split(table, content, bucketCapacity);
        if (split.portion().empty()) {
            return InteractionResult.PASS;
        }
        FluidServerRuntime.commit(level, Map.of(pos, split.remaining()));
        ItemStack result = new ItemStack(spec.waterBucket());
        result.set(ElesoraComponents.CONTENT_CELL.get(), toCell(table, split.portion()));
        replaceHeld(player, hand, held, result);
        playSound(level, pos, "bucket_fill");
        return InteractionResult.CONSUME;
    }

    private static boolean canPourInto(ServerLevel level, ElementTable table, BlockPos pos) {
        if (level == null || pos == null || table == null || !level.hasChunkAt(pos)
                || level.isOutsideBuildHeight(pos)) {
            return false;
        }
        return LiquidGeometry.capacity(level.getBlockState(pos), level, pos) > 0.0;
    }

    private static boolean canReceive(ServerLevel level, ElementTable table, BlockPos pos) {
        if (level == null || pos == null || table == null || !level.hasChunkAt(pos)
                || level.isOutsideBuildHeight(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (AbsorbentSpec.Holder.match(state.getBlock()) != null) {
            return false;
        }
        double capacity = LiquidGeometry.capacity(state, level, pos);
        if (!(capacity > 0.0)) {
            return false;
        }
        FluidContent current = FluidServerRuntime.cell(level, pos);
        return capacity - VolumeModel.volume(table, current) > 1.0e-12;
    }

    private static FluidContent bucketContent(ElementTable table, ItemStack held, BucketSpec spec) {
        ContentCell stored = held.get(ElesoraComponents.CONTENT_CELL.get());
        if (stored != null && !stored.empty()) {
            return new FluidContent(stored.moles(), stored.temperature());
        }
        CompositionData species = WaterSpecies.fromItem(spec.waterBucketId(), table);
        if (species.empty()) {
            species = WaterSpecies.fromRules();
        }
        if (species.empty()) {
            return FluidContent.EMPTY;
        }
        return WorldgenWaterBaseline.sourceCell(table, species, spec.temperature(),
                LiquidGeometry.fullVolume());
    }

    private static ContentCell toCell(ElementTable table, FluidContent content) {
        if (content == null || content.empty() || table == null) {
            return ContentCell.EMPTY;
        }
        double volume = Math.max(1.0e-9, Math.min(LiquidVolume.FULL,
                VolumeModel.volume(table, content)));
        return new ContentCell(volume, content.amounts(), content.temperature());
    }

    private static void replaceHeld(Player player, InteractionHand hand, ItemStack held,
                                    ItemStack result) {
        if (player.hasInfiniteMaterials()) {
            ItemStack single = result.copy();
            single.setCount(1);
            player.setItemInHand(hand, single);
            return;
        }
        if (held.getCount() > 1) {
            int slot = player.getInventory().getFreeSlot();
            if (slot >= 0) {
                player.getInventory().setItem(slot, result);
            } else {
                player.drop(result, false);
            }
            held.shrink(1);
            return;
        }
        player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, result));
    }

    private static void playSound(ServerLevel level, BlockPos pos, String key) {
        ResourceLocation id = ResourceLocation.tryParse(FluidRules.get().sound(key));
        if (id == null) {
            return;
        }
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(null);
        if (sound != null) {
            level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }
}
