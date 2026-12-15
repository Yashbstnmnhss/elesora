package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTable;

public final class Miscibility {
    private Miscibility() {
    }

    public static boolean miscible(ElementTable table, CompositionData first,
                                   CompositionData second) {
        return LiquidLayers.miscible(table, first, second);
    }

    public static boolean miscible(ElementTable table, ContentCell first, ContentCell second) {
        if (first.empty() || second.empty()) {
            return true;
        }
        double gap = Math.abs(Solubility.mixedPolarity(table, first.moles())
                - Solubility.mixedPolarity(table, second.moles()));
        return gap <= FluidRules.get().mixing().polarityGap();
    }

    public static double density(ElementTable table, ContentCell cell) {
        return LiquidProperties.of(table, cell.mixture()).density();
    }
}
