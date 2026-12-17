package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

public final class CarrierExchange {
    private CarrierExchange() {
    }

    public static void put(ServerLevel level, BlockPos pos, ContentCell cell) {
        ContentField.get(level).put(pos, cell);
        LiquidFieldManager.sync(level, pos);
    }

    public static void clear(ServerLevel level, BlockPos pos) {
        ContentField.get(level).put(pos, ContentCell.EMPTY);
        LiquidFieldManager.sync(level, pos);
    }
}
