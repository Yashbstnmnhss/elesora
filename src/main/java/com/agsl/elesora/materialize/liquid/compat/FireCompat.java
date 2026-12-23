package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class FireCompat {
    private FireCompat() {
    }

    public static int extinguishAround(ServerLevel level, BlockPos center, AqueousView view) {
        if (level == null || center == null || view == null || !view.extinguishesFire()) {
            return 0;
        }
        int changed = 0;
        for (Direction direction : Direction.values()) {
            if (extinguish(level, center.relative(direction))) {
                changed++;
            }
        }
        return changed;
    }

    public static boolean extinguish(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.hasChunkAt(pos)
                || level.isOutsideBuildHeight(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BaseFireBlock)) {
            return false;
        }
        if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) {
            return false;
        }
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS,
                0.5F, 2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
        return true;
    }
}
