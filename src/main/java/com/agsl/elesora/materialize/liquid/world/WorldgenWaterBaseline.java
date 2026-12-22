package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public final class WorldgenWaterBaseline {
    private WorldgenWaterBaseline() {
    }

    public static FluidContent sourceCell(ElementTable table, CompositionData water,
                                          double temperature, double capacity) {
        if (table == null || water == null || water.empty() || !Double.isFinite(capacity) || capacity <= 0.0) {
            return FluidContent.EMPTY;
        }
        double molarVolume = VolumeModel.molarVolume(table, water);
        if (!Double.isFinite(molarVolume) || molarVolume <= 0.0) {
            return FluidContent.EMPTY;
        }
        return FluidContent.of(water, capacity / molarVolume, temperature);
    }

    public static Map<BlockPos, FluidContent> sources(ElementTable table, CompositionData water,
                                                      Iterable<BlockPos> positions,
                                                      double temperature, double capacity) {
        TreeMap<BlockPos, FluidContent> result = new TreeMap<>();
        FluidContent cell = sourceCell(table, water, temperature, capacity);
        if (cell.empty() || positions == null) {
            return Map.of();
        }
        for (BlockPos position : positions) {
            if (position != null) {
                result.put(position.immutable(), cell);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public static CompoundTag baselineTag(BlockPos position, FluidContent content) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("pos", position.asLong());
        tag.put("content", FluidContentTag.write(content));
        return tag;
    }
}
