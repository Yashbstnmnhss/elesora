package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.ContentCarrier;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.LiquidCarrier;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.ThermalModel;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class SpongeCompat {
    private static final int MAX_ABSORBED = 65;

    private SpongeCompat() {
    }

    public static boolean absorb(ServerLevel level, BlockPos pos, AbsorbentSpec spec) {
        if (level == null || pos == null || spec == null) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            return false;
        }
        double capacity = Math.max(0.0, Math.min(LiquidGeometry.fullVolume(), spec.capacity()));
        if (capacity <= 0.0) {
            return false;
        }
        FluidContent sponge = FluidServerRuntime.cell(level, pos);
        double current = VolumeModel.volume(table, sponge);
        double free = capacity - current;
        if (free <= 1.0e-9) {
            setWet(level, pos, spec);
            return true;
        }
        int radius = Math.max(1, spec.radius());
        FluidRules.Aqueous aqueousRules = FluidRules.get().v1().aqueous();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        Map<BlockPos, Integer> depth = new HashMap<>();
        visited.add(pos.asLong());
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!absorbable(level, table, water, aqueousRules, next)) {
                continue;
            }
            if (visited.add(next.asLong())) {
                queue.addLast(next.immutable());
                depth.put(next.immutable(), 1);
            }
        }
        Map<BlockPos, FluidContent> changes = new TreeMap<>();
        FluidContent accrued = sponge;
        boolean absorbed = false;
        int count = 0;
        while (!queue.isEmpty() && count < MAX_ABSORBED && free > 1.0e-9) {
            BlockPos source = queue.removeFirst();
            count++;
            FluidContent content = FluidServerRuntime.cell(level, source);
            double volume = VolumeModel.volume(table, content);
            if (volume > 0.0) {
                double take = Math.min(free, volume);
                if (take > 1.0e-12) {
                    LiquidTransfer.Split split = LiquidTransfer.split(table, content, take);
                    if (!split.portion().empty()) {
                        changes.put(source, split.remaining());
                        accrued = ThermalModel.mix(table, accrued, split.portion());
                        free -= take;
                        absorbed = true;
                    }
                }
            }
            int sourceDepth = depth.getOrDefault(source, radius);
            if (sourceDepth >= radius) {
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = source.relative(direction);
                if (visited.contains(next.asLong())
                        || !absorbable(level, table, water, aqueousRules, next)) {
                    continue;
                }
                visited.add(next.asLong());
                queue.addLast(next.immutable());
                depth.put(next.immutable(), sourceDepth + 1);
            }
        }
        if (!absorbed) {
            return false;
        }
        changes.put(pos, accrued);
        FluidServerRuntime.commit(level, changes);
        setWet(level, pos, spec);
        level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    private static boolean absorbable(ServerLevel level, ElementTable table,
                                      CompositionData water, FluidRules.Aqueous rules,
                                      BlockPos pos) {
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
            return false;
        }
        BlockPos immutable = pos.immutable();
        FluidContent content = FluidServerRuntime.cell(level, immutable);
        if (content.empty()) {
            return false;
        }
        if (LiquidGeometry.capacity(level.getBlockState(immutable), level, immutable) <= 0.0) {
            return false;
        }
        return AqueousView.of(table, content, Set.of(water), water, rules).aqueous();
    }

    public static InteractionResult squeeze(ServerLevel level, BlockPos pos, Player player,
                                            InteractionHand hand, AbsorbentSpec spec) {
        if (level == null || pos == null || player == null || hand == null || spec == null) {
            return InteractionResult.PASS;
        }
        ContentCell cell = LiquidAccess.cell(level, pos);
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
        LiquidAccess.put(level, pos, ContentCell.EMPTY);
        setBlock(level, pos, spec.dry());
        level.playSound(null, pos, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private static void setBlock(ServerLevel level, BlockPos pos, ResourceLocation id) {
        if (id == null) {
            return;
        }
        Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.AIR);
        if (block != Blocks.AIR) {
            level.setBlock(pos, block.defaultBlockState(), 3);
        }
    }

    private static void setWet(ServerLevel level, BlockPos pos, AbsorbentSpec spec) {
        ResourceLocation id = spec.wet();
        if (id == null) {
            return;
        }
        Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.AIR);
        if (block != Blocks.AIR) {
            level.setBlock(pos, block.defaultBlockState(), 3);
        }
    }
}
