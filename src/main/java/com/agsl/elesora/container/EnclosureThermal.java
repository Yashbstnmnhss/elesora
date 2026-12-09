package com.agsl.elesora.container;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class EnclosureThermal {
    private EnclosureThermal() {
    }

    public static ThermalBoundary classify(ServerLevel level, Enclosure enclosure) {
        int insulating = 0;
        int total = 0;
        for (int x = enclosure.min().getX(); x <= enclosure.max().getX(); x++) {
            for (int y = enclosure.min().getY(); y <= enclosure.max().getY(); y++) {
                for (int z = enclosure.min().getZ(); z <= enclosure.max().getZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    total++;
                    if (isInsulating(state)) {
                        insulating++;
                    }
                }
            }
        }
        if (total == 0) {
            return ThermalBoundary.CONDUCTIVE;
        }
        return insulating * 2 >= total ? ThermalBoundary.INSULATING : ThermalBoundary.CONDUCTIVE;
    }

    public static boolean isInsulating(BlockState state) {
        var block = state.getBlock();
        return block == Blocks.WHITE_WOOL
                || block == Blocks.HAY_BLOCK
                || block == Blocks.DIRT
                || block == Blocks.GRASS_BLOCK
                || block == Blocks.SNOW_BLOCK
                || block == Blocks.PACKED_ICE
                || block == Blocks.BLUE_ICE;
    }
}
