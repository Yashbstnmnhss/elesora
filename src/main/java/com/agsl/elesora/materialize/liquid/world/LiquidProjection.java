package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;

public final class LiquidProjection {
    private LiquidProjection() {
    }

    public record View(double volume, double fraction, int vanillaLevel, boolean source) {
        public View {
            volume = Math.max(0.0, volume);
            fraction = Math.max(0.0, Math.min(1.0, fraction));
        }
    }

    public static View of(ElementTable table, FluidContent content, double capacity) {
        if (table == null || content == null || content.empty() || !Double.isFinite(capacity) || capacity <= 0.0) {
            return new View(0.0, 0.0, 8, false);
        }
        double volume = VolumeModel.volume(table, content);
        if (!Double.isFinite(volume) || volume <= 0.0) {
            return new View(0.0, 0.0, 8, false);
        }
        double fraction = Math.max(0.0, Math.min(1.0, volume / capacity));
        if (fraction >= 1.0 - 1.0e-9) {
            return new View(volume, 1.0, 0, true);
        }
        int level = Math.max(1, Math.min(7, (int) Math.round((1.0 - fraction) * 8.0)));
        return new View(volume, fraction, level, false);
    }
}
