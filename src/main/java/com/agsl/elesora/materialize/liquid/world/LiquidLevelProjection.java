package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.compat.FireCompat;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.Set;
import java.util.TreeSet;

public final class LiquidLevelProjection {
    private LiquidLevelProjection() {
    }

    public static BlockState fluidState(LiquidProjection.View view) {
        if (view == null || view.volume() <= 0.0) {
            return null;
        }
        FluidRules.Anchor anchor = FluidRules.get().anchor(view.anchorRole());
        ResourceLocation id = anchor == null ? null : ResourceLocation.tryParse(anchor.fluid());
        if (id == null) {
            return null;
        }
        Fluid fluid = BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
        if (fluid == Fluids.EMPTY) {
            return null;
        }
        FluidState fluidState = fluid.defaultFluidState();
        BlockState state = fluidState.createLegacyBlock();
        if (state.getBlock() instanceof LiquidBlock && state.hasProperty(LiquidBlock.LEVEL)) {
            state = state.setValue(LiquidBlock.LEVEL, view.vanillaLevel());
        }
        return state;
    }

    public static int project(ServerLevel level, ElementTable table, LiquidWorld world,
                              Set<BlockPos> managed, Iterable<BlockPos> positions,
                              CompositionData primaryWater, Set<CompositionData> waterLikeSpecies) {
        if (level == null || table == null || world == null || managed == null || positions == null) {
            return 0;
        }
        int changed = 0;
        TreeSet<BlockPos> ordered = new TreeSet<>();
        for (BlockPos pos : positions) {
            if (pos != null) {
                ordered.add(pos.immutable());
            }
        }
        Set<CompositionData> waterLike = waterLikeSpecies == null ? Set.of() : waterLikeSpecies;
        for (BlockPos pos : ordered) {
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                continue;
            }
            FluidContent content = world.cell(pos);
            BlockState current = level.getBlockState(pos);
            if (CauldronWater.isWaterCauldron(current)) {
                double full = LiquidGeometry.fullVolume();
                double volume = VolumeModel.volume(table, content);
                BlockState target = CauldronWater.stateFor(volume, full);
                if (!current.equals(target)) {
                    level.setBlock(pos, target, 2);
                    changed++;
                }
                if (volume > 0.0) {
                    managed.add(pos);
                } else {
                    managed.remove(pos);
                }
                continue;
            }
            if (content.empty()) {
                if (managed.remove(pos) && clear(level, pos, current)) {
                    changed++;
                }
                continue;
            }
            double capacity = LiquidGeometry.capacityFor(table, content, current, level, pos);
            if (capacity <= 0.0) {
                continue;
            }
            AqueousView aqueous = AqueousView.of(table, content, waterLike, primaryWater,
                    FluidRules.get().v1().aqueous());
            if (aqueous.aqueous()) {
                FireCompat.extinguishAround(level, pos, aqueous);
            }
            if (current.hasProperty(BlockStateProperties.WATERLOGGED)
                    && !(current.getBlock() instanceof LiquidBlock)) {
                boolean filled = aqueous.aqueous();
                if (current.getValue(BlockStateProperties.WATERLOGGED) != filled) {
                    level.setBlock(pos, current.setValue(BlockStateProperties.WATERLOGGED, filled), 2);
                    managed.add(pos);
                    changed++;
                } else if (filled) {
                    managed.add(pos);
                }
                continue;
            }
            BlockState bubble = bubbleState(level, table, world, pos, content, capacity, aqueous);
            if (bubble != null) {
                if (!current.equals(bubble)) {
                    level.setBlock(pos, bubble, 2);
                    changed++;
                }
                managed.add(pos);
                continue;
            }
            if (!current.isAir() && !current.canBeReplaced()
                    && !(current.getBlock() instanceof LiquidBlock)
                    && !(current.getBlock() instanceof BaseFireBlock)
                    && !(current.getBlock() instanceof BubbleColumnBlock)) {
                continue;
            }
            LiquidProjection.View view = LiquidProjection.of(table, content, capacity);
            BlockState projected = fluidState(view);
            if (projected == null) {
                continue;
            }
            if (!current.isAir() && current.canBeReplaced()
                    && !(current.getBlock() instanceof LiquidBlock)
                    && !(current.getBlock() instanceof BaseFireBlock)
                    && !(current.getBlock() instanceof BubbleColumnBlock)) {
                level.destroyBlock(pos, true);
                current = level.getBlockState(pos);
            }
            if (!current.equals(projected)) {
                level.setBlock(pos, projected, 2);
                managed.add(pos);
                changed++;
            } else {
                managed.add(pos);
            }
        }
        return changed;
    }

    public static int clearManaged(ServerLevel level, Set<BlockPos> managed) {
        if (level == null || managed == null || managed.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (BlockPos pos : new TreeSet<>(managed)) {
            if (level.hasChunkAt(pos) && clear(level, pos, level.getBlockState(pos))) {
                changed++;
            }
        }
        managed.clear();
        return changed;
    }

    private static BlockState bubbleState(ServerLevel level, ElementTable table, LiquidWorld world,
                                          BlockPos pos, FluidContent content, double capacity,
                                          AqueousView aqueous) {
        if (content.empty() || capacity <= 0.0 || !aqueous.aqueous()) {
            return null;
        }
        double full = LiquidGeometry.fullVolume();
        if (VolumeModel.volume(table, content) < Math.min(full, capacity) - 1.0e-9) {
            return null;
        }
        BlockPos base = pos;
        for (int guard = 0; guard < 32; guard++) {
            BlockPos below = base.below();
            if (!level.hasChunkAt(below) || level.isOutsideBuildHeight(below)) {
                return null;
            }
            FluidContent belowContent = world.cell(below);
            if (belowContent.empty()
                    || VolumeModel.volume(table, belowContent) < full - 1.0e-9) {
                break;
            }
            BlockState belowState = level.getBlockState(below);
            if (belowState.hasProperty(BlockStateProperties.WATERLOGGED)
                    && !(belowState.getBlock() instanceof LiquidBlock)) {
                break;
            }
            base = below;
        }
        BlockState support = level.getBlockState(base.below());
        boolean soul = support.is(Blocks.SOUL_SAND);
        boolean magma = support.is(Blocks.MAGMA_BLOCK);
        if (!soul && !magma) {
            return null;
        }
        return Blocks.BUBBLE_COLUMN.defaultBlockState()
                .setValue(BubbleColumnBlock.DRAG_DOWN, magma);
    }

    private static boolean clear(ServerLevel level, BlockPos pos, BlockState current) {
        if (current.getBlock() instanceof BubbleColumnBlock) {
            return level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        if (CauldronWater.isWaterCauldron(current)) {
            if (current.is(Blocks.CAULDRON)) {
                return false;
            }
            return level.setBlock(pos, Blocks.CAULDRON.defaultBlockState(), 2);
        }
        if (current.hasProperty(BlockStateProperties.WATERLOGGED)
                && !(current.getBlock() instanceof LiquidBlock)) {
            if (!current.getValue(BlockStateProperties.WATERLOGGED)) {
                return false;
            }
            return level.setBlock(pos, current.setValue(BlockStateProperties.WATERLOGGED, false), 2);
        }
        if (current.getBlock() instanceof LiquidBlock) {
            return level.setBlock(pos, Fluids.EMPTY.defaultFluidState().createLegacyBlock(), 2);
        }
        return false;
    }
}
