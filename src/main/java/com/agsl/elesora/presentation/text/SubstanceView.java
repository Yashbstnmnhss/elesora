package com.agsl.elesora.presentation.text;

import java.util.ArrayList;
import java.util.List;

public record SubstanceView(Form form, List<ElementShare> elements, List<String> parts,
                            LiquidLayerChips layers) {
    public enum Form {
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
        Form form = !safeParts.isEmpty() ? Form.COMPOSITE
                : safeLayers.layered() ? Form.MIXTURE : Form.COMPOUND;
        return new SubstanceView(form, elements, safeParts, safeLayers);
    }

    public List<SegmentBar> bars() {
        List<SegmentBar> bars = new ArrayList<>(2);
        if (form == Form.COMPOSITE && !parts.isEmpty()) {
            bars.add(new PartsBar(parts));
        }
        if (form == Form.MIXTURE && layers.layered()) {
            bars.add(layers);
        }
        if (elements.size() >= 2) {
            bars.add(new CompositionBar(elements));
        }
        return List.copyOf(bars);
    }
}
