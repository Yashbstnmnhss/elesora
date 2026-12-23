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
            double capacity = LiquidGeometry.capacity(current, level, pos);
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
            if (!current.isAir() && !current.canBeReplaced()
                    && !(current.getBlock() instanceof LiquidBlock)
                    && !(current.getBlock() instanceof BaseFireBlock)) {
                continue;
            }
            LiquidProjection.View view = LiquidProjection.of(table, content, capacity);
            BlockState projected = fluidState(view);
            if (projected == null) {
                continue;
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

    private static boolean clear(ServerLevel level, BlockPos pos, BlockState current) {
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
