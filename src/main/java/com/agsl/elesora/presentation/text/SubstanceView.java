package com.agsl.elesora.presentation.text;

import java.util.ArrayList;
import java.util.List;

public record SubstanceView(CompositionForm compositionForm, List<ElementShare> elements, List<String> parts,
                            LiquidLayerChips layers) {
    public enum CompositionForm {
        COMPOUND, COMPOSITE, MIXTURE
    }

    public SubstanceView {
        elements = List.copyOf(elements);
        parts = List.copyOf(parts);
    }

    public static SubstanceView of(List<ElementShare> elements, List<String> parts,
                                   LiquidLayerChips layers) {
        LiquidLayerChips safeLayers = layers == null ? new LiquidLayerChips(List.of()) : layers;
        List<String> safeParts = parts == null ? List.of() : parts;
        CompositionForm form = !safeParts.isEmpty() ? CompositionForm.COMPOSITE
                : safeLayers.layered() ? CompositionForm.MIXTURE : CompositionForm.COMPOUND;
        return new SubstanceView(form, elements, safeParts, safeLayers);
    }

    public List<SegmentBar> bars() {
        List<SegmentBar> bars = new ArrayList<>(2);
        if (compositionForm == CompositionForm.COMPOSITE && !parts.isEmpty()) {
            bars.add(new PartsBar(parts));
        }
        if (compositionForm == CompositionForm.MIXTURE && layers.layered()) {
            bars.add(layers);
        }
        if (elements.size() >= 2) {
            bars.add(new CompositionBar(elements));
        }
        return List.copyOf(bars);
    }
}
