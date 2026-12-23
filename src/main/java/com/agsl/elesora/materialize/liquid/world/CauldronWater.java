package com.agsl.elesora.materialize.liquid.world;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class CauldronWater {
    public static final int LEVELS = 3;

    private CauldronWater() {
    }

    public static boolean isWaterCauldron(BlockState state) {
        return state != null && (state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON));
    }

    public static double unit() {
        return LiquidGeometry.fullVolume() / LEVELS;
    }

    public static int level(double volume, double fullVolume) {
        if (!(volume > 1.0e-9) || !(fullVolume > 0.0)) {
            return 0;
        }
        double unit = fullVolume / LEVELS;
        return Math.max(1, Math.min(LEVELS, (int) Math.ceil(volume / unit - 1.0e-9)));
    }

    public static BlockState stateFor(double volume, double fullVolume) {
        int level = level(volume, fullVolume);
        if (level <= 0) {
            return Blocks.CAULDRON.defaultBlockState();
        }
        return Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(LayeredCauldronBlock.LEVEL, level);
    }
}
