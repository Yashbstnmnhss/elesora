package com.agsl.elesora.client;

import com.agsl.elesora.element.Element;

public final class AtomRadius {
    private static final double MIN = 0.55;
    private static final double MAX = 1.45;

    private AtomRadius() {
    }

    public static double of(Element element) {
        double density = element.cohesion() / 10.0;
        double bulk = 1.0 - density;
        double valenceLift = Math.min(0.25, element.valence() * 0.06);
        double radius = MIN + (MAX - MIN) * bulk + valenceLift;
        return Math.max(MIN, Math.min(MAX, radius));
    }
}
