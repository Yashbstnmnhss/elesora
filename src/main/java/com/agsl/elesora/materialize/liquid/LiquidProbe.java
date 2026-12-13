package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

public final class LiquidProbe {
    private LiquidProbe() {
    }

    public static LiquidProperties properties(BlockGetter level, BlockPos pos) {
        if (level != null && pos != null
                && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            return holder.properties();
        }
        return LiquidProperties.DEFAULT;
    }

    public static int tint(BlockGetter level, BlockPos pos) {
        return properties(level, pos).tint();
    }
}
