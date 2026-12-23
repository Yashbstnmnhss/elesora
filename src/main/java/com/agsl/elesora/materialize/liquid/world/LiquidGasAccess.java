package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.container.FieldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public final class LiquidGasAccess {
    private LiquidGasAccess() {
    }

    public static boolean canVent(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        if (FieldManager.state(level).gasPassage(pos, pos.above())) {
            return true;
        }
        BlockPos above = pos.above();
        if (!level.hasChunkAt(above) || level.isOutsideBuildHeight(above)) {
            return false;
        }
        BlockState aboveState = level.getBlockState(above);
        if (!aboveState.getCollisionShape(level, above).isEmpty()) {
            return false;
        }
        return LiquidGeometry.faceOpen(level.getBlockState(pos), level, pos, Direction.UP) > 0.0;
    }
}
