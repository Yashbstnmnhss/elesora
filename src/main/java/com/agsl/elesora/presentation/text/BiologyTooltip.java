package com.agsl.elesora.presentation.text;

import com.agsl.elesora.binding.biology.EnvironmentHolder;
import com.agsl.elesora.binding.biology.OrganHolder;
import net.minecraft.resources.ResourceLocation;

public final class BiologyTooltip {
    private BiologyTooltip() {
    }

    public static String shiftLine(ResourceLocation organ, ResourceLocation environment) {
        if (organ == null) {
            return "";
        }
        String organLabel = OrganHolder.label(organ);
        if (organLabel.isEmpty()) {
            return "";
        }
        String environmentLabel = EnvironmentHolder.label(environment);
        return environmentLabel.isEmpty() ? organLabel : organLabel + " · " + environmentLabel;
    }
}
