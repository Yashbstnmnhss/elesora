package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

public final class CarrierExchange {
    private CarrierExchange() {
    }

    public static void put(ServerLevel level, BlockPos pos, ContentCell cell) {
        LiquidAccess.put(level, pos, cell);
    }

    public static void clear(ServerLevel level, BlockPos pos) {
        LiquidAccess.put(level, pos, ContentCell.EMPTY);
    }
}
