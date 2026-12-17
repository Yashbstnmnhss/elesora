package com.agsl.elesora.substance.element.isotope;

public record IsotopeParameters(int minVariants, int maxVariants,
                                double mainMin, double mainMax,
                                double rareMin, double rareMax,
                                double coreJitter, double unstableBelow) {
    public static final IsotopeParameters DEFAULT =
            new IsotopeParameters(1, 3, 0.6, 0.95, 0.01, 0.25, 0.1, 0.2);

    private static volatile IsotopeParameters current = DEFAULT;

    public static void set(IsotopeParameters value) {
        current = value == null ? DEFAULT : value;
    }

    public static IsotopeParameters get() {
        return current;
    }
}
