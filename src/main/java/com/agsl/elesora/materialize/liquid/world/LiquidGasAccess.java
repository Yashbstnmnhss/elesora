package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.container.FieldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public final class LiquidGasAccess {
    private static final Direction[] VENT_ORDER = {
            Direction.UP, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST, Direction.DOWN
    };

    private LiquidGasAccess() {
    }

    public static boolean canVent(ServerLevel level, BlockPos pos) {
        return vent(level, pos) != null;
    }

    public static BlockPos vent(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        for (Direction direction : VENT_ORDER) {
            BlockPos next = pos.relative(direction);
            if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next)) {
                continue;
            }
            if (!FluidServerRuntime.cell(level, next).empty()) {
                continue;
            }
            BlockState nextState = level.getBlockState(next);
            if (!nextState.getFluidState().isEmpty()
                    || !nextState.getCollisionShape(level, next).isEmpty()) {
                continue;
            }
            if (FieldManager.state(level).gasPassage(pos, next)
                    || LiquidGeometry.faceOpen(state, level, pos, direction) > 0.0) {
                return next;
            }
        }
        return null;
    }
}
