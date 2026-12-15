package com.agsl.elesora.container;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public record Enclosure(boolean sealed, int volume, int scanned, List<BlockPos> escapePoints,
                        BlockPos min, BlockPos max, List<BlockPos> interior) {
    public static final int MIN_REACTOR_VOLUME = 2;
    public static final int MAX_REACTOR_VOLUME = 512;

    static Enclosure open(List<BlockPos> escapes, List<BlockPos> interior) {
        return new Enclosure(false, 64, 64, List.copyOf(escapes), BlockPos.ZERO, BlockPos.ZERO,
                List.copyOf(interior));
    }

    static Enclosure of(int volume, int scanned, BlockPos min, BlockPos max, List<BlockPos> interior) {
        return new Enclosure(true, volume, scanned, List.of(), min, max, List.copyOf(interior));
    }

    public static Enclosure empty(BlockPos start) {
        return new Enclosure(false, 0, 0, new ArrayList<>(), start, start, List.of());
    }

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

    public String geometryKey() {
        return geometryKey(1.0);
    }

    public String geometryKey(double cellSize) {
        return min.getX() + "," + min.getY() + "," + min.getZ()
                + "|" + width() + "," + height() + "," + depth()
                + "|cell=" + String.format(Locale.ROOT, "%.4f", cellSize);
    }
}
