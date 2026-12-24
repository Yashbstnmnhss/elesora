package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;

import java.util.TreeSet;

public final class LiquidProjection {
    private LiquidProjection() {
    }

    public record View(double volume, double fraction, int vanillaLevel, boolean source,
                       String anchorRole) {
        public View {
            volume = Math.max(0.0, volume);
            fraction = Math.max(0.0, Math.min(1.0, fraction));
            anchorRole = anchorRole == null || anchorRole.isBlank() ? "neutral" : anchorRole;
        }

        public View(double volume, double fraction, int vanillaLevel, boolean source) {
            this(volume, fraction, vanillaLevel, source, "neutral");
        }
    }

    private static String role(ElementTable table, FluidContent content) {
        if (FluidProperties.of(table, content).hot()) {
            return "hot";
        }
        for (String candidate : new TreeSet<>(FluidRules.get().anchors().keySet())) {
            if ("neutral".equals(candidate) || "hot".equals(candidate)) {
                continue;
            }
            FluidRules.Anchor anchor = FluidRules.get().anchor(candidate);
            if (anchor == null) {
                continue;
            }
            ResourceLocation item = ResourceLocation.tryParse(anchor.item());
            if (item == null) {
                continue;
            }
            CompositionData species = WaterSpecies.fromItem(item, table);
            if (!species.empty() && content.amounts().containsKey(species)) {
                return candidate;
            }
        }
        return "neutral";
    }

    public static View of(ElementTable table, FluidContent content, double capacity) {
        if (table == null || content == null || content.empty() || !Double.isFinite(capacity) || capacity <= 0.0) {
            return new View(0.0, 0.0, 8, false);
        }
        double volume = VolumeModel.volume(table, content);
        if (!Double.isFinite(volume) || volume <= 0.0) {
            return new View(0.0, 0.0, 8, false);
        }
        String role = role(table, content);
        double fraction = Math.max(0.0, Math.min(1.0, volume / capacity));
        if (fraction >= 1.0 - 1.0e-9) {
            return new View(volume, 1.0, 0, true, role);
        }
        int level = Math.max(1, Math.min(7, (int) Math.round((1.0 - fraction) * 8.0)));
        return new View(volume, fraction, level, false, role);
    }
}
