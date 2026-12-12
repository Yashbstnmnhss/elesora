package com.agsl.elesora.presentation.client;

import com.agsl.elesora.substance.element.Element;

public final class AtomRadius {
    private AtomRadius() {
    }

    public static double of(Element element) {
        Palette.AtomSize size = PaletteHolder.get().atom();
        double density = element.cohesion() / 10.0;
        double bulk = 1.0 - density;
        double valenceLift = Math.min(size.valenceLiftMax(), element.valence() * size.valenceLift());
        double radius = size.min() + (size.max() - size.min()) * bulk + valenceLift;
        return Math.max(size.min(), Math.min(size.max(), radius));
    }
}
