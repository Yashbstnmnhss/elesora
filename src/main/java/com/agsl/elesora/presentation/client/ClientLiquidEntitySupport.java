package com.agsl.elesora.presentation.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;

public final class ClientLiquidEntitySupport {
    private ClientLiquidEntitySupport() {
    }

    public static double surface(ClientLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.isAir() && (!(state.getBlock() instanceof LiquidBlock)
                || state.getBlock() instanceof SubstanceLiquidBlock)) {
            return Double.NEGATIVE_INFINITY;
        }
        var cell = LiquidFieldState.cellAt(pos);
        return cell == null || cell.volume() <= 0.0F ? Double.NEGATIVE_INFINITY : pos.getY() + cell.volume();
    }

    public static double waterSurface(ClientLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.isAir() && (!(state.getBlock() instanceof LiquidBlock)
                || state.getBlock() instanceof SubstanceLiquidBlock)) {
            return Double.NEGATIVE_INFINITY;
        }
        var cell = LiquidFieldState.cellAt(pos);
        return cell == null || !cell.water() || cell.volume() <= 0.0F
                ? Double.NEGATIVE_INFINITY : pos.getY() + cell.volume();
    }
}
