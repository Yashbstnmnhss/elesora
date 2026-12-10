package com.agsl.elesora.container;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;

public record Enclosure(boolean sealed, int volume, int scanned, List<BlockPos> escapePoints,
                        BlockPos min, BlockPos max, List<BlockPos> interior) {
    public int width() {
        return max.getX() - min.getX() + 1;
    }

    public int height() {
        return max.getY() - min.getY() + 1;
    }

    public int depth() {
        return max.getZ() - min.getZ() + 1;
    }

    public boolean suitableAsReactor() {
        return sealed && volume >= MIN_REACTOR_VOLUME && volume <= MAX_REACTOR_VOLUME;
    }

    public static final int MIN_REACTOR_VOLUME = 2;
    public static final int MAX_REACTOR_VOLUME = 512;

    static Enclosure open(int scanned, List<BlockPos> escapes, BlockPos start, List<BlockPos> interior) {
        return new Enclosure(false, scanned, scanned, List.copyOf(escapes), start, start,
                List.copyOf(interior));
    }

    static Enclosure of(int volume, int scanned, BlockPos min, BlockPos max, List<BlockPos> interior) {
        return new Enclosure(true, volume, scanned, List.of(), min, max, List.copyOf(interior));
    }

    public static Enclosure empty(BlockPos start) {
        return new Enclosure(false, 0, 0, new ArrayList<>(), start, start, List.of());
    }
}
