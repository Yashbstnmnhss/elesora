package com.agsl.elesora.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;

import com.agsl.elesora.materialize.gas.GasRenderPayload;

/**
 * Client-side mirror of the server gas cells with temporal smoothing.
 *
 * <p>Snapshots arrive a few times per second. Drawing them directly makes cells pop and
 * strobe, so every cell keeps a displayed alpha/size that eases toward the latest snapshot
 * every frame, and cells that leave the snapshot fade out instead of vanishing.</p>
 */
public final class GasVolumeState {
    private static final float FADE_TAU_TICKS = 1.6F;

    public static final class Cell {
        private final int x;
        private final int y;
        private final int z;
        private final long key;
        private int color;
        private float targetAlpha;
        private float targetSize;
        private float alpha;
        private float size;

        private Cell(GasRenderPayload.Cell source) {
            this.x = source.x();
            this.y = source.y();
            this.z = source.z();
            this.key = BlockPos.asLong(source.x(), source.y(), source.z());
            this.color = source.color();
            this.targetSize = source.size();
            this.targetAlpha = source.alpha();
            // Fade new cells in so the leading edge does not pop.
            this.alpha = 0.0F;
            this.size = source.size();
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public int color() {
            return color;
        }

        public long key() {
            return key;
        }

        public float alpha() {
            return alpha;
        }

        public float size() {
            return size;
        }

        public boolean fadingOut() {
            return targetAlpha <= 0.0001F;
        }

        private void update(float deltaTicks) {
            float factor = 1.0F - (float) Math.exp(-Math.max(0.0F, deltaTicks) / FADE_TAU_TICKS);
            alpha += (targetAlpha - alpha) * factor;
            size += (targetSize - size) * factor;
        }
    }

    private static final Map<Long, Cell> CELLS = new HashMap<>();
    private static List<Cell> snapshot = List.of();

    private GasVolumeState() {
    }

    public static synchronized void accept(GasRenderPayload payload) {
        Set<Long> seen = new HashSet<>();
        for (GasRenderPayload.Cell incoming : payload.cells()) {
            long key = BlockPos.asLong(incoming.x(), incoming.y(), incoming.z());
            seen.add(key);
            Cell cell = CELLS.get(key);
            if (cell == null) {
                cell = new Cell(incoming);
                CELLS.put(key, cell);
            } else {
                cell.color = incoming.color();
                cell.targetAlpha = incoming.alpha();
                cell.targetSize = incoming.size();
            }
        }
        for (Iterator<Cell> iterator = CELLS.values().iterator(); iterator.hasNext();) {
            Cell cell = iterator.next();
            if (!seen.contains(cell.key())) {
                // Fade out; the update loop removes it once it is invisible.
                cell.targetAlpha = 0.0F;
            }
        }
        snapshot = List.copyOf(CELLS.values());
    }

    /** Advance the display alpha/size; call once per rendered frame. */
    public static void update(float deltaTicks) {
        List<Cell> current = snapshot;
        for (int i = 0; i < current.size(); i++) {
            Cell cell = current.get(i);
            cell.update(deltaTicks);
        }
        if (!current.isEmpty()) {
            boolean removed = CELLS.values().removeIf(
                    cell -> cell.fadingOut() && cell.alpha() < 0.004F);
            if (removed) {
                snapshot = List.copyOf(CELLS.values());
            }
        }
    }

    public static void clear() {
        CELLS.clear();
        snapshot = List.of();
    }

    public static List<Cell> cells() {
        return snapshot;
    }

    public static int visibleCount() {
        int count = 0;
        for (Cell cell : snapshot) {
            if (cell.alpha() > 0.004F) {
                count++;
            }
        }
        return count;
    }
}
