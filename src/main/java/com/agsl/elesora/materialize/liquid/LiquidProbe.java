package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;

public final class LiquidProbe {
    private LiquidProbe() {
    }

    public static LiquidProperties properties(BlockGetter level, BlockPos pos) {
        if (level != null && pos != null
                && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            return holder.properties();
        }
        if (level instanceof ServerLevel server && pos != null && server.hasChunkAt(pos)) {
            ContentCell cell = ContentField.get(server).cell(pos);
            var table = ElementTableHolder.get();
            if (!cell.empty() && table != null) {
                var counts = cell.moles().size() == 1
                        ? cell.moles().keySet().iterator().next().counts() : cell.mixture();
                return LiquidProperties.of(table, counts, cell.temperature());
            }
        }
        return LiquidProperties.DEFAULT;
    }

    public static int tint(BlockGetter level, BlockPos pos) {
        return properties(level, pos).tint();
    }
}
