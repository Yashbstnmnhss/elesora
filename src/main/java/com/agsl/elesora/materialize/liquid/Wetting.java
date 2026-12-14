package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class Wetting {
    private Wetting() {
    }

    public static double of(BlockState state) {
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return 1.0;
        }
        if (state.hasProperty(BlockStateProperties.MOISTURE)) {
            int moisture = state.getValue(BlockStateProperties.MOISTURE);
            return moisture <= 0 ? 0.0 : Math.min(0.7, 0.25 + moisture * 0.06);
        }
        Block block = state.getBlock();
        AbsorbentSpec absorbent = AbsorbentSpec.Holder.match(block);
        return absorbent != null && absorbent.wet() != null
                && BuiltInRegistries.BLOCK.getKey(block).equals(absorbent.wet()) ? 0.9 : 0.0;
    }

    public static boolean wet(BlockState state) {
        return of(state) > 0.0;
    }
}
