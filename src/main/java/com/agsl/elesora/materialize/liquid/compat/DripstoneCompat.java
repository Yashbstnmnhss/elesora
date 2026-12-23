package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

import java.util.Map;
import java.util.TreeMap;

public final class DripstoneCompat {
    private static final float WATER_DRIP_CHANCE = 0.17578125F;

    private DripstoneCompat() {
    }

    public static void maybeDrip(ServerLevel level, BlockPos pos, BlockState state, float randChance) {
        if (level == null || pos == null || state == null
                || !(state.getBlock() instanceof PointedDripstoneBlock)) {
            return;
        }
        if (!state.hasProperty(PointedDripstoneBlock.TIP_DIRECTION)
                || state.getValue(PointedDripstoneBlock.TIP_DIRECTION) != Direction.DOWN) {
            return;
        }
        if (level.getBlockState(pos.above()).getBlock() instanceof PointedDripstoneBlock) {
            return;
        }
        if (randChance >= WATER_DRIP_CHANCE) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos sourcePos = pos.above();
        if (!level.hasChunkAt(sourcePos) || level.isOutsideBuildHeight(sourcePos)) {
            return;
        }
        if (!aqueousCell(level, table, sourcePos)) {
            return;
        }
        BlockPos tip = findTip(level, pos, state);
        if (tip == null) {
            return;
        }
        for (int distance = 1; distance <= 10; distance++) {
            BlockPos below = tip.below(distance);
            if (!level.hasChunkAt(below) || level.isOutsideBuildHeight(below)) {
                return;
            }
            BlockState belowState = level.getBlockState(below);
            if (CauldronWater.isWaterCauldron(belowState)) {
                FluidContent current = FluidServerRuntime.cell(level, below);
                if (LiquidGeometry.fullVolume() - VolumeModel.volume(table, current) > 1.0e-9) {
                    transferDrip(level, below);
                }
                return;
            }
            if (!belowState.isAir()) {
                return;
            }
        }
    }

    public static boolean transferDrip(ServerLevel level, BlockPos cauldronPos) {
        if (level == null || cauldronPos == null) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return false;
        }
        BlockState state = level.getBlockState(cauldronPos);
        if (!CauldronWater.isWaterCauldron(state)) {
            return false;
        }
        BlockPos tip = PointedDripstoneBlock.findStalactiteTipAboveCauldron(level, cauldronPos);
        if (tip == null) {
            return false;
        }
        BlockPos sourcePos = tip.above();
        while (level.hasChunkAt(sourcePos)
                && level.getBlockState(sourcePos).getBlock() instanceof PointedDripstoneBlock) {
            sourcePos = sourcePos.above();
        }
        if (!level.hasChunkAt(sourcePos) || level.isOutsideBuildHeight(sourcePos)) {
            return false;
        }
        FluidContent source = FluidServerRuntime.cell(level, sourcePos);
        if (!aqueous(level, table, source)) {
            return false;
        }
        FluidContent current = FluidServerRuntime.cell(level, cauldronPos);
        double full = LiquidGeometry.fullVolume();
        double free = full - VolumeModel.volume(table, current);
        double available = VolumeModel.volume(table, source);
        double taken = Math.min(Math.min(CauldronWater.unit(), available), free);
        if (!(taken > 1.0e-12)) {
            return false;
        }
        LiquidTransfer.Split split = LiquidTransfer.split(table, source, taken);
        if (split.portion().empty()) {
            return false;
        }
        FluidContent next = LiquidTransfer.credit(table, current, split.portion(), full);
        if (next == null) {
            return false;
        }
        Map<BlockPos, FluidContent> changes = new TreeMap<>();
        changes.put(sourcePos.immutable(), split.remaining());
        changes.put(cauldronPos.immutable(), next);
        FluidServerRuntime.commit(level, changes);
        return true;
    }

    private static boolean aqueousCell(ServerLevel level, ElementTable table, BlockPos pos) {
        return aqueous(level, table, FluidServerRuntime.cell(level, pos));
    }

    private static boolean aqueous(ServerLevel level, ElementTable table, FluidContent content) {
        if (content.empty()) {
            return false;
        }
        AqueousView view = AqueousView.of(table, content, FluidServerRuntime.waterLikeSpecies(level),
                FluidServerRuntime.primaryWater(level), FluidRules.get().v1().aqueous());
        return view.aqueous();
    }

    private static BlockPos findTip(ServerLevel level, BlockPos start, BlockState state) {
        BlockPos cursor = start;
        BlockState current = state;
        while (current.getBlock() instanceof PointedDripstoneBlock
                && current.hasProperty(PointedDripstoneBlock.TIP_DIRECTION)
                && current.getValue(PointedDripstoneBlock.TIP_DIRECTION) == Direction.DOWN) {
            if (current.hasProperty(PointedDripstoneBlock.THICKNESS)
                    && current.getValue(PointedDripstoneBlock.THICKNESS) == DripstoneThickness.TIP) {
                return cursor.immutable();
            }
            cursor = cursor.below();
            if (!level.hasChunkAt(cursor) || level.isOutsideBuildHeight(cursor)) {
                return null;
            }
            current = level.getBlockState(cursor);
        }
        return null;
    }
}
