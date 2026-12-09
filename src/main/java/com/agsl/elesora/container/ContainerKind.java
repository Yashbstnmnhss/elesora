package com.agsl.elesora.container;

public enum ContainerKind {
    FURNACE(Boundary.SEMI, ThermalBoundary.CONDUCTIVE, 0.60, 1.0, "drying, oxidation, decomposition"),
    BLAST_FURNACE(Boundary.SEMI, ThermalBoundary.CONDUCTIVE, 0.40, 1.6, "smelting, reduction, high order bonds"),
    SMOKER(Boundary.OPEN, ThermalBoundary.CONDUCTIVE, 0.90, 1.1, "rapid drying, volatiles"),
    CAULDRON(Boundary.OPEN, ThermalBoundary.CONDUCTIVE, 0.85, 1.0, "dissolve, crystallize, evaporate"),
    BREWING_STAND(Boundary.SEMI, ThermalBoundary.CONDUCTIVE, 0.55, 1.2, "neutralize, complex, polymerize"),
    ANVIL(Boundary.SEALED, ThermalBoundary.CONDUCTIVE, 0.0, 1.0, "forging, topology rearrangement"),
    BARREL(Boundary.SEALED, ThermalBoundary.INSULATING, 0.0, 1.0, "aging, fermentation, equilibrium"),
    COMPOSTER(Boundary.SEMI, ThermalBoundary.INSULATING, 0.70, 1.05, "biological catalysis, humification"),
    CAMPFIRE(Boundary.OPEN, ThermalBoundary.CONDUCTIVE, 1.0, 1.3, "combustion, atmosphere control");

    private final Boundary massBoundary;
    private final ThermalBoundary thermalBoundary;
    private final double leakRate;
    private final double temperatureFactor;
    private final String purpose;

    ContainerKind(Boundary massBoundary, ThermalBoundary thermalBoundary,
                  double leakRate, double temperatureFactor, String purpose) {
        this.massBoundary = massBoundary;
        this.thermalBoundary = thermalBoundary;
        this.leakRate = leakRate;
        this.temperatureFactor = temperatureFactor;
        this.purpose = purpose;
    }

    public Boundary massBoundary() {
        return massBoundary;
    }

    public ThermalBoundary thermalBoundary() {
        return thermalBoundary;
    }

    public double leakRate() {
        return leakRate;
    }

    public double temperatureFactor() {
        return temperatureFactor;
    }

    public String purpose() {
        return purpose;
    }

    public Boundary boundary() {
        return massBoundary;
    }
}
