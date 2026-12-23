package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class ConcreteCompat {
    private ConcreteCompat() {
    }

    public static int hardenAround(ServerLevel level, BlockPos waterPos) {
        if (level == null || waterPos == null) {
            return 0;
        }
        int changed = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos pos = waterPos.offset(dx, dy, dz);
                    if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    Block target = target(level, state);
                    if (target != null && level.setBlock(pos, target.defaultBlockState(), 3)) {
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    private static Block target(ServerLevel level, BlockState state) {
        if (state.isAir() || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        for (ConversionSpec spec : ConversionHolder.all()) {
            if (!"hydration".equals(spec.kind()) || !"water".equals(spec.method())) {
                continue;
            }
            for (ConversionSpec.Pair pair : spec.pairs()) {
                if (!matches(state, id, pair.from())) {
                    continue;
                }
                ConversionSpec.Selector destination = pair.to();
                if (destination.tag()) {
                    continue;
                }
                Block target = BuiltInRegistries.BLOCK.getOptional(destination.location()).orElse(null);
                if (target != null) {
                    return target;
                }
            }
        }
        return null;
    }

    private static boolean matches(BlockState state, ResourceLocation id,
                                   ConversionSpec.Selector selector) {
        if (!selector.tag()) {
            return id.equals(selector.location());
        }
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, selector.location());
        return state.is(tag);
    }
}
